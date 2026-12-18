package br.com.financial.reservation.service;

import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.common.util.BrazilianFormatters;
import br.com.financial.company.entity.Company;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.reservation.dto.ReservationItemResponse;
import br.com.financial.reservation.dto.ReservationPaymentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.sale.service.SaleSummaryPdfService.GeneratedPdf;
import br.com.financial.security.TenantAccessGuard;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.service.CompanySettingsService;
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
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class ReservationPdfService {

  private static final Color INDIGO_DARK = new Color(49, 46, 129);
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
  private static final Font FONT_TH = font(8.5f, Font.BOLD, SLATE_700);
  private static final Font FONT_TD = font(8.5f, Font.NORMAL, SLATE_900);
  private static final Font FONT_TD_BOLD = font(8.5f, Font.BOLD, SLATE_900);
  private static final Font FONT_SMALL_MUTED = font(8, Font.NORMAL, SLATE_500);
  private static final DateTimeFormatter FILE_DATE_FORMAT =
      DateTimeFormatter.ofPattern("yyyyMMdd");

  private final ReservationService reservationService;
  private final CompanyRepository companyRepository;
  private final CustomerRepository customerRepository;
  private final CompanySettingsService companySettingsService;
  private final TenantAccessGuard tenantAccessGuard;
  private final Clock clock;

  @Transactional(readOnly = true)
  public GeneratedPdf generateReservationPdf(UUID reservationId) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    Company company =
        companyRepository
            .findById(companyId)
            .orElseThrow(() -> new ResourceNotFoundException("Company not found"));
    ZoneId zoneId = resolveCompanyZone(companyId);
    Instant generatedAt = Instant.now(clock);

    ReservationResponse reservation = reservationService.getReservation(reservationId);
    Customer customer =
        customerRepository
            .findByIdAndCompanyId(reservation.customerId(), companyId)
            .orElse(null);

    byte[] bytes =
        renderPdf(
            generatedAt,
            zoneId,
            document -> {
              addCompanyHeader(document, company, reservation, generatedAt, zoneId);
              addCustomerSection(document, customer, reservation);
              addReservationOverview(document, reservation, zoneId);
              addItemsTable(document, reservation.items());
              addFinancialSummaryBlock(document, reservation);
              addPaymentsTable(document, reservation, zoneId);
            });

    String dateSuffix = FILE_DATE_FORMAT.format(generatedAt.atZone(zoneId).toLocalDate());
    String fileName =
        "reserva-" + shortRef(reservation.id()).toLowerCase(Locale.ROOT) + "-" + dateSuffix + ".pdf";
    return new GeneratedPdf(bytes, fileName);
  }

  private ZoneId resolveCompanyZone(UUID companyId) {
    CompanySettings settings = companySettingsService.resolveSettingsOrDefault(companyId);
    try {
      return companySettingsService.resolveZoneId(settings);
    } catch (RuntimeException ignored) {
      return ZoneId.of("America/Sao_Paulo");
    }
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
      throw new IllegalStateException("Failed to generate reservation PDF", ex);
    }
  }

  private void addCompanyHeader(
      Document document,
      Company company,
      ReservationResponse reservation,
      Instant generatedAt,
      ZoneId zoneId)
      throws DocumentException {
    PdfPTable banner = new PdfPTable(new float[] {62f, 38f});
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
        company.getTaxIdentifier() != null
                && company.getTaxIdentifier().replaceAll("\\D", "").length() == 11
            ? "CPF"
            : "CNPJ";
    Paragraph taxLine =
        new Paragraph(
            docLabel + ": " + BrazilianFormatters.formatTaxIdentifier(company.getTaxIdentifier()),
            FONT_HEADER_SUB);
    taxLine.setSpacingAfter(2f);
    leftCell.addElement(taxLine);

    List<String> contacts = new ArrayList<>();
    if (StringUtils.hasText(company.getEmail())) {
      contacts.add(company.getEmail().trim());
    }
    String phone = BrazilianFormatters.formatPhone(company.getPhone());
    if (phone != null) {
      contacts.add(phone);
    }
    if (!contacts.isEmpty()) {
      Paragraph contactLine = new Paragraph(String.join(" · ", contacts), FONT_HEADER_SUB);
      contactLine.setSpacingAfter(2f);
      leftCell.addElement(contactLine);
    }

    String address = BrazilianFormatters.formatCompanyAddress(company.getAddress());
    if (address != null) {
      leftCell.addElement(new Paragraph(address, FONT_HEADER_SUB));
    }

    PdfPCell rightCell = new PdfPCell();
    rightCell.setBackgroundColor(INDIGO_DARK);
    rightCell.setBorder(Rectangle.NO_BORDER);
    rightCell.setPadding(12f);
    rightCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
    rightCell.setVerticalAlignment(Element.ALIGN_MIDDLE);

    Paragraph titlePara = new Paragraph("Comprovante de Reserva", FONT_TITLE);
    titlePara.setAlignment(Element.ALIGN_RIGHT);
    titlePara.setSpacingAfter(4f);
    rightCell.addElement(titlePara);

    Paragraph refPara =
        new Paragraph("Reserva #" + shortRef(reservation.id()), FONT_HEADER_SUB);
    refPara.setAlignment(Element.ALIGN_RIGHT);
    refPara.setSpacingAfter(4f);
    rightCell.addElement(refPara);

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

  private void addCustomerSection(
      Document document, Customer customer, ReservationResponse reservation)
      throws DocumentException {
    addSectionTitle(document, "Dados do Cliente");

    PdfPTable card = new PdfPTable(new float[] {50f, 50f});
    card.setWidthPercentage(100);
    card.setSpacingAfter(12f);

    String name = customer != null ? customer.getName() : reservation.customerName();
    String rawDoc = customer != null ? customer.getCpf() : reservation.customerCpf();
    String docLabel =
        rawDoc != null && rawDoc.replaceAll("\\D", "").length() == 14 ? "CNPJ" : "CPF";
    String formattedDoc =
        StringUtils.hasText(rawDoc) ? BrazilianFormatters.formatTaxIdentifier(rawDoc) : "Não informado";
    String whatsapp =
        customer != null ? BrazilianFormatters.formatPhone(customer.getWhatsapp()) : null;
    String address =
        customer != null ? BrazilianFormatters.formatCustomerAddress(customer.getAddress()) : null;

    card.addCell(createKeyValueCell("Nome Completo", name, SLATE_900));
    card.addCell(createKeyValueCell(docLabel, formattedDoc, SLATE_900));
    card.addCell(
        createKeyValueCell(
            "Telefone / WhatsApp", whatsapp != null ? whatsapp : "Não informado", SLATE_900));
    card.addCell(
        createKeyValueCell("Endereço", address != null ? address : "Não informado", SLATE_900));

    document.add(card);
  }

  private void addReservationOverview(
      Document document, ReservationResponse reservation, ZoneId zoneId)
      throws DocumentException {
    addSectionTitle(document, "Informações da Reserva");

    PdfPTable grid = new PdfPTable(new float[] {25f, 25f, 25f, 25f});
    grid.setWidthPercentage(100);
    grid.setSpacingAfter(8f);

    grid.addCell(
        createKeyValueCell("Código", "#" + shortRef(reservation.id()), SLATE_900));
    grid.addCell(
        createKeyValueCell(
            "Data da Reserva",
            BrazilianFormatters.formatDate(reservation.reservationDate(), zoneId),
            SLATE_900));
    grid.addCell(
        createKeyValueCell(
            "Previsão de Entrega",
            reservation.expectedDeliveryDate() != null
                ? BrazilianFormatters.formatDate(reservation.expectedDeliveryDate())
                : "Não informada",
            SLATE_900));
    grid.addCell(
        createKeyValueCell(
            "Status da Reserva",
            formatReservationStatus(reservation.status()),
            colorForStatus(reservation.status())));

    document.add(grid);

    if (reservation.deliveredAt() != null || reservation.cancelledAt() != null) {
      PdfPTable timeline = new PdfPTable(1);
      timeline.setWidthPercentage(100);
      timeline.setSpacingAfter(8f);
      if (reservation.deliveredAt() != null) {
        timeline.addCell(
            createKeyValueCell(
                "Entrega Realizada Em",
                BrazilianFormatters.formatDateTime(reservation.deliveredAt(), zoneId),
                EMERALD_700));
      } else if (reservation.cancelledAt() != null) {
        timeline.addCell(
            createKeyValueCell(
                "Cancelada Em",
                BrazilianFormatters.formatDateTime(reservation.cancelledAt(), zoneId),
                ROSE_700));
      }
      document.add(timeline);
    }

    if (StringUtils.hasText(reservation.notes())) {
      PdfPTable notesTable = new PdfPTable(1);
      notesTable.setWidthPercentage(100);
      notesTable.setSpacingAfter(10f);
      notesTable.addCell(createKeyValueCell("Observações", reservation.notes().trim(), SLATE_900));
      document.add(notesTable);
    }
  }

  private void addItemsTable(Document document, List<ReservationItemResponse> items)
      throws DocumentException {
    addSectionTitle(document, "Aves / Produtos Reservados");

    PdfPTable table = new PdfPTable(new float[] {60f, 15f, 25f});
    table.setWidthPercentage(100);
    table.setHeaderRows(1);
    table.setSpacingAfter(12f);

    table.addCell(createHeaderCell("Ave / Produto", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell("Qtd.", Element.ALIGN_RIGHT));
    table.addCell(createHeaderCell("Valor de Referência", Element.ALIGN_RIGHT));

    if (items.isEmpty()) {
      PdfPCell empty = createDataCell("Nenhum item registrado.", Element.ALIGN_LEFT, false);
      empty.setColspan(3);
      table.addCell(empty);
    } else {
      for (int i = 0; i < items.size(); i++) {
        ReservationItemResponse item = items.get(i);
        boolean shaded = i % 2 == 1;
        table.addCell(createDataCell(item.productName(), Element.ALIGN_LEFT, shaded));
        table.addCell(createDataCell(String.valueOf(item.quantity()), Element.ALIGN_RIGHT, shaded));
        table.addCell(
            createDataCell(
                BrazilianFormatters.formatCurrency(item.unitPrice()), Element.ALIGN_RIGHT, shaded));
      }
    }

    document.add(table);
  }

  private void addFinancialSummaryBlock(Document document, ReservationResponse reservation)
      throws DocumentException {
    addSectionTitle(document, "Resumo Financeiro da Reserva");

    PdfPTable summary = new PdfPTable(new float[] {25f, 25f, 25f, 25f});
    summary.setWidthPercentage(100);
    summary.setSpacingAfter(12f);

    summary.addCell(
        createKpiCell(
            "Valor Acordado",
            BrazilianFormatters.formatCurrency(reservation.totalAmount()),
            INDIGO_DARK));
    summary.addCell(
        createKpiCell(
            "Total Pago",
            BrazilianFormatters.formatCurrency(reservation.paidAmount()),
            EMERALD_700));
    summary.addCell(
        createKpiCell(
            "Saldo Restante",
            BrazilianFormatters.formatCurrency(reservation.outstandingBalance()),
            reservation.outstandingBalance().compareTo(BigDecimal.ZERO) > 0
                ? AMBER_700
                : SLATE_900));
    summary.addCell(
        createKpiCell(
            "Progresso (" + reservation.confirmedPaymentsCount() + " pgto(s))",
            reservation.paymentCompletionPercentage().toPlainString().replace('.', ',') + "%",
            INDIGO_DARK));

    document.add(summary);
  }

  private void addPaymentsTable(
      Document document, ReservationResponse reservation, ZoneId zoneId)
      throws DocumentException {
    List<ReservationPaymentResponse> payments = reservation.payments();
    addSectionTitle(document, "Histórico de Pagamentos (" + payments.size() + ")");

    PdfPTable table = new PdfPTable(new float[] {18f, 20f, 16f, 28f, 18f});
    table.setWidthPercentage(100);
    table.setHeaderRows(1);
    table.setSpacingAfter(10f);

    table.addCell(createHeaderCell("Data", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell("Forma", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell("Status", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell("Referência / Obs.", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell("Valor", Element.ALIGN_RIGHT));

    if (payments.isEmpty()) {
      PdfPCell empty =
          createDataCell("Nenhum pagamento registrado até o momento.", Element.ALIGN_LEFT, false);
      empty.setColspan(5);
      table.addCell(empty);
    } else {
      for (int i = 0; i < payments.size(); i++) {
        ReservationPaymentResponse p = payments.get(i);
        boolean shaded = i % 2 == 1;
        List<String> details = new ArrayList<>();
        if (StringUtils.hasText(p.transactionReference())) {
          details.add(p.transactionReference().trim());
        }
        if (StringUtils.hasText(p.notes())) {
          details.add(p.notes().trim());
        }

        table.addCell(
            createDataCell(
                BrazilianFormatters.formatDate(p.paymentDate(), zoneId),
                Element.ALIGN_LEFT,
                shaded));
        table.addCell(
            createDataCell(formatPaymentMethod(p.paymentMethod()), Element.ALIGN_LEFT, shaded));
        table.addCell(
            createDataCell(
                formatPaymentStatus(p.status()),
                Element.ALIGN_LEFT,
                shaded,
                font(8.5f, Font.BOLD, colorForPaymentStatus(p.status()))));
        table.addCell(
            createDataCell(
                details.isEmpty() ? "—" : String.join(" · ", details),
                Element.ALIGN_LEFT,
                shaded));
        table.addCell(
            createDataCell(
                BrazilianFormatters.formatCurrency(p.amount()),
                Element.ALIGN_RIGHT,
                shaded,
                FONT_TD_BOLD));
      }
    }

    document.add(table);

    Paragraph footerNote =
        new Paragraph(
            "Status atual: "
                + formatReservationStatus(reservation.status())
                + " · Identificador: "
                + reservation.id(),
            FONT_SMALL_MUTED);
    footerNote.setSpacingAfter(4f);
    document.add(footerNote);
  }

  private void addSectionTitle(Document document, String title) throws DocumentException {
    Paragraph p = new Paragraph(title, FONT_SECTION);
    p.setSpacingBefore(4f);
    p.setSpacingAfter(5f);
    document.add(p);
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
            StringUtils.hasText(value) ? value : "—", font(9.5f, Font.BOLD, valueColor)));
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

  private static String shortRef(UUID id) {
    return id.toString().substring(0, 8).toUpperCase(Locale.ROOT);
  }

  public static String formatReservationStatus(ReservationStatus status) {
    if (status == null) {
      return "—";
    }
    return switch (status) {
      case PENDING -> "Pendente";
      case PARTIALLY_PAID -> "Parcialmente Paga";
      case FULLY_PAID -> "Totalmente Paga";
      case DELIVERED -> "Entregue";
      case CANCELLED -> "Cancelada";
    };
  }

  private static Color colorForStatus(ReservationStatus status) {
    if (status == null) {
      return SLATE_900;
    }
    return switch (status) {
      case FULLY_PAID, DELIVERED -> EMERALD_700;
      case PARTIALLY_PAID -> INDIGO_DARK;
      case PENDING -> AMBER_700;
      case CANCELLED -> ROSE_700;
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

  private static String formatPaymentStatus(PaymentStatus status) {
    if (status == null) {
      return "—";
    }
    return switch (status) {
      case CONFIRMED -> "Confirmado";
      case CANCELLED -> "Cancelado";
      case REFUNDED -> "Estornado";
    };
  }

  private static Color colorForPaymentStatus(PaymentStatus status) {
    if (status == null) {
      return SLATE_700;
    }
    return switch (status) {
      case CONFIRMED -> EMERALD_700;
      case CANCELLED -> SLATE_500;
      case REFUNDED -> ROSE_700;
    };
  }

  private static Font font(float size, int style, Color color) {
    return FontFactory.getFont(
        FontFactory.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED, size, style, color);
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
