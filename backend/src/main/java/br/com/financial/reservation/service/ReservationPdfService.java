package br.com.financial.reservation.service;

import br.com.financial.common.exception.ResourceNotFoundException;
import br.com.financial.common.util.BrazilianFormatters;
import br.com.financial.company.entity.Company;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.pdf.PdfBrandingRenderer;
import br.com.financial.pdf.PdfBrandingService;
import br.com.financial.pdf.PdfBrandingTheme;
import br.com.financial.pdf.design.PdfTokenResolver;
import br.com.financial.reservation.dto.ReservationInstallmentResponse;
import br.com.financial.reservation.dto.ReservationItemResponse;
import br.com.financial.reservation.dto.ReservationPaymentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.pdf.GeneratedPdf;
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
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class ReservationPdfService {

  private static final Color SLATE_900 = new Color(15, 23, 42);
  private static final Color SLATE_700 = new Color(51, 65, 85);
  private static final Color SLATE_500 = new Color(100, 116, 139);
  private static final Color SLATE_200 = new Color(226, 232, 240);
  private static final Color SLATE_50 = new Color(248, 250, 252);
  private static final Color EMERALD_700 = new Color(4, 120, 87);
  private static final Color AMBER_700 = new Color(180, 83, 9);
  private static final Color ROSE_700 = new Color(190, 18, 60);

  private static final Font FONT_LABEL = font(8, Font.BOLD, SLATE_500);
  private static final Font FONT_TD = font(8.5f, Font.NORMAL, SLATE_900);
  private static final Font FONT_TD_BOLD = font(8.5f, Font.BOLD, SLATE_900);
  private static final Font FONT_SMALL_MUTED = font(8, Font.NORMAL, SLATE_500);
  private static final DateTimeFormatter FILE_DATE_FORMAT =
      DateTimeFormatter.ofPattern("yyyyMMdd");

  private final ReservationService reservationService;
  private final CompanyRepository companyRepository;
  private final CustomerRepository customerRepository;
  private final CompanySettingsService companySettingsService;
  private final PdfBrandingService pdfBrandingService;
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
    PdfBrandingTheme theme = pdfBrandingService.resolveTheme(companyId);
    Instant generatedAt = Instant.now(clock);

    ReservationResponse reservation = reservationService.getReservation(reservationId);
    Customer customer =
        customerRepository
            .findByIdAndCompanyId(reservation.customerId(), companyId)
            .orElse(null);

    boolean isSalle = reservation.isSalleRecord();
    boolean isDirectSalle = reservation.isDirectSalle();
    String refNum =
        BrazilianFormatters.formatRefNumber(reservation.reservationNumber(), reservation.id());
    String reportTitle = isSalle ? "Comprovante de Venda" : "Comprovante de Reserva";
    String reportSubtitle = (isSalle ? "Venda " : "Reserva ") + refNum;
    Map<String, String> tokenCtx =
        PdfTokenResolver.buildContext(company, reportTitle, reportSubtitle, generatedAt, zoneId, 1, 1);

    byte[] bytes =
        PdfBrandingRenderer.renderBrandedDocument(
            company,
            theme,
            reportTitle,
            reportSubtitle,
            generatedAt,
            zoneId,
            document -> {
              addCustomerSection(document, theme, customer, reservation, tokenCtx);
              addReservationOverview(
                  document, theme, reservation, zoneId, isSalle, isDirectSalle, tokenCtx);
              addItemsTable(
                  document, theme, reservation.items(), reservation.totalAmount(), isSalle, tokenCtx);
              if (reservation.installments() != null && !reservation.installments().isEmpty()) {
                addInstallmentsTable(document, theme, reservation, isSalle, tokenCtx);
              }
              addFinancialSummaryBlock(document, theme, reservation, isSalle);
              addPaymentsTable(document, theme, reservation, zoneId, isSalle, tokenCtx);
            });

    String fileName = buildSalePdfFilename(reservation, generatedAt, isSalle);
    return new GeneratedPdf(bytes, fileName);
  }

  private static final ZoneId SAO_PAULO_ZONE = ZoneId.of("America/Sao_Paulo");
  private static final DateTimeFormatter FILE_TIMESTAMP_FORMAT =
      DateTimeFormatter.ofPattern("dd-MM-yyyy-HH-mm-ss").withZone(SAO_PAULO_ZONE);

  private static String buildSalePdfFilename(
      ReservationResponse reservation, Instant generatedAt, boolean isSalle) {
    String fallback = isSalle ? "venda" : "reserva";
    if (reservation.saleName() != null && !reservation.saleName().isBlank()) {
      return sanitizePdfFilename(reservation.saleName(), fallback);
    }
    String customer =
        reservation.customerName() != null && !reservation.customerName().isBlank()
            ? reservation.customerName().trim()
            : "Cliente";
    List<String> distinctProducts =
        reservation.items() == null
            ? List.of()
            : reservation.items().stream()
                .map(ReservationItemResponse::productName)
                .filter(s -> s != null)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
    String productsPart =
        distinctProducts.isEmpty() ? "Produto" : String.join(", ", distinctProducts);
    String timestampPart = FILE_TIMESTAMP_FORMAT.format(generatedAt);

    String base = customer + " - " + productsPart + " - " + timestampPart;
    if (base.length() > 140) {
      int maxProductsLen = Math.max(10, 140 - customer.length() - timestampPart.length() - 9);
      String truncatedProducts =
          productsPart.length() > maxProductsLen
              ? productsPart.substring(0, maxProductsLen - 3) + "..."
              : productsPart;
      base = customer + " - " + truncatedProducts + " - " + timestampPart;
    }
    return sanitizePdfFilename(base, fallback);
  }

  private static String sanitizePdfFilename(String rawName, String fallback) {
    String cleaned =
        rawName == null
            ? ""
            : rawName
                .replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ")
                .replaceAll("\\.{2,}", " ")
                .replaceAll("\\s+", " ")
                .trim();
    while (cleaned.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
      cleaned = cleaned.substring(0, cleaned.length() - 4).trim();
    }
    cleaned = cleaned.replaceAll("^\\.+|\\.+$", "").trim();
    if (cleaned.isEmpty()) {
      cleaned = fallback;
    }
    if (cleaned.length() > 140) {
      cleaned = cleaned.substring(0, 140).trim();
    }
    return cleaned + ".pdf";
  }

  private ZoneId resolveCompanyZone(UUID companyId) {
    CompanySettings settings = companySettingsService.resolveSettingsOrDefault(companyId);
    try {
      return companySettingsService.resolveZoneId(settings);
    } catch (RuntimeException ignored) {
      return ZoneId.of("America/Sao_Paulo");
    }
  }

  private void addCustomerSection(
      Document document,
      PdfBrandingTheme theme,
      Customer customer,
      ReservationResponse reservation,
      Map<String, String> tokenCtx)
      throws DocumentException {
    addSectionTitle(document, theme, "Dados do Cliente");

    PdfPTable card = new PdfPTable(new float[] {50f, 50f});
    card.setWidthPercentage(100);
    card.setSpacingAfter(12f);

    String rawName = customer != null ? customer.getName() : reservation.customerName();
    String name = PdfTokenResolver.resolve(rawName, tokenCtx);
    String rawDoc = customer != null ? customer.getCpf() : reservation.customerCpf();
    String docLabel =
        rawDoc != null && rawDoc.replaceAll("\\D", "").length() == 14 ? "CNPJ" : "CPF";
    String formattedDoc =
        StringUtils.hasText(rawDoc) ? BrazilianFormatters.formatTaxIdentifier(rawDoc) : "Não informado";
    String whatsapp =
        customer != null ? BrazilianFormatters.formatPhone(customer.getWhatsapp()) : null;
    String address =
        customer != null ? BrazilianFormatters.formatCustomerAddress(customer.getAddress()) : null;
    if (address != null) {
      address = PdfTokenResolver.resolve(address, tokenCtx);
    }

    card.addCell(createKeyValueCell("Nome Completo", name, SLATE_900));
    card.addCell(createKeyValueCell(docLabel, formattedDoc, SLATE_900));
    card.addCell(
        createKeyValueCell(
            "Telefone / WhatsApp", whatsapp != null ? whatsapp : "Não informado", SLATE_900));
    card.addCell(
        createKeyValueCell(
            "Endereço",
            StringUtils.hasText(address) ? address : "Não informado",
            SLATE_900));

    document.add(card);
  }

  private void addReservationOverview(
      Document document,
      PdfBrandingTheme theme,
      ReservationResponse reservation,
      ZoneId zoneId,
      boolean isSalle,
      boolean isDirectSalle,
      Map<String, String> tokenCtx)
      throws DocumentException {
    addSectionTitle(
        document,
        theme,
        isSalle ? "Informações da Venda" : "Informações da Reserva");

    PdfPTable grid = new PdfPTable(new float[] {50f, 50f});
    grid.setWidthPercentage(100);
    grid.setSpacingAfter(8f);

    grid.addCell(
        createKeyValueCell(
            "Código",
            BrazilianFormatters.formatRefNumber(
                reservation.reservationNumber(), reservation.id()),
            SLATE_900));
    grid.addCell(
        createKeyValueCell(
            isSalle ? "Data da Venda" : "Data da Reserva",
            BrazilianFormatters.formatDate(reservation.reservationDate(), zoneId),
            SLATE_900));

    document.add(grid);

    boolean showConversionDate = !isDirectSalle && reservation.salleAt() != null;
    if (reservation.cancelledAt() != null || showConversionDate) {
      PdfPTable timeline = new PdfPTable(1);
      timeline.setWidthPercentage(100);
      timeline.setSpacingAfter(8f);
      if (reservation.cancelledAt() != null) {
        timeline.addCell(
            createKeyValueCell(
                "Cancelada Em",
                BrazilianFormatters.formatDateTime(reservation.cancelledAt(), zoneId),
                ROSE_700));
      } else if (showConversionDate) {
        timeline.addCell(
            createKeyValueCell(
                "Convertida em Venda Em",
                BrazilianFormatters.formatDateTime(reservation.salleAt(), zoneId),
                theme.accentHighlight()));
      }
      document.add(timeline);
    }

    if (StringUtils.hasText(reservation.notes())) {
      String resolvedNotes = PdfTokenResolver.resolve(reservation.notes().trim(), tokenCtx);
      if (StringUtils.hasText(resolvedNotes)) {
        PdfPTable notesTable = new PdfPTable(1);
        notesTable.setWidthPercentage(100);
        notesTable.setSpacingAfter(10f);
        notesTable.addCell(createKeyValueCell("Observações", resolvedNotes, SLATE_900));
        document.add(notesTable);
      }
    }
  }

  public record ItemFinalPricing(BigDecimal unitFinalPrice, BigDecimal lineTotalPrice) {}

  private void addItemsTable(
      Document document,
      PdfBrandingTheme theme,
      List<ReservationItemResponse> items,
      BigDecimal totalAmount,
      boolean isSalle,
      Map<String, String> tokenCtx)
      throws DocumentException {
    addSectionTitle(
        document, theme, isSalle ? "Aves / Produtos" : "Aves / Produtos Reservados");

    PdfPTable table = new PdfPTable(new float[] {46f, 12f, 21f, 21f});
    table.setWidthPercentage(100);
    table.setHeaderRows(1);
    table.setSpacingAfter(12f);

    table.addCell(createHeaderCell(theme, "Ave / Produto", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell(theme, "Qtd.", Element.ALIGN_RIGHT));
    table.addCell(createHeaderCell(theme, "Valor Unitário", Element.ALIGN_RIGHT));
    table.addCell(createHeaderCell(theme, "Valor Total", Element.ALIGN_RIGHT));

    if (items == null || items.isEmpty()) {
      PdfPCell empty = createDataCell("Nenhum item registrado.", Element.ALIGN_LEFT, false);
      empty.setColspan(4);
      table.addCell(empty);
    } else {
      List<ItemFinalPricing> pricings = resolveItemFinalPricings(items, totalAmount);
      BigDecimal totalSum = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
      for (int i = 0; i < items.size(); i++) {
        ReservationItemResponse item = items.get(i);
        ItemFinalPricing pricing = pricings.get(i);
        boolean shaded = i % 2 == 1;
        String resolvedProductName = PdfTokenResolver.resolve(item.productName(), tokenCtx);
        table.addCell(createDataCell(resolvedProductName, Element.ALIGN_LEFT, shaded));
        table.addCell(createDataCell(String.valueOf(item.quantity()), Element.ALIGN_RIGHT, shaded));
        table.addCell(
            createDataCell(
                BrazilianFormatters.formatCurrency(pricing.unitFinalPrice()),
                Element.ALIGN_RIGHT,
                shaded));
        table.addCell(
            createDataCell(
                BrazilianFormatters.formatCurrency(pricing.lineTotalPrice()),
                Element.ALIGN_RIGHT,
                shaded,
                FONT_TD_BOLD));
        totalSum = totalSum.add(pricing.lineTotalPrice());
      }

      PdfPCell totalLabelCell = new PdfPCell(new Phrase("Total", FONT_TD_BOLD));
      totalLabelCell.setColspan(3);
      totalLabelCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
      totalLabelCell.setBackgroundColor(theme.softTint());
      totalLabelCell.setBorderColor(theme.borderAccent());
      totalLabelCell.setPadding(6f);
      table.addCell(totalLabelCell);

      PdfPCell totalValueCell =
          new PdfPCell(new Phrase(BrazilianFormatters.formatCurrency(totalSum), FONT_TD_BOLD));
      totalValueCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
      totalValueCell.setBackgroundColor(theme.softTint());
      totalValueCell.setBorderColor(theme.borderAccent());
      totalValueCell.setPadding(6f);
      table.addCell(totalValueCell);
    }

    document.add(table);
  }

  public static List<ItemFinalPricing> resolveItemFinalPricings(
      List<ReservationItemResponse> items, BigDecimal totalAmount) {
    if (items == null || items.isEmpty()) {
      return List.of();
    }
    BigDecimal zero = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    boolean anyExplicitFinalUnit = items.stream().anyMatch(i -> i.finalUnitPrice() != null);
    List<ItemFinalPricing> result = new ArrayList<>(items.size());
    if (anyExplicitFinalUnit) {
      for (ReservationItemResponse item : items) {
        int qty = item.quantity() != null && item.quantity() > 0 ? item.quantity() : 0;
        BigDecimal unitFinal =
            item.finalUnitPrice() != null && item.finalUnitPrice().compareTo(BigDecimal.ZERO) > 0
                ? item.finalUnitPrice().setScale(2, RoundingMode.HALF_UP)
                : zero;
        BigDecimal lineTotal =
            unitFinal.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
        result.add(new ItemFinalPricing(unitFinal, lineTotal));
      }
      return List.copyOf(result);
    }

    List<BigDecimal> lineTotals = resolveItemFinalPrices(items, totalAmount);
    for (int i = 0; i < items.size(); i++) {
      ReservationItemResponse item = items.get(i);
      int qty = item.quantity() != null && item.quantity() > 0 ? item.quantity() : 0;
      BigDecimal lineTotal = lineTotals.get(i);
      BigDecimal unitFinal =
          qty > 0 ? lineTotal.divide(BigDecimal.valueOf(qty), 2, RoundingMode.HALF_UP) : lineTotal;
      result.add(new ItemFinalPricing(unitFinal, lineTotal));
    }
    return List.copyOf(result);
  }

  public static List<BigDecimal> resolveItemFinalPrices(
      List<ReservationItemResponse> items, BigDecimal totalAmount) {
    if (items == null || items.isEmpty()) {
      return List.of();
    }
    BigDecimal zero = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    BigDecimal totalFinal =
        totalAmount != null && totalAmount.compareTo(BigDecimal.ZERO) > 0
            ? totalAmount.setScale(2, RoundingMode.HALF_UP)
            : zero;
    int n = items.size();
    if (n == 1) {
      return List.of(totalFinal);
    }
    if (totalFinal.compareTo(BigDecimal.ZERO) == 0) {
      List<BigDecimal> zeros = new ArrayList<>(n);
      for (int i = 0; i < n; i++) {
        zeros.add(zero);
      }
      return List.copyOf(zeros);
    }

    BigInteger[] weights = new BigInteger[n];
    BigInteger sumWeights = BigInteger.ZERO;
    int[] quantities = new int[n];
    for (int i = 0; i < n; i++) {
      ReservationItemResponse item = items.get(i);
      int qty = item.quantity() != null && item.quantity() > 0 ? item.quantity() : 0;
      quantities[i] = qty;
      BigDecimal refUnit =
          item.unitPrice() != null && item.unitPrice().compareTo(BigDecimal.ZERO) > 0
              ? item.unitPrice().setScale(2, RoundingMode.HALF_UP)
              : zero;
      BigInteger refLineCents =
          refUnit.movePointRight(2).toBigIntegerExact().multiply(BigInteger.valueOf(qty));
      weights[i] = refLineCents;
      sumWeights = sumWeights.add(refLineCents);
    }

    if (sumWeights.compareTo(BigInteger.ZERO) == 0) {
      for (int i = 0; i < n; i++) {
        weights[i] = BigInteger.valueOf(quantities[i]);
        sumWeights = sumWeights.add(weights[i]);
      }
    }
    if (sumWeights.compareTo(BigInteger.ZERO) == 0) {
      Arrays.fill(weights, BigInteger.ONE);
      sumWeights = BigInteger.valueOf(n);
    }

    BigInteger totalCents = totalFinal.movePointRight(2).toBigIntegerExact();
    BigInteger[] cents = new BigInteger[n];
    BigInteger[] remainders = new BigInteger[n];
    BigInteger allocated = BigInteger.ZERO;
    for (int i = 0; i < n; i++) {
      BigInteger[] qr = totalCents.multiply(weights[i]).divideAndRemainder(sumWeights);
      cents[i] = qr[0];
      remainders[i] = qr[1];
      allocated = allocated.add(qr[0]);
    }

    int leftover = totalCents.subtract(allocated).intValueExact();
    if (leftover > 0) {
      Integer[] order = new Integer[n];
      for (int i = 0; i < n; i++) {
        order[i] = i;
      }
      Arrays.sort(
          order,
          Comparator.<Integer, BigInteger>comparing(idx -> remainders[idx], Comparator.reverseOrder())
              .thenComparing(idx -> weights[idx], Comparator.reverseOrder())
              .thenComparingInt(idx -> idx));
      for (int i = 0; i < leftover; i++) {
        cents[order[i]] = cents[order[i]].add(BigInteger.ONE);
      }
    }

    List<BigDecimal> result = new ArrayList<>(n);
    for (int i = 0; i < n; i++) {
      result.add(new BigDecimal(cents[i], 2));
    }
    return List.copyOf(result);
  }

  private void addFinancialSummaryBlock(
      Document document,
      PdfBrandingTheme theme,
      ReservationResponse reservation,
      boolean isSalle)
      throws DocumentException {
    addSectionTitle(
        document,
        theme,
        isSalle ? "Resumo Financeiro da Venda" : "Resumo Financeiro da Reserva");

    PdfPTable summary = new PdfPTable(new float[] {25f, 25f, 25f, 25f});
    summary.setWidthPercentage(100);
    summary.setSpacingAfter(12f);

    summary.addCell(
        createKpiCell(
            theme,
            "Valor Acordado",
            BrazilianFormatters.formatCurrency(reservation.totalAmount()),
            theme.accentHighlight()));
    summary.addCell(
        createKpiCell(
            theme,
            "Total Pago",
            BrazilianFormatters.formatCurrency(reservation.paidAmount()),
            EMERALD_700));
    summary.addCell(
        createKpiCell(
            theme,
            "Saldo Restante",
            BrazilianFormatters.formatCurrency(reservation.outstandingBalance()),
            reservation.outstandingBalance().compareTo(BigDecimal.ZERO) > 0
                ? AMBER_700
                : SLATE_900));
    summary.addCell(
        createKpiCell(
            theme,
            "Progresso (" + reservation.confirmedPaymentsCount() + " pgto(s))",
            reservation.paymentCompletionPercentage().toPlainString().replace('.', ',') + "%",
            theme.accentHighlight()));

    document.add(summary);
  }

  private void addInstallmentsTable(
      Document document,
      PdfBrandingTheme theme,
      ReservationResponse reservation,
      boolean isSalle,
      Map<String, String> tokenCtx)
      throws DocumentException {
    List<ReservationInstallmentResponse> installments = reservation.installments();
    addSectionTitle(
        document,
        theme,
        (isSalle ? "Parcelas da Venda (" : "Parcelas da Reserva (") + installments.size() + ")");

    PdfPTable table = new PdfPTable(new float[] {27f, 13f, 16f, 14f, 15f, 15f});
    table.setWidthPercentage(100);
    table.setHeaderRows(1);
    table.setSpacingAfter(12f);

    table.addCell(createHeaderCell(theme, "Parcela", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell(theme, "Vencimento", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell(theme, "Status", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell(theme, "Valor", Element.ALIGN_RIGHT));
    table.addCell(createHeaderCell(theme, "Pago", Element.ALIGN_RIGHT));
    table.addCell(createHeaderCell(theme, "Saldo", Element.ALIGN_RIGHT));

    int totalInstallments = installments.size();
    for (int i = 0; i < installments.size(); i++) {
      ReservationInstallmentResponse inst = installments.get(i);
      boolean shaded = i % 2 == 1;
      String baseLabel =
          isSalle
              ? BrazilianFormatters.formatSaleInstallmentLabelPtBr(
                  reservation.reservationNumber(),
                  reservation.id(),
                  inst.installmentNumber(),
                  totalInstallments)
              : BrazilianFormatters.formatReservationInstallmentLabelPtBr(
                  reservation.reservationNumber(),
                  reservation.id(),
                  inst.installmentNumber(),
                  totalInstallments);
      String resolvedDesc =
          StringUtils.hasText(inst.description())
              ? PdfTokenResolver.resolve(inst.description().trim(), tokenCtx)
              : "";
      String label =
          StringUtils.hasText(resolvedDesc) ? baseLabel + " (" + resolvedDesc + ")" : baseLabel;
      table.addCell(createDataCell(label, Element.ALIGN_LEFT, shaded, FONT_TD_BOLD));
      table.addCell(
          createDataCell(
              inst.dueDate() != null ? BrazilianFormatters.formatDate(inst.dueDate()) : "—",
              Element.ALIGN_LEFT,
              shaded));
      table.addCell(
          createDataCell(
              formatInstallmentStatus(inst.status()),
              Element.ALIGN_LEFT,
              shaded,
              fontForInstallmentStatus(inst.status(), theme)));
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

    document.add(table);
  }

  private void addPaymentsTable(
      Document document,
      PdfBrandingTheme theme,
      ReservationResponse reservation,
      ZoneId zoneId,
      boolean isSalle,
      Map<String, String> tokenCtx)
      throws DocumentException {
    List<ReservationPaymentResponse> payments = reservation.payments();
    addSectionTitle(document, theme, "Histórico de Pagamentos (" + payments.size() + ")");

    PdfPTable table = new PdfPTable(new float[] {11f, 27f, 11f, 11f, 13f, 14f, 13f});
    table.setWidthPercentage(100);
    table.setHeaderRows(1);
    table.setSpacingAfter(10f);

    table.addCell(createHeaderCell(theme, "Data", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell(theme, "Pagamento", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell(theme, "Parcela", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell(theme, "Forma", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell(theme, "Status", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell(theme, "Referência / Obs.", Element.ALIGN_LEFT));
    table.addCell(createHeaderCell(theme, "Valor", Element.ALIGN_RIGHT));

    if (payments.isEmpty()) {
      PdfPCell empty =
          createDataCell("Nenhum pagamento registrado até o momento.", Element.ALIGN_LEFT, false);
      empty.setColspan(7);
      table.addCell(empty);
    } else {
      int totalInstallments =
          reservation.installments() != null ? reservation.installments().size() : 0;
      for (int i = 0; i < payments.size(); i++) {
        ReservationPaymentResponse p = payments.get(i);
        boolean shaded = i % 2 == 1;
        List<String> details = new ArrayList<>();
        if (StringUtils.hasText(p.transactionReference())) {
          String ref = PdfTokenResolver.resolve(p.transactionReference().trim(), tokenCtx);
          if (StringUtils.hasText(ref)) {
            details.add(ref);
          }
        }
        if (StringUtils.hasText(p.notes())) {
          String note = PdfTokenResolver.resolve(p.notes().trim(), tokenCtx);
          if (StringUtils.hasText(note)) {
            details.add(note);
          }
        }
        String paymentLabel =
            p.paymentNumber() != null
                ? (isSalle
                    ? BrazilianFormatters.formatSalePaymentLabelPtBr(
                        reservation.reservationNumber(),
                        reservation.id(),
                        p.paymentNumber(),
                        p.expectedPayments())
                    : BrazilianFormatters.formatReservationPaymentLabelPtBr(
                        reservation.reservationNumber(),
                        reservation.id(),
                        p.paymentNumber(),
                        p.expectedPayments()))
                : "—";
        String instLabel =
            p.installmentNumber() != null
                ? "Parcela "
                    + p.installmentNumber()
                    + ((p.totalInstallments() != null ? p.totalInstallments() : totalInstallments) > 0
                        ? "/" + (p.totalInstallments() != null ? p.totalInstallments() : totalInstallments)
                        : "")
                : (p.downPayment() ? "Entrada" : "Avulso");

        table.addCell(
            createDataCell(
                BrazilianFormatters.formatDate(p.paymentDate(), zoneId),
                Element.ALIGN_LEFT,
                shaded));
        table.addCell(createDataCell(paymentLabel, Element.ALIGN_LEFT, shaded, FONT_TD_BOLD));
        table.addCell(createDataCell(instLabel, Element.ALIGN_LEFT, shaded));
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

  private void addSectionTitle(Document document, PdfBrandingTheme theme, String title)
      throws DocumentException {
    Paragraph p = new Paragraph(title, theme.sectionFont());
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

  private static PdfPCell createKpiCell(
      PdfBrandingTheme theme, String label, String value, Color valueColor) {
    PdfPCell cell = new PdfPCell();
    cell.setBorderColor(theme.borderAccent());
    cell.setBackgroundColor(theme.softTint());
    cell.setPadding(8f);
    Paragraph l = new Paragraph(label.toUpperCase(Locale.ROOT), FONT_LABEL);
    l.setSpacingAfter(3f);
    cell.addElement(l);
    cell.addElement(new Paragraph(value, font(11f, Font.BOLD, valueColor)));
    return cell;
  }

  private static PdfPCell createHeaderCell(PdfBrandingTheme theme, String text, int align) {
    PdfPCell cell = new PdfPCell(new Phrase(text, theme.tableHeaderFont()));
    cell.setBackgroundColor(theme.tableHeaderBg());
    cell.setBorderColor(theme.borderAccent());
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
      case CONFIRMED -> "Confirmada";
      case SALLE -> "Venda";
      case CANCELLED -> "Cancelada";
    };
  }

  private static Color colorForStatus(ReservationStatus status, PdfBrandingTheme theme) {
    if (status == null) {
      return SLATE_900;
    }
    return switch (status) {
      case SALLE -> theme.accentHighlight();
      case CONFIRMED -> theme.primary();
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

  private static String formatInstallmentStatus(InstallmentStatus status) {
    if (status == null) {
      return "—";
    }
    return switch (status) {
      case PAID -> "Pago";
      case PARTIALLY_PAID -> "Parcialmente Pago";
      case PENDING -> "Pendente";
      case OVERDUE -> "Em Atraso";
    };
  }

  private static Font fontForInstallmentStatus(InstallmentStatus status, PdfBrandingTheme theme) {
    if (status == null) {
      return FONT_TD;
    }
    Color color =
        switch (status) {
          case PAID -> EMERALD_700;
          case PARTIALLY_PAID -> theme.accentHighlight();
          case PENDING -> AMBER_700;
          case OVERDUE -> ROSE_700;
        };
    return font(8.5f, Font.BOLD, color);
  }

  private static Font font(float size, int style, Color color) {
    return FontFactory.getFont(
        FontFactory.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED, size, style, color);
  }
}
