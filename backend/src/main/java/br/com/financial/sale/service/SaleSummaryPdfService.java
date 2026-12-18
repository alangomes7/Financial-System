package br.com.financial.sale.service;

import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.common.util.BrazilianFormatters;
import br.com.financial.company.entity.Company;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.installment.dto.InstallmentResponse;
import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.payment.entity.Payment;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.repository.PaymentRepository;
import br.com.financial.sale.dto.SaleItemResponse;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.sale.entity.SaleFinancialStatus;
import br.com.financial.sale.entity.SaleStatus;
import br.com.financial.security.TenantAccessGuard;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.service.CompanySettingsService;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class SaleSummaryPdfService {

  private static final Color INDIGO_DARK = new Color(49, 46, 129);
  private static final Color INDIGO_SOFT = new Color(238, 242, 255);
  private static final Color SLATE_900 = new Color(15, 23, 42);
  private static final Color SLATE_700 = new Color(51, 65, 85);
  private static final Color SLATE_500 = new Color(100, 116, 139);
  private static final Color SLATE_200 = new Color(226, 232, 240);
  private static final Color SLATE_50 = new Color(248, 250, 252);
  private static final Color EMERALD_700 = new Color(4, 120, 87);
  private static final Color AMBER_700 = new Color(180, 83, 9);
  private static final Color ROSE_700 = new Color(190, 18, 60);

  private static final Font FONT_TITLE = font(16, Font.BOLD, Color.WHITE);
  private static final Font FONT_HEADER_SUB = font(9, Font.NORMAL, new Color(224, 231, 255));
  private static final Font FONT_COMPANY_NAME = font(13, Font.BOLD, Color.WHITE);
  private static final Font FONT_SECTION = font(11, Font.BOLD, INDIGO_DARK);
  private static final Font FONT_LABEL = font(8, Font.BOLD, SLATE_500);
  private static final Font FONT_VALUE = font(9.5f, Font.NORMAL, SLATE_900);
  private static final Font FONT_VALUE_BOLD = font(9.5f, Font.BOLD, SLATE_900);
  private static final Font FONT_KPI_VALUE = font(11.5f, Font.BOLD, SLATE_900);
  private static final Font FONT_TH = font(8.5f, Font.BOLD, SLATE_700);
  private static final Font FONT_TD = font(8.5f, Font.NORMAL, SLATE_900);
  private static final Font FONT_TD_BOLD = font(8.5f, Font.BOLD, SLATE_900);
  private static final Font FONT_SMALL_MUTED = font(8, Font.NORMAL, SLATE_500);
  private static final DateTimeFormatter FILE_DATE_FORMAT =
      DateTimeFormatter.ofPattern("yyyyMMdd");

  private final SaleService saleService;
  private final CompanyRepository companyRepository;
  private final CustomerRepository customerRepository;
  private final PaymentRepository paymentRepository;
  private final CompanySettingsService companySettingsService;
  private final TenantAccessGuard tenantAccessGuard;
  private final Clock clock;

  public record GeneratedPdf(byte[] content, String fileName) {}

  @Transactional(readOnly = true)
  public GeneratedPdf generateSingleSalePdf(UUID saleId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Company company = loadCompany(companyId);
    ZoneId zoneId = resolveCompanyZone(companyId);
    Instant generatedAt = Instant.now(clock);

    SaleResponse sale = saleService.getSale(saleId);
    Customer customer =
        customerRepository
            .findByIdAndCompanyId(sale.customerId(), companyId)
            .orElse(null);

    List<UUID> installmentIds =
        sale.installments().stream().map(InstallmentResponse::id).toList();
    List<Payment> payments =
        installmentIds.isEmpty()
            ? List.of()
            : paymentRepository
                .findAllByCompanyIdAndInstallmentIdInOrderByPaymentDateDescCreatedAtDesc(
                    companyId, installmentIds)
                .stream()
                .filter(p -> p.getStatus() == PaymentStatus.CONFIRMED)
                .toList();

    Map<UUID, Integer> installmentNumberById =
        sale.installments().stream()
            .collect(
                Collectors.toMap(
                    InstallmentResponse::id, InstallmentResponse::installmentNumber));

    byte[] bytes =
        renderPdf(
            generatedAt,
            zoneId,
            document -> {
              addCompanyHeader(
                  document,
                  company,
                  "Resumo Detalhado da Venda",
                  "Referência #" + shortRef(sale.id()),
                  generatedAt,
                  zoneId);

              addCustomerSection(
                  document,
                  customer,
                  "Cliente vinculado à venda #" + shortRef(sale.id()));

              addSingleSaleOverview(document, sale, zoneId);
              addSaleItemsTable(document, sale.items());
              addInstallmentsTable(document, sale.installments(), zoneId);
              addPaymentsTable(document, payments, installmentNumberById, zoneId);
              addSingleSaleSummaryBlock(document, sale, payments);
            });

    String dateSuffix = FILE_DATE_FORMAT.format(generatedAt.atZone(zoneId).toLocalDate());
    String fileName = "resumo-venda-" + shortRef(sale.id()).toLowerCase(Locale.ROOT) + "-" + dateSuffix + ".pdf";
    return new GeneratedPdf(bytes, fileName);
  }

  @Transactional(readOnly = true)
  public GeneratedPdf generateSalesSummaryPdf(UUID customerId, SaleStatus status) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Company company = loadCompany(companyId);
    ZoneId zoneId = resolveCompanyZone(companyId);
    Instant generatedAt = Instant.now(clock);

    Customer filterCustomer = null;
    if (customerId != null) {
      filterCustomer =
          customerRepository
              .findByIdAndCompanyId(customerId, companyId)
              .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
    }

    List<SaleResponse> sales = saleService.listSales(customerId, status);

    Set<UUID> customerIds =
        sales.stream().map(SaleResponse::customerId).collect(Collectors.toSet());
    Map<UUID, Customer> customersById =
        customerIds.isEmpty()
            ? Map.of()
            : customerRepository.findAllByIdInAndCompanyId(customerIds, companyId).stream()
                .collect(Collectors.toMap(Customer::getId, Function.identity()));

    Customer dedicatedCustomer = filterCustomer;
    if (dedicatedCustomer == null && customersById.size() == 1) {
      dedicatedCustomer = customersById.values().iterator().next();
    }

    List<UUID> allInstallmentIds =
        sales.stream()
            .flatMap(s -> s.installments().stream())
            .map(InstallmentResponse::id)
            .toList();
    Map<UUID, List<Payment>> confirmedPaymentsByInstallment = new HashMap<>();
    if (!allInstallmentIds.isEmpty()) {
      for (Payment payment :
          paymentRepository.findAllByCompanyIdAndInstallmentIdInOrderByPaymentDateDescCreatedAtDesc(
              companyId, allInstallmentIds)) {
        if (payment.getStatus() == PaymentStatus.CONFIRMED) {
          confirmedPaymentsByInstallment
              .computeIfAbsent(payment.getInstallmentId(), ignored -> new ArrayList<>())
              .add(payment);
        }
      }
    }

    Customer finalDedicatedCustomer = dedicatedCustomer;
    String subtitle = buildSummarySubtitle(filterCustomer, status);

    byte[] bytes =
        renderPdf(
            generatedAt,
            zoneId,
            document -> {
              addCompanyHeader(
                  document,
                  company,
                  "Relatório de Resumo de Vendas",
                  subtitle,
                  generatedAt,
                  zoneId);

              if (finalDedicatedCustomer != null) {
                addCustomerSection(document, finalDedicatedCustomer, null);
              } else {
                addMultiCustomerNote(document, customersById.size());
              }

              addSalesSummarySection(document, sales);
              addDetailedSalesSection(
                  document,
                  sales,
                  customersById,
                  confirmedPaymentsByInstallment,
                  finalDedicatedCustomer == null,
                  zoneId);
            });

    String dateSuffix = FILE_DATE_FORMAT.format(generatedAt.atZone(zoneId).toLocalDate());
    String fileName =
        filterCustomer != null
            ? "resumo-vendas-cliente-"
                + shortRef(filterCustomer.getId()).toLowerCase(Locale.ROOT)
                + "-"
                + dateSuffix
                + ".pdf"
            : "resumo-vendas-" + dateSuffix + ".pdf";
    return new GeneratedPdf(bytes, fileName);
  }

  private Company loadCompany(UUID companyId) {
    return companyRepository
        .findById(companyId)
        .orElseThrow(() -> new ResourceNotFoundException("Company not found"));
  }

  private ZoneId resolveCompanyZone(UUID companyId) {
    CompanySettings settings = companySettingsService.resolveSettingsOrDefault(companyId);
    try {
      return companySettingsService.resolveZoneId(settings);
    } catch (RuntimeException ignored) {
      return ZoneId.of("America/Sao_Paulo");
    }
  }

  private static String buildSummarySubtitle(Customer customer, SaleStatus status) {
    List<String> filters = new ArrayList<>();
    if (customer != null) {
      filters.add("Cliente: " + customer.getName());
    }
    if (status != null) {
      filters.add("Situação Operacional: " + formatSaleStatus(status));
    }
    return filters.isEmpty() ? "Todas as vendas registradas" : String.join(" · ", filters);
  }

  @FunctionalInterface
  private interface PdfContentWriter {
    void write(Document document) throws DocumentException;
  }

  private byte[] renderPdf(Instant generatedAt, ZoneId zoneId, PdfContentWriter writer) {
    try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
      Document document = new Document(PageSize.A4, 34f, 34f, 32f, 44f);
      PdfWriter pdfWriter = PdfWriter.getInstance(document, baos);
      pdfWriter.setPageEvent(
          new FooterPageEvent(BrazilianFormatters.formatDateTime(generatedAt, zoneId)));
      document.open();
      writer.write(document);
      document.close();
      return baos.toByteArray();
    } catch (Exception ex) {
      throw new IllegalStateException("Failed to generate sales summary PDF", ex);
    }
  }

  private void addCompanyHeader(
      Document document,
      Company company,
      String reportTitle,
      String reportSubtitle,
      Instant generatedAt,
      ZoneId zoneId)
      throws DocumentException {
    PdfPTable banner = new PdfPTable(new float[] {65f, 35f});
    banner.setWidthPercentage(100);
    banner.setSpacingAfter(12f);

    PdfPCell leftCell = new PdfPCell();
    leftCell.setBackgroundColor(INDIGO_DARK);
    leftCell.setBorder(Rectangle.NO_BORDER);
    leftCell.setPadding(12f);

    Paragraph companyName = new Paragraph(company.getName(), FONT_COMPANY_NAME);
    companyName.setSpacingAfter(3f);
    leftCell.addElement(companyName);

    String docLabel =
        company.getTaxIdentifier() != null && company.getTaxIdentifier().replaceAll("\\D", "").length() == 11
            ? "CPF"
            : "CNPJ";
    Paragraph taxIdLine =
        new Paragraph(
            docLabel + ": " + BrazilianFormatters.formatTaxIdentifier(company.getTaxIdentifier()),
            FONT_HEADER_SUB);
    taxIdLine.setSpacingAfter(2f);
    leftCell.addElement(taxIdLine);

    List<String> contactParts = new ArrayList<>();
    if (StringUtils.hasText(company.getEmail())) {
      contactParts.add(company.getEmail().trim());
    }
    String formattedPhone = BrazilianFormatters.formatPhone(company.getPhone());
    if (formattedPhone != null) {
      contactParts.add(formattedPhone);
    }
    if (!contactParts.isEmpty()) {
      Paragraph contactLine = new Paragraph(String.join(" · ", contactParts), FONT_HEADER_SUB);
      contactLine.setSpacingAfter(2f);
      leftCell.addElement(contactLine);
    }

    String formattedAddress = BrazilianFormatters.formatCompanyAddress(company.getAddress());
    if (formattedAddress != null) {
      leftCell.addElement(new Paragraph(formattedAddress, FONT_HEADER_SUB));
    }

    PdfPCell rightCell = new PdfPCell();
    rightCell.setBackgroundColor(INDIGO_DARK);
    rightCell.setBorder(Rectangle.NO_BORDER);
    rightCell.setPadding(12f);
    rightCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
    rightCell.setVerticalAlignment(Element.ALIGN_MIDDLE);

    Paragraph titlePara = new Paragraph(reportTitle, FONT_TITLE);
    titlePara.setAlignment(Element.ALIGN_RIGHT);
    titlePara.setSpacingAfter(4f);
    rightCell.addElement(titlePara);

    if (StringUtils.hasText(reportSubtitle)) {
      Paragraph subPara = new Paragraph(reportSubtitle, FONT_HEADER_SUB);
      subPara.setAlignment(Element.ALIGN_RIGHT);
      subPara.setSpacingAfter(4f);
      rightCell.addElement(subPara);
    }

    Paragraph genPara =
        new Paragraph(
            "Emitido em: " + BrazilianFormatters.formatDateTime(generatedAt, zoneId),
            FONT_HEADER_SUB);
    genPara.setAlignment(Element.ALIGN_RIGHT);
    rightCell.addElement(genPara);

    banner.addCell(leftCell);
    banner.addCell(rightCell);
    document.add(banner);
  }

  private void addCustomerSection(Document document, Customer customer, String fallbackNote)
      throws DocumentException {
    addSectionTitle(document, "Dados do Cliente");

    PdfPTable card = new PdfPTable(new float[] {50f, 50f});
    card.setWidthPercentage(100);
    card.setSpacingAfter(12f);

    if (customer == null) {
      PdfPCell cell = createBoxCell();
      cell.setColspan(2);
      cell.addElement(
          new Paragraph(
              StringUtils.hasText(fallbackNote)
                  ? fallbackNote
                  : "Dados detalhados do cliente não disponíveis.",
              FONT_VALUE));
      card.addCell(cell);
      document.add(card);
      return;
    }

    String cpfCnpjLabel =
        customer.getCpf() != null && customer.getCpf().replaceAll("\\D", "").length() == 14
            ? "CNPJ"
            : "CPF";
    String formattedDoc =
        StringUtils.hasText(customer.getCpf())
            ? BrazilianFormatters.formatTaxIdentifier(customer.getCpf())
            : "Não informado";
    String formattedWhatsapp = BrazilianFormatters.formatPhone(customer.getWhatsapp());
    String formattedAddress = BrazilianFormatters.formatCustomerAddress(customer.getAddress());

    card.addCell(createKeyValueCell("Nome Completo", customer.getName()));
    card.addCell(createKeyValueCell(cpfCnpjLabel, formattedDoc));
    card.addCell(
        createKeyValueCell(
            "Telefone / WhatsApp",
            formattedWhatsapp != null ? formattedWhatsapp : "Não informado"));
    card.addCell(
        createKeyValueCell(
            "Endereço", formattedAddress != null ? formattedAddress : "Não informado"));

    document.add(card);
  }

  private void addMultiCustomerNote(Document document, int customerCount) throws DocumentException {
    addSectionTitle(document, "Dados dos Clientes");
    PdfPTable box = new PdfPTable(1);
    box.setWidthPercentage(100);
    box.setSpacingAfter(12f);
    PdfPCell cell = createBoxCell();
    String text =
        customerCount == 0
            ? "Nenhum cliente associado às vendas do filtro atual."
            : "Relatório consolidado contemplando "
                + customerCount
                + " cliente(s). Os dados de cada cliente (nome, CPF/CNPJ, telefone e endereço) estão detalhados por venda abaixo.";
    cell.addElement(new Paragraph(text, FONT_VALUE));
    box.addCell(cell);
    document.add(box);
  }

  private void addSingleSaleOverview(Document document, SaleResponse sale, ZoneId zoneId)
      throws DocumentException {
    addSectionTitle(document, "Informações da Venda");

    PdfPTable grid = new PdfPTable(new float[] {25f, 25f, 25f, 25f});
    grid.setWidthPercentage(100);
    grid.setSpacingAfter(8f);

    grid.addCell(createKeyValueCell("Código da Venda", "#" + shortRef(sale.id())));
    grid.addCell(
        createKeyValueCell(
            "Data da Venda", BrazilianFormatters.formatDate(sale.saleDate(), zoneId)));
    grid.addCell(
        createKeyValueCell("Status Financeiro", formatFinancialStatus(sale.financialStatus())));
    grid.addCell(createKeyValueCell("Status Operacional", formatSaleStatus(sale.status())));

    grid.addCell(
        createKeyValueCell(
            "Desconto", BrazilianFormatters.formatCurrency(sale.discountAmount())));
    grid.addCell(
        createKeyValueCell(
            "Valor Total", BrazilianFormatters.formatCurrency(sale.totalAmount())));
    grid.addCell(
        createKeyValueCell(
            "Valor Pago", BrazilianFormatters.formatCurrency(sale.paidAmount()), EMERALD_700));
    grid.addCell(
        createKeyValueCell(
            "Saldo Devedor",
            BrazilianFormatters.formatCurrency(sale.outstandingBalance()),
            sale.outstandingBalance().compareTo(BigDecimal.ZERO) > 0 ? AMBER_700 : SLATE_900));

    document.add(grid);

    if (StringUtils.hasText(sale.notes())) {
      PdfPTable notesTable = new PdfPTable(1);
      notesTable.setWidthPercentage(100);
      notesTable.setSpacingAfter(10f);
      notesTable.addCell(createKeyValueCell("Observações", sale.notes().trim()));
      document.add(notesTable);
    }
  }

  private void addSaleItemsTable(Document document, List<SaleItemResponse> items)
      throws DocumentException {
    addSectionTitle(document, "Produtos e Quantidades");

    PdfPTable table = new PdfPTable(new float[] {50f, 12f, 19f, 19f});
    table.setWidthPercentage(100);
    table.setHeaderRows(1);
    table.setSpacingAfter(12f);

    table.addCell(createHeaderCell("Produto", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell("Qtd.", Element.ALIGN_RIGHT));
    table.addCell(createHeaderCell("Preço Unit.", Element.ALIGN_RIGHT));
    table.addCell(createHeaderCell("Subtotal", Element.ALIGN_RIGHT));

    if (items.isEmpty()) {
      PdfPCell empty = createDataCell("Nenhum item registrado.", Element.ALIGN_LEFT, false);
      empty.setColspan(4);
      table.addCell(empty);
    } else {
      for (int i = 0; i < items.size(); i++) {
        SaleItemResponse item = items.get(i);
        boolean shaded = i % 2 == 1;
        table.addCell(createDataCell(item.productName(), Element.ALIGN_LEFT, shaded));
        table.addCell(createDataCell(String.valueOf(item.quantity()), Element.ALIGN_RIGHT, shaded));
        table.addCell(
            createDataCell(
                BrazilianFormatters.formatCurrency(item.unitPrice()), Element.ALIGN_RIGHT, shaded));
        table.addCell(
            createDataCell(
                BrazilianFormatters.formatCurrency(item.subtotal()),
                Element.ALIGN_RIGHT,
                shaded,
                FONT_TD_BOLD));
      }
    }

    document.add(table);
  }

  private void addInstallmentsTable(
      Document document, List<InstallmentResponse> installments, ZoneId zoneId)
      throws DocumentException {
    addSectionTitle(document, "Parcelas e Condições de Pagamento");

    PdfPTable table = new PdfPTable(new float[] {10f, 18f, 18f, 18f, 18f, 18f});
    table.setWidthPercentage(100);
    table.setHeaderRows(1);
    table.setSpacingAfter(12f);

    table.addCell(createHeaderCell("Parcela", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell("Vencimento", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell("Status", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell("Valor", Element.ALIGN_RIGHT));
    table.addCell(createHeaderCell("Pago", Element.ALIGN_RIGHT));
    table.addCell(createHeaderCell("Saldo", Element.ALIGN_RIGHT));

    if (installments.isEmpty()) {
      PdfPCell empty = createDataCell("Nenhuma parcela gerada.", Element.ALIGN_LEFT, false);
      empty.setColspan(6);
      table.addCell(empty);
    } else {
      for (int i = 0; i < installments.size(); i++) {
        InstallmentResponse inst = installments.get(i);
        boolean shaded = i % 2 == 1;
        table.addCell(
            createDataCell("#" + inst.installmentNumber(), Element.ALIGN_LEFT, shaded, FONT_TD_BOLD));
        table.addCell(
            createDataCell(
                BrazilianFormatters.formatDate(inst.dueDate()), Element.ALIGN_LEFT, shaded));
        table.addCell(
            createDataCell(
                formatInstallmentStatus(inst.status()),
                Element.ALIGN_LEFT,
                shaded,
                fontForInstallmentStatus(inst.status())));
        table.addCell(
            createDataCell(
                BrazilianFormatters.formatCurrency(inst.amount()), Element.ALIGN_RIGHT, shaded));
        table.addCell(
            createDataCell(
                BrazilianFormatters.formatCurrency(inst.paidAmount()), Element.ALIGN_RIGHT, shaded));
        table.addCell(
            createDataCell(
                BrazilianFormatters.formatCurrency(inst.outstandingBalance()),
                Element.ALIGN_RIGHT,
                shaded,
                FONT_TD_BOLD));
      }
    }

    document.add(table);
  }

  private void addPaymentsTable(
      Document document,
      List<Payment> payments,
      Map<UUID, Integer> installmentNumberById,
      ZoneId zoneId)
      throws DocumentException {
    addSectionTitle(document, "Pagamentos Confirmados");

    PdfPTable table = new PdfPTable(new float[] {20f, 14f, 22f, 24f, 20f});
    table.setWidthPercentage(100);
    table.setHeaderRows(1);
    table.setSpacingAfter(12f);

    table.addCell(createHeaderCell("Data", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell("Parcela", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell("Forma", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell("Referência", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell("Valor", Element.ALIGN_RIGHT));

    if (payments.isEmpty()) {
      PdfPCell empty =
          createDataCell("Nenhum pagamento confirmado registrado.", Element.ALIGN_LEFT, false);
      empty.setColspan(5);
      table.addCell(empty);
    } else {
      for (int i = 0; i < payments.size(); i++) {
        Payment p = payments.get(i);
        boolean shaded = i % 2 == 1;
        Integer instNum = installmentNumberById.get(p.getInstallmentId());
        table.addCell(
            createDataCell(
                BrazilianFormatters.formatDate(p.getPaymentDate(), zoneId),
                Element.ALIGN_LEFT,
                shaded));
        table.addCell(
            createDataCell(
                instNum != null ? "#" + instNum : "—", Element.ALIGN_LEFT, shaded));
        table.addCell(
            createDataCell(formatPaymentMethod(p.getPaymentMethod()), Element.ALIGN_LEFT, shaded));
        table.addCell(
            createDataCell(
                StringUtils.hasText(p.getTransactionReference())
                    ? p.getTransactionReference()
                    : "—",
                Element.ALIGN_LEFT,
                shaded));
        table.addCell(
            createDataCell(
                BrazilianFormatters.formatCurrency(p.getAmount()),
                Element.ALIGN_RIGHT,
                shaded,
                FONT_TD_BOLD));
      }
    }

    document.add(table);
  }

  private void addSingleSaleSummaryBlock(
      Document document, SaleResponse sale, List<Payment> payments) throws DocumentException {
    addSectionTitle(document, "Resumo da Venda");
    long paidInstallments =
        sale.installments().stream()
            .filter(i -> i.status() == InstallmentStatus.PAID)
            .count();

    PdfPTable summary = new PdfPTable(new float[] {25f, 25f, 25f, 25f});
    summary.setWidthPercentage(100);
    summary.setSpacingAfter(8f);

    summary.addCell(
        createKpiCell(
            "Parcelas Quitadas",
            paidInstallments + " de " + sale.installments().size(),
            SLATE_900));
    summary.addCell(
        createKpiCell(
            "Total da Venda",
            BrazilianFormatters.formatCurrency(sale.totalAmount()),
            INDIGO_DARK));
    summary.addCell(
        createKpiCell(
            "Total Recebido",
            BrazilianFormatters.formatCurrency(sale.paidAmount()),
            EMERALD_700));
    summary.addCell(
        createKpiCell(
            "Saldo em Aberto",
            BrazilianFormatters.formatCurrency(sale.outstandingBalance()),
            sale.outstandingBalance().compareTo(BigDecimal.ZERO) > 0 ? AMBER_700 : SLATE_900));

    document.add(summary);

    Paragraph paymentCountNote =
        new Paragraph(
            "Pagamentos confirmados: "
                + payments.size()
                + " · Situação atual: "
                + formatFinancialStatus(sale.financialStatus())
                + " · Ref.: "
                + sale.id(),
            FONT_SMALL_MUTED);
    paymentCountNote.setSpacingAfter(8f);
    document.add(paymentCountNote);
  }

  private void addSalesSummarySection(Document document, List<SaleResponse> sales)
      throws DocumentException {
    addSectionTitle(document, "Resumo Geral das Vendas");

    BigDecimal totalSalesAmount = BigDecimal.ZERO;
    BigDecimal totalReceived = BigDecimal.ZERO;
    BigDecimal totalOutstanding = BigDecimal.ZERO;

    Map<SaleFinancialStatus, StatusAccumulator> byStatus =
        new EnumMap<>(SaleFinancialStatus.class);
    for (SaleFinancialStatus st : SaleFinancialStatus.values()) {
      byStatus.put(st, new StatusAccumulator());
    }

    for (SaleResponse sale : sales) {
      StatusAccumulator acc = byStatus.get(sale.financialStatus());
      acc.count++;
      acc.totalAmount = acc.totalAmount.add(sale.totalAmount());
      acc.paidAmount = acc.paidAmount.add(sale.paidAmount());
      acc.outstandingAmount = acc.outstandingAmount.add(sale.outstandingBalance());

      if (sale.status() != SaleStatus.CANCELLED) {
        totalSalesAmount = totalSalesAmount.add(sale.totalAmount());
        totalReceived = totalReceived.add(sale.paidAmount());
        totalOutstanding = totalOutstanding.add(sale.outstandingBalance());
      }
    }

    PdfPTable kpis = new PdfPTable(new float[] {25f, 25f, 25f, 25f});
    kpis.setWidthPercentage(100);
    kpis.setSpacingAfter(8f);

    kpis.addCell(createKpiCell("Total de Vendas", String.valueOf(sales.size()), SLATE_900));
    kpis.addCell(
        createKpiCell(
            "Valor Total das Vendas",
            BrazilianFormatters.formatCurrency(totalSalesAmount),
            INDIGO_DARK));
    kpis.addCell(
        createKpiCell(
            "Total Recebido",
            BrazilianFormatters.formatCurrency(totalReceived),
            EMERALD_700));
    kpis.addCell(
        createKpiCell(
            "Total em Aberto",
            BrazilianFormatters.formatCurrency(totalOutstanding),
            totalOutstanding.compareTo(BigDecimal.ZERO) > 0 ? AMBER_700 : SLATE_900));
    document.add(kpis);

    PdfPTable groupTable = new PdfPTable(new float[] {34f, 12f, 18f, 18f, 18f});
    groupTable.setWidthPercentage(100);
    groupTable.setHeaderRows(1);
    groupTable.setSpacingAfter(12f);

    groupTable.addCell(createHeaderCell("Vendas por Status", Element.ALIGN_LEFT));
    groupTable.addCell(createHeaderCell("Qtd.", Element.ALIGN_RIGHT));
    groupTable.addCell(createHeaderCell("Total", Element.ALIGN_RIGHT));
    groupTable.addCell(createHeaderCell("Recebido", Element.ALIGN_RIGHT));
    groupTable.addCell(createHeaderCell("Em Aberto", Element.ALIGN_RIGHT));

    int row = 0;
    for (SaleFinancialStatus st :
        List.of(
            SaleFinancialStatus.PAID,
            SaleFinancialStatus.PARTIALLY_PAID,
            SaleFinancialStatus.UNPAID,
            SaleFinancialStatus.OVERDUE,
            SaleFinancialStatus.CANCELLED)) {
      StatusAccumulator acc = byStatus.get(st);
      boolean shaded = row % 2 == 1;
      row++;
      groupTable.addCell(
          createDataCell(
              formatFinancialStatus(st),
              Element.ALIGN_LEFT,
              shaded,
              fontForFinancialStatus(st)));
      groupTable.addCell(
          createDataCell(String.valueOf(acc.count), Element.ALIGN_RIGHT, shaded));
      groupTable.addCell(
          createDataCell(
              BrazilianFormatters.formatCurrency(acc.totalAmount), Element.ALIGN_RIGHT, shaded));
      groupTable.addCell(
          createDataCell(
              BrazilianFormatters.formatCurrency(acc.paidAmount), Element.ALIGN_RIGHT, shaded));
      groupTable.addCell(
          createDataCell(
              BrazilianFormatters.formatCurrency(acc.outstandingAmount),
              Element.ALIGN_RIGHT,
              shaded));
    }

    document.add(groupTable);
  }

  private void addDetailedSalesSection(
      Document document,
      List<SaleResponse> sales,
      Map<UUID, Customer> customersById,
      Map<UUID, List<Payment>> confirmedPaymentsByInstallment,
      boolean includeCustomerColumn,
      ZoneId zoneId)
      throws DocumentException {
    addSectionTitle(document, "Detalhamento das Vendas (" + sales.size() + ")");

    if (sales.isEmpty()) {
      Paragraph empty =
          new Paragraph(
              "Nenhuma venda encontrada para os filtros selecionados.", FONT_VALUE);
      empty.setSpacingAfter(10f);
      document.add(empty);
      return;
    }

    for (SaleResponse sale : sales) {
      Customer customer = customersById.get(sale.customerId());

      PdfPTable card = new PdfPTable(1);
      card.setWidthPercentage(100);
      card.setKeepTogether(true);
      card.setSpacingAfter(8f);

      PdfPCell header = new PdfPCell();
      header.setBackgroundColor(INDIGO_SOFT);
      header.setBorderColor(SLATE_200);
      header.setPadding(7f);

      Phrase titlePhrase = new Phrase();
      titlePhrase.add(
          new Chunk(
              "Venda #"
                  + shortRef(sale.id())
                  + "  ·  "
                  + BrazilianFormatters.formatDate(sale.saleDate(), zoneId)
                  + "  ·  ",
              FONT_TD_BOLD));
      titlePhrase.add(
          new Chunk(
              formatFinancialStatus(sale.financialStatus()),
              fontForFinancialStatus(sale.financialStatus())));
      if (sale.status() == SaleStatus.DRAFT) {
        titlePhrase.add(new Chunk(" (Rascunho)", FONT_SMALL_MUTED));
      }
      header.addElement(titlePhrase);

      if (includeCustomerColumn && customer != null) {
        List<String> custInfo = new ArrayList<>();
        custInfo.add("Cliente: " + customer.getName());
        if (StringUtils.hasText(customer.getCpf())) {
          custInfo.add("CPF: " + BrazilianFormatters.formatTaxIdentifier(customer.getCpf()));
        }
        String phone = BrazilianFormatters.formatPhone(customer.getWhatsapp());
        if (phone != null) {
          custInfo.add("Tel: " + phone);
        }
        String addr = BrazilianFormatters.formatCustomerAddress(customer.getAddress());
        if (addr != null) {
          custInfo.add(addr);
        }
        header.addElement(new Paragraph(String.join(" · ", custInfo), FONT_SMALL_MUTED));
      }
      card.addCell(header);

      PdfPCell body = new PdfPCell();
      body.setBorderColor(SLATE_200);
      body.setPadding(7f);

      String itemsSummary =
          sale.items().isEmpty()
              ? "Sem itens"
              : sale.items().stream()
                  .map(
                      item ->
                          item.productName()
                              + " ("
                              + item.quantity()
                              + "x "
                              + BrazilianFormatters.formatCurrency(item.unitPrice())
                              + ")")
                  .collect(Collectors.joining(", "));
      Paragraph productsPara = new Paragraph("Produtos: " + itemsSummary, FONT_TD);
      productsPara.setSpacingAfter(4f);
      body.addElement(productsPara);

      long paidCount =
          sale.installments().stream()
              .filter(i -> i.status() == InstallmentStatus.PAID)
              .count();
      List<Payment> salePayments =
          sale.installments().stream()
              .flatMap(
                  i ->
                      confirmedPaymentsByInstallment
                          .getOrDefault(i.id(), List.of())
                          .stream())
              .toList();
      String methodsSummary =
          salePayments.isEmpty()
              ? "Sem pagamentos confirmados"
              : salePayments.stream()
                  .map(p -> formatPaymentMethod(p.getPaymentMethod()))
                  .distinct()
                  .collect(Collectors.joining(", "));

      String installmentDetails =
          sale.installments().stream()
              .map(
                  inst ->
                      "#"
                          + inst.installmentNumber()
                          + " ("
                          + BrazilianFormatters.formatDate(inst.dueDate())
                          + " - "
                          + BrazilianFormatters.formatCurrency(inst.amount())
                          + " - "
                          + formatInstallmentStatus(inst.status())
                          + ")")
              .collect(Collectors.joining(" | "));

      Paragraph installmentPara =
          new Paragraph(
              "Parcelas ("
                  + paidCount
                  + "/"
                  + sale.installments().size()
                  + " pagas · Formas: "
                  + methodsSummary
                  + "): "
                  + (installmentDetails.isEmpty() ? "—" : installmentDetails),
              FONT_SMALL_MUTED);
      installmentPara.setSpacingAfter(5f);
      body.addElement(installmentPara);

      PdfPTable moneyRow = new PdfPTable(new float[] {34f, 33f, 33f});
      moneyRow.setWidthPercentage(100);
      moneyRow.addCell(
          createInlineStatCell(
              "Total: " + BrazilianFormatters.formatCurrency(sale.totalAmount()), SLATE_900));
      moneyRow.addCell(
          createInlineStatCell(
              "Pago: " + BrazilianFormatters.formatCurrency(sale.paidAmount()), EMERALD_700));
      moneyRow.addCell(
          createInlineStatCell(
              "Saldo: " + BrazilianFormatters.formatCurrency(sale.outstandingBalance()),
              sale.outstandingBalance().compareTo(BigDecimal.ZERO) > 0 ? AMBER_700 : SLATE_900));
      body.addElement(moneyRow);

      card.addCell(body);
      document.add(card);
    }
  }

  private void addSectionTitle(Document document, String title) throws DocumentException {
    Paragraph p = new Paragraph(title, FONT_SECTION);
    p.setSpacingBefore(4f);
    p.setSpacingAfter(5f);
    document.add(p);
  }

  private static PdfPCell createBoxCell() {
    PdfPCell cell = new PdfPCell();
    cell.setBorderColor(SLATE_200);
    cell.setBackgroundColor(SLATE_50);
    cell.setPadding(8f);
    return cell;
  }

  private static PdfPCell createKeyValueCell(String label, String value) {
    return createKeyValueCell(label, value, SLATE_900);
  }

  private static PdfPCell createKeyValueCell(String label, String value, Color valueColor) {
    PdfPCell cell = new PdfPCell();
    cell.setBorderColor(SLATE_200);
    cell.setBackgroundColor(Color.WHITE);
    cell.setPadding(7f);
    Paragraph l = new Paragraph(label.toUpperCase(Locale.ROOT), FONT_LABEL);
    l.setSpacingAfter(2f);
    cell.addElement(l);
    cell.addElement(
        new Paragraph(
            StringUtils.hasText(value) ? value : "—",
            font(9.5f, Font.BOLD, valueColor)));
    return cell;
  }

  private static PdfPCell createKpiCell(String label, String value, Color valueColor) {
    PdfPCell cell = new PdfPCell();
    cell.setBorderColor(SLATE_200);
    cell.setBackgroundColor(SLATE_50);
    cell.setPadding(8f);
    Paragraph l = new Paragraph(label.toUpperCase(Locale.ROOT), FONT_LABEL);
    l.setSpacingAfter(3f);
    cell.addElement(l);
    cell.addElement(new Paragraph(value, font(11f, Font.BOLD, valueColor)));
    return cell;
  }

  private static PdfPCell createHeaderCell(String text, int align) {
    PdfPCell cell = new PdfPCell(new Phrase(text, FONT_TH));
    cell.setBackgroundColor(SLATE_50);
    cell.setBorderColor(SLATE_200);
    cell.setPadding(6f);
    cell.setHorizontalAlignment(align);
    return cell;
  }

  private static PdfPCell createDataCell(String text, int align, boolean shaded) {
    return createDataCell(text, align, shaded, FONT_TD);
  }

  private static PdfPCell createDataCell(String text, int align, boolean shaded, Font font) {
    PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "—", font));
    cell.setBackgroundColor(shaded ? SLATE_50 : Color.WHITE);
    cell.setBorderColor(SLATE_200);
    cell.setPadding(5.5f);
    cell.setHorizontalAlignment(align);
    return cell;
  }

  private static PdfPCell createInlineStatCell(String text, Color color) {
    PdfPCell cell = new PdfPCell(new Phrase(text, font(8.5f, Font.BOLD, color)));
    cell.setBorder(Rectangle.NO_BORDER);
    cell.setPadding(2f);
    return cell;
  }

  private static String shortRef(UUID id) {
    return id.toString().substring(0, 8).toUpperCase(Locale.ROOT);
  }

  static String formatFinancialStatus(SaleFinancialStatus status) {
    if (status == null) {
      return "—";
    }
    return switch (status) {
      case PAID -> "Pago";
      case PARTIALLY_PAID -> "Parcialmente Pago";
      case UNPAID -> "Pendente";
      case OVERDUE -> "Em Atraso";
      case CANCELLED -> "Cancelada";
    };
  }

  private static String formatSaleStatus(SaleStatus status) {
    if (status == null) {
      return "—";
    }
    return switch (status) {
      case DRAFT -> "Rascunho";
      case CONFIRMED -> "Confirmada";
      case CANCELLED -> "Cancelada";
    };
  }

  private static String formatInstallmentStatus(InstallmentStatus status) {
    if (status == null) {
      return "—";
    }
    return switch (status) {
      case PAID -> "Paga";
      case PARTIALLY_PAID -> "Parcialmente Paga";
      case PENDING -> "Pendente";
      case OVERDUE -> "Em Atraso";
    };
  }

  private static String formatPaymentMethod(PaymentMethod method) {
    if (method == null) {
      return "—";
    }
    return switch (method) {
      case PIX -> "PIX";
      case CASH -> "Dinheiro";
      case CREDIT_CARD -> "Cartão de Crédito";
      case DEBIT_CARD -> "Cartão de Débito";
      case BANK_TRANSFER -> "Transferência";
      case OTHER -> "Outro";
    };
  }

  private static Font fontForFinancialStatus(SaleFinancialStatus status) {
    if (status == null) {
      return FONT_TD_BOLD;
    }
    Color c =
        switch (status) {
          case PAID -> EMERALD_700;
          case PARTIALLY_PAID -> AMBER_700;
          case OVERDUE -> ROSE_700;
          case UNPAID -> SLATE_700;
          case CANCELLED -> SLATE_500;
        };
    return font(8.5f, Font.BOLD, c);
  }

  private static Font fontForInstallmentStatus(InstallmentStatus status) {
    if (status == null) {
      return FONT_TD_BOLD;
    }
    Color c =
        switch (status) {
          case PAID -> EMERALD_700;
          case PARTIALLY_PAID -> AMBER_700;
          case OVERDUE -> ROSE_700;
          case PENDING -> SLATE_700;
        };
    return font(8.5f, Font.BOLD, c);
  }

  private static Font font(float size, int style, Color color) {
    return FontFactory.getFont(
        FontFactory.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED, size, style, color);
  }

  private static final class StatusAccumulator {
    long count = 0;
    BigDecimal totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
    BigDecimal paidAmount = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
    BigDecimal outstandingAmount = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
  }

  private static final class FooterPageEvent extends PdfPageEventHelper {
    private final String generatedAtText;
    private PdfTemplate totalTemplate;
    private BaseFont baseFont;

    private FooterPageEvent(String generatedAtText) {
      this.generatedAtText = generatedAtText;
    }

    @Override
    public void onOpenDocument(PdfWriter writer, Document document) {
      totalTemplate = writer.getDirectContent().createTemplate(30, 12);
      try {
        baseFont = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
      } catch (Exception ex) {
        throw new IllegalStateException("Unable to initialize PDF footer font", ex);
      }
    }

    @Override
    public void onEndPage(PdfWriter writer, Document document) {
      PdfContentByte cb = writer.getDirectContent();
      float bottom = document.bottom() - 18f;
      float left = document.left();
      float right = document.right();

      cb.setColorStroke(SLATE_200);
      cb.setLineWidth(0.5f);
      cb.moveTo(left, bottom + 10f);
      cb.lineTo(right, bottom + 10f);
      cb.stroke();

      ColumnText.showTextAligned(
          cb,
          Element.ALIGN_LEFT,
          new Phrase("Financial System · Gerado em " + generatedAtText, FONT_SMALL_MUTED),
          left,
          bottom,
          0);

      String pageLabel = "Página " + writer.getPageNumber() + " de ";
      float textWidth = baseFont.getWidthPoint(pageLabel, 8f);
      float x = right - 24f;
      cb.beginText();
      cb.setFontAndSize(baseFont, 8f);
      cb.setColorFill(SLATE_500);
      cb.setTextMatrix(x - textWidth, bottom);
      cb.showText(pageLabel);
      cb.endText();
      cb.addTemplate(totalTemplate, x, bottom);
    }

    @Override
    public void onCloseDocument(PdfWriter writer, Document document) {
      totalTemplate.beginText();
      totalTemplate.setFontAndSize(baseFont, 8f);
      totalTemplate.setColorFill(SLATE_500);
      totalTemplate.setTextMatrix(0, 0);
      totalTemplate.showText(String.valueOf(writer.getPageNumber()));
      totalTemplate.endText();
    }
  }
}
