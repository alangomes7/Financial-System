package br.com.financial.sale;

import br.com.financial.company.CompanyModel;
import br.com.financial.company.CompanyRepository;
import br.com.financial.report.SimplePdf;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SaleDocumentPdfService {

  private static final DateTimeFormatter BR_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");

  private final SaleService saleService;
  private final CompanyRepository companyRepository;

  public SaleDocumentPdfService(SaleService saleService, CompanyRepository companyRepository) {
    this.saleService = saleService;
    this.companyRepository = companyRepository;
  }

  @Transactional(readOnly = true)
  public SalePdfDocument generateSalePdf(UUID companyId, UUID saleId) {
    SaleResponse sale = saleService.getSaleById(companyId, saleId);
    CompanyModel company = companyRepository.findById(companyId).orElse(null);

    String shortCode = sale.id().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    StringBuilder doc = new StringBuilder();
    doc.append("COMPROVANTE DE VENDA - #").append(shortCode).append('\n');
    doc.append("Documento auxiliar sem validade fiscal. Nao substitui NF-e/DANFE.\n");
    doc.append("----------------------------------------------------------------------\n");
    if (company != null) {
      doc.append("Emitente: ").append(safe(company.getLegalName())).append('\n');
      if (company.getDisplayName() != null
          && !company.getDisplayName().equals(company.getLegalName())) {
        doc.append("Fantasia: ").append(safe(company.getDisplayName())).append('\n');
      }
      if (company.getContactPhone() != null || company.getContactEmail() != null) {
        doc.append("Contato: ")
            .append(safe(company.getContactPhone()))
            .append(" | ")
            .append(safe(company.getContactEmail()))
            .append('\n');
      }
    } else {
      doc.append("Emitente: Sistema de Gestao Financeira\n");
    }
    doc.append("Data de emissao: ").append(formatDate(sale.saleDate())).append('\n');
    doc.append("Status da venda: ").append(statusLabel(sale.status())).append('\n');
    doc.append("----------------------------------------------------------------------\n");
    doc.append("Cliente: ").append(safe(sale.customerName())).append('\n');
    doc.append("CPF: ").append(safe(sale.customerCpf())).append('\n');
    if (sale.customerPhone() != null && !sale.customerPhone().isBlank()) {
      doc.append("Telefone: ").append(safe(sale.customerPhone())).append('\n');
    }
    doc.append("----------------------------------------------------------------------\n");
    doc.append("ITENS DA VENDA:\n");
    for (SaleItemResponse item : sale.items()) {
      doc.append(" - ")
          .append(safe(item.description()))
          .append(" | Qtd: ")
          .append(safe(item.quantity()))
          .append(" | Unit: R$ ")
          .append(formatMoney(item.unitPrice()))
          .append(" | Liq: R$ ")
          .append(formatMoney(item.netAmount()))
          .append('\n');
    }
    doc.append("----------------------------------------------------------------------\n");
    doc.append("Subtotal: R$ ").append(formatMoney(sale.subtotalAmount())).append('\n');
    BigDecimal itemDiscount = parseDecimal(sale.itemDiscountTotal());
    BigDecimal saleDiscount = parseDecimal(sale.saleDiscount());
    doc.append("Descontos: R$ ")
        .append(formatMoney(itemDiscount.add(saleDiscount).toPlainString()))
        .append('\n');
    doc.append("Encargos adicionais: R$ ")
        .append(formatMoney(sale.additionalCharges()))
        .append('\n');
    doc.append("Total da venda: R$ ").append(formatMoney(sale.totalAmount())).append('\n');
    doc.append("Total pago: R$ ").append(formatMoney(sale.allocatedAmount())).append('\n');
    doc.append("Saldo restante: R$ ").append(formatMoney(sale.outstandingAmount())).append('\n');

    if (!sale.receivables().isEmpty()) {
      doc.append("----------------------------------------------------------------------\n");
      doc.append("PARCELAS E CONTAS A RECEBER:\n");
      for (AccountReceivableResponse rec : sale.receivables()) {
        doc.append(" - Parcela ")
            .append(rec.installmentNumber())
            .append('/')
            .append(rec.installmentCount())
            .append(" | Venc: ")
            .append(formatDate(rec.dueDate()))
            .append(" | Valor: R$ ")
            .append(formatMoney(rec.originalAmount()))
            .append(" | Pago: R$ ")
            .append(formatMoney(rec.allocatedAmount()))
            .append(" | Restante: R$ ")
            .append(formatMoney(rec.outstandingAmount()))
            .append(" | ")
            .append(rec.status().name())
            .append('\n');
      }
    } else if (!sale.installmentSchedule().isEmpty()) {
      doc.append("----------------------------------------------------------------------\n");
      doc.append("CRONOGRAMA PLANEJADO:\n");
      for (InstallmentScheduleResponse sched : sale.installmentSchedule()) {
        doc.append(" - Parcela ")
            .append(sched.installmentNumber())
            .append('/')
            .append(sched.installmentCount())
            .append(" | Venc: ")
            .append(formatDate(sched.dueDate()))
            .append(" | Valor: R$ ")
            .append(formatMoney(sched.amount()))
            .append('\n');
      }
    }

    if (sale.notes() != null && !sale.notes().isBlank()) {
      doc.append("----------------------------------------------------------------------\n");
      doc.append("Observacoes: ").append(safe(sale.notes())).append('\n');
    }

    byte[] pdfBytes = SimplePdf.document(doc.toString());
    String filename = "comprovante-venda-" + shortCode.toLowerCase(Locale.ROOT) + ".pdf";
    return new SalePdfDocument(filename, pdfBytes);
  }

  private static String formatDate(LocalDate date) {
    return date == null ? "-" : BR_DATE.format(date);
  }

  private static BigDecimal parseDecimal(String value) {
    if (value == null || value.isBlank()) {
      return BigDecimal.ZERO;
    }
    try {
      return new BigDecimal(value);
    } catch (NumberFormatException ex) {
      return BigDecimal.ZERO;
    }
  }

  private static String formatMoney(String raw) {
    BigDecimal val = parseDecimal(raw);
    DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(PT_BR);
    DecimalFormat df = new DecimalFormat("#,##0.00", symbols);
    return df.format(val);
  }

  private static String statusLabel(SaleStatus status) {
    if (status == null) {
      return "-";
    }
    return switch (status) {
      case DRAFT -> "Rascunho";
      case PENDING -> "Pendente";
      case PARTIALLY_PAID -> "Parcialmente pago";
      case PAID -> "Pago";
      case OVERDUE -> "Em atraso";
      case CANCELLED -> "Cancelada";
      case REFUNDED -> "Estornada";
    };
  }

  private static String safe(String value) {
    return value == null ? "-" : value.replace('\n', ' ').replace('\r', ' ').trim();
  }

  public record SalePdfDocument(String filename, byte[] content) {}
}
