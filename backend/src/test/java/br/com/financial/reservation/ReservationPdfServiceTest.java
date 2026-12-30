package br.com.financial.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.financial.company.entity.Company;
import br.com.financial.company.entity.CompanyAddress;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.entity.CustomerAddress;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.pdf.GeneratedPdf;
import br.com.financial.pdf.PdfBrandingService;
import br.com.financial.pdf.PdfBrandingTheme;
import br.com.financial.pdf.design.CompanyPdfSettingsResponse;
import br.com.financial.pdf.design.PdfCanvasElement;
import br.com.financial.pdf.design.PdfDesignDocument;
import br.com.financial.reservation.dto.ReservationInstallmentResponse;
import br.com.financial.reservation.dto.ReservationItemResponse;
import br.com.financial.reservation.dto.ReservationPaymentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.entity.ReservationFinancialStatus;
import br.com.financial.reservation.entity.ReservationOrigin;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.service.ReservationPdfService;
import br.com.financial.reservation.service.ReservationService;
import br.com.financial.security.TenantAccessGuard;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.service.CompanySettingsService;
import br.com.financial.support.TestFileFixtures;
import com.lowagie.text.pdf.PRStream;
import com.lowagie.text.pdf.PdfDictionary;
import com.lowagie.text.pdf.PdfName;
import com.lowagie.text.pdf.PdfObject;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReservationPdfServiceTest {

  private ReservationService reservationService;
  private CompanyRepository companyRepository;
  private CustomerRepository customerRepository;
  private CompanySettingsService companySettingsService;
  private PdfBrandingService pdfBrandingService;
  private TenantAccessGuard tenantAccessGuard;
  private ReservationPdfService pdfService;

  private UUID companyId;
  private UUID customerId;

  @BeforeEach
  void setUp() {
    reservationService = mock(ReservationService.class);
    companyRepository = mock(CompanyRepository.class);
    customerRepository = mock(CustomerRepository.class);
    companySettingsService = mock(CompanySettingsService.class);
    pdfBrandingService = mock(PdfBrandingService.class);
    tenantAccessGuard = mock(TenantAccessGuard.class);

    Clock fixedClock = Clock.fixed(Instant.parse("2026-07-20T15:00:00Z"), ZoneOffset.UTC);
    pdfService =
        new ReservationPdfService(
            reservationService,
            companyRepository,
            customerRepository,
            companySettingsService,
            pdfBrandingService,
            tenantAccessGuard,
            fixedClock);

    companyId = UUID.randomUUID();
    customerId = UUID.randomUUID();
    when(tenantAccessGuard.requireTenantId()).thenReturn(companyId);

    CompanySettings settings = new CompanySettings();
    settings.setCompanyId(companyId);
    settings.setTimezone("America/Sao_Paulo");
    when(companySettingsService.resolveSettingsOrDefault(companyId)).thenReturn(settings);
    when(companySettingsService.resolveZoneId(settings)).thenReturn(ZoneId.of("America/Sao_Paulo"));
    when(pdfBrandingService.resolveTheme(companyId))
        .thenReturn(PdfBrandingTheme.resolve(null, null, null, null));
  }

  private ReservationResponse buildReservation(
      UUID reservationId,
      Integer number,
      String customerName,
      String customerCpf,
      BigDecimal total,
      BigDecimal paid,
      BigDecimal outstanding,
      BigDecimal pct,
      int confirmedCount,
      ReservationStatus status,
      ReservationFinancialStatus financialStatus,
      LocalDate expectedDelivery,
      String notes,
      List<ReservationItemResponse> items,
      List<ReservationPaymentResponse> payments) {
    return new ReservationResponse(
        reservationId,
        number,
        null,
        customerId,
        customerName,
        customerCpf,
        null,
        Instant.parse("2026-07-01T14:00:00Z"),
        expectedDelivery,
        total,
        BigDecimal.ZERO,
        null,
        paid,
        outstanding,
        pct,
        confirmedCount,
        status,
        financialStatus,
        status.allowedTransitions(),
        true,
        notes,
        null,
        null,
        null,
        Instant.parse("2026-07-01T14:00:00Z"),
        Instant.parse("2026-07-10T14:00:00Z"),
        items,
        List.of(),
        payments,
        List.of());
  }

  @Test
  void shouldGenerateReservationPdfWithBrazilianFormattingAndPaymentHistory() throws Exception {
    Company company = new Company();
    company.setId(companyId);
    company.setName("Criadouro Real Aves Ltda");
    company.setTaxIdentifier("11222333000181");
    company.setEmail("contato@criadouroreal.com.br");
    company.setPhone("5511999998888");
    company.setAddress(
        new CompanyAddress(
            "01310100", "Av. Paulista", "1500", "Conj 4", "Bela Vista", "Sao Paulo", "SP"));
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));

    Customer customer = new Customer();
    customer.setId(customerId);
    customer.setCompanyId(companyId);
    customer.setName("Mariana Costa");
    customer.setCpf("52998224725");
    customer.setWhatsapp("5511988887777");
    customer.setAddress(
        new CustomerAddress(
            "20040020", "Rua do Ouvidor", "88", null, "Centro", "Rio de Janeiro", "RJ"));
    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.of(customer));

    UUID reservationId = UUID.randomUUID();
    ReservationResponse reservation =
        buildReservation(
            reservationId,
            1,
            "Mariana Costa",
            "52998224725",
            new BigDecimal("5000.00"),
            new BigDecimal("1700.00"),
            new BigDecimal("3300.00"),
            new BigDecimal("34.00"),
            2,
            ReservationStatus.CONFIRMED,
            ReservationFinancialStatus.PARTIALLY_PAID,
            LocalDate.of(2026, 8, 15),
            "Entrega combinada apos desmame",
            List.of(
                new ReservationItemResponse(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    "Arara Caninde",
                    1,
                    new BigDecimal("5500.00"))),
            List.of(
                new ReservationPaymentResponse(
                    UUID.randomUUID(),
                    reservationId,
                    new BigDecimal("500.00"),
                    PaymentMethod.PIX,
                    Instant.parse("2026-07-01T15:00:00Z"),
                    PaymentStatus.CONFIRMED,
                    "PIX-001",
                    "Sinal inicial",
                    Instant.parse("2026-07-01T15:00:00Z")),
                new ReservationPaymentResponse(
                    UUID.randomUUID(),
                    reservationId,
                    new BigDecimal("1200.00"),
                    PaymentMethod.BANK_TRANSFER,
                    Instant.parse("2026-07-10T15:00:00Z"),
                    PaymentStatus.CONFIRMED,
                    "TED-002",
                    null,
                    Instant.parse("2026-07-10T15:00:00Z"))));
    when(reservationService.getReservation(reservationId)).thenReturn(reservation);

    GeneratedPdf generated = pdfService.generateReservationPdf(reservationId);
    assertThat(generated.fileName()).isEqualTo("Mariana Costa - Arara Caninde - 20-07-2026-12-00-00.pdf");
    assertThat(generated.content()).isNotEmpty();

    String normalizedText = extractPdfText(generated.content()).replace('\u00a0', ' ');
    assertThat(normalizedText).contains("Criadouro Real Aves Ltda");
    assertThat(normalizedText).contains("11.222.333/0001-81");
    assertThat(normalizedText).contains("Mariana Costa");
    assertThat(normalizedText).contains("529.982.247-25");
    assertThat(normalizedText).contains("Arara Caninde");
    assertThat(normalizedText).contains("01/07/2026");
    assertThat(normalizedText).contains("R$ 5.000,00");
    assertThat(normalizedText).contains("R$ 1.700,00");
    assertThat(normalizedText).contains("R$ 3.300,00");
    assertThat(normalizedText).contains("Confirmada");
    assertThat(normalizedText).contains("PIX");
    assertThat(normalizedText).contains("R$ 500,00");
    assertThat(normalizedText).contains("R$ 1.200,00");
    assertThat(normalizedText).contains("34,00%");
    assertThat(normalizedText)
        .contains("Valor Unitário")
        .contains("Valor Total")
        .contains("Total R$ 5.000,00")
        .doesNotContain("Valor de Referência")
        .doesNotContain("5.500,00");
  }

  @Test
  void shouldDisplayUnitFinalPriceAndTotalSumForSingleItemWithMultipleQuantity()
      throws Exception {
    Company company = new Company();
    company.setId(companyId);
    company.setName("Aviario Final");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.empty());

    UUID reservationId = UUID.randomUUID();
    when(reservationService.getReservation(reservationId))
        .thenReturn(
            buildReservation(
                reservationId,
                5,
                "Carlos Mendes",
                null,
                new BigDecimal("850.00"),
                BigDecimal.ZERO,
                new BigDecimal("850.00"),
                BigDecimal.ZERO,
                0,
                ReservationStatus.SALLE,
                ReservationFinancialStatus.UNPAID,
                null,
                null,
                List.of(
                    new ReservationItemResponse(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "Calopsita Cara Branca",
                        2,
                        new BigDecimal("500.00"),
                        new BigDecimal("425.00"))),
                List.of()));

    String normalizedText = extractPdfText(pdfService.generateReservationPdf(reservationId).content());
    assertThat(normalizedText)
        .contains("Valor Unitário")
        .contains("Valor Total")
        .contains("R$ 425,00")
        .contains("R$ 850,00")
        .contains("Total R$ 850,00")
        .doesNotContain("Valor de Referência")
        .doesNotContain("500,00")
        .doesNotContain("1.000,00");
  }

  @Test
  void shouldDisplayExplicitUnitFinalPricesAndTotalSumAcrossMultipleItemsWithoutLeakingReferenceValues()
      throws Exception {
    Company company = new Company();
    company.setId(companyId);
    company.setName("Aviario Multi");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.empty());

    UUID reservationId = UUID.randomUUID();
    when(reservationService.getReservation(reservationId))
        .thenReturn(
            buildReservation(
                reservationId,
                12,
                "Fernanda Alves",
                null,
                new BigDecimal("6100.00"),
                BigDecimal.ZERO,
                new BigDecimal("6100.00"),
                BigDecimal.ZERO,
                0,
                ReservationStatus.SALLE,
                ReservationFinancialStatus.UNPAID,
                null,
                null,
                List.of(
                    new ReservationItemResponse(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "Arara Azul",
                        1,
                        new BigDecimal("6000.00"),
                        new BigDecimal("5200.00")),
                    new ReservationItemResponse(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "Calopsita",
                        2,
                        new BigDecimal("500.00"),
                        new BigDecimal("450.00"))),
                List.of()));

    String normalizedText = extractPdfText(pdfService.generateReservationPdf(reservationId).content());
    assertThat(normalizedText)
        .contains("Valor Unitário")
        .contains("Valor Total")
        .contains("R$ 5.200,00")
        .contains("R$ 450,00")
        .contains("R$ 900,00")
        .contains("Total R$ 6.100,00")
        .doesNotContain("Valor de Referência")
        .doesNotContain("6.000,00")
        .doesNotContain("500,00")
        .doesNotContain("7.000,00");
  }

  @Test
  void shouldResolveItemFinalPricesWithExactCentRoundingAndFallbacks() {
    List<BigDecimal> threeWay =
        ReservationPdfService.resolveItemFinalPrices(
            List.of(
                new ReservationItemResponse(
                    UUID.randomUUID(), UUID.randomUUID(), "A", 1, new BigDecimal("100.00")),
                new ReservationItemResponse(
                    UUID.randomUUID(), UUID.randomUUID(), "B", 1, new BigDecimal("100.00")),
                new ReservationItemResponse(
                    UUID.randomUUID(), UUID.randomUUID(), "C", 1, new BigDecimal("100.00"))),
            new BigDecimal("100.00"));
    assertThat(threeWay)
        .containsExactly(
            new BigDecimal("33.34"), new BigDecimal("33.33"), new BigDecimal("33.33"));
    assertThat(threeWay.stream().reduce(BigDecimal.ZERO, BigDecimal::add))
        .isEqualByComparingTo("100.00");

    List<BigDecimal> unequal =
        ReservationPdfService.resolveItemFinalPrices(
            List.of(
                new ReservationItemResponse(
                    UUID.randomUUID(), UUID.randomUUID(), "A", 1, new BigDecimal("200.00")),
                new ReservationItemResponse(
                    UUID.randomUUID(), UUID.randomUUID(), "B", 1, new BigDecimal("100.00"))),
            new BigDecimal("100.00"));
    assertThat(unequal).containsExactly(new BigDecimal("66.67"), new BigDecimal("33.33"));
    assertThat(unequal.stream().reduce(BigDecimal.ZERO, BigDecimal::add))
        .isEqualByComparingTo("100.00");

    List<BigDecimal> surcharge =
        ReservationPdfService.resolveItemFinalPrices(
            List.of(
                new ReservationItemResponse(
                    UUID.randomUUID(), UUID.randomUUID(), "A", 1, new BigDecimal("1000.00")),
                new ReservationItemResponse(
                    UUID.randomUUID(), UUID.randomUUID(), "B", 1, new BigDecimal("1000.00"))),
            new BigDecimal("2500.00"));
    assertThat(surcharge).containsExactly(new BigDecimal("1250.00"), new BigDecimal("1250.00"));

    List<BigDecimal> zeroRefFallback =
        ReservationPdfService.resolveItemFinalPrices(
            List.of(
                new ReservationItemResponse(
                    UUID.randomUUID(), UUID.randomUUID(), "A", 2, BigDecimal.ZERO),
                new ReservationItemResponse(
                    UUID.randomUUID(), UUID.randomUUID(), "B", 1, BigDecimal.ZERO)),
            new BigDecimal("300.00"));
    assertThat(zeroRefFallback)
        .containsExactly(new BigDecimal("200.00"), new BigDecimal("100.00"));

    List<BigDecimal> zeroTotal =
        ReservationPdfService.resolveItemFinalPrices(
            List.of(
                new ReservationItemResponse(
                    UUID.randomUUID(), UUID.randomUUID(), "A", 1, new BigDecimal("100.00")),
                new ReservationItemResponse(
                    UUID.randomUUID(), UUID.randomUUID(), "B", 1, new BigDecimal("200.00"))),
            BigDecimal.ZERO);
    assertThat(zeroTotal).containsExactly(new BigDecimal("0.00"), new BigDecimal("0.00"));

    assertThat(ReservationPdfService.resolveItemFinalPrices(List.of(), new BigDecimal("100.00")))
        .isEmpty();
    assertThat(ReservationPdfService.resolveItemFinalPrices(null, new BigDecimal("100.00")))
        .isEmpty();
  }

  @Test
  void shouldRenderCustomPdfHeaderAndFooterDesign() throws Exception {
    Company company = new Company();
    company.setId(companyId);
    company.setName("Empresa Custom PDF");
    company.setLegalName("Custom PDF Ltda");
    company.setTaxIdentifier("45997418000153");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.empty());

    PdfDesignDocument header =
        new PdfDesignDocument(
            2, 523f, 64f, 28f, 36f, 28f, 36f, "#0F172A", 1f, null, 0f, "#10B981", 2f, false, 4f,
            List.of(
                PdfCanvasElement.text(
                    "h1", "Custom Title", 12f, 16f, 490f, 30f, 1,
                    "CABECALHO CUSTOM: {{company.name}}",
                    "HELVETICA", 14f, true, false, "LEFT", "MIDDLE", "#FFFFFF")));
    PdfDesignDocument footer =
        new PdfDesignDocument(
            2, 523f, 28f, 28f, 36f, 28f, 36f, "#FFFFFF", 1f, "#CBD5E1", 1f, null, 0f, false, 4f,
            List.of(
                PdfCanvasElement.text(
                    "f1", "Custom Footer", 12f, 6f, 490f, 16f, 1,
                    "RODAPE CUSTOM {{company.legal_name}} - Página {{page.number}} de {{page.total}}",
                    "HELVETICA", 8f, false, false, "CENTER", "MIDDLE", "#475569")));

    PdfBrandingTheme theme = PdfBrandingTheme.resolve(null, null, null, null);
    theme.withPdfDesign(
        new CompanyPdfSettingsResponse(
            UUID.randomUUID(), companyId, "A4", "PORTRAIT", true, header, true, footer, true,
            Instant.now()),
        company);
    when(pdfBrandingService.resolveTheme(companyId)).thenReturn(theme);

    UUID reservationId = UUID.randomUUID();
    when(reservationService.getReservation(reservationId))
        .thenReturn(
            buildReservation(
                reservationId, 10, "Cliente X", null,
                new BigDecimal("500.00"), BigDecimal.ZERO, new BigDecimal("500.00"),
                BigDecimal.ZERO, 0, ReservationStatus.SALLE, ReservationFinancialStatus.UNPAID,
                null, null, List.of(), List.of()));

    String text = extractPdfText(pdfService.generateReservationPdf(reservationId).content());
    assertThat(text)
        .contains("CABECALHO CUSTOM: Empresa Custom PDF")
        .contains("RODAPE CUSTOM Custom PDF Ltda - Página 1 de 1")
        .doesNotContain("{{")
        .doesNotContain("}}");
  }

  @Test
  void shouldResolvePlaceholdersInDefaultHeaderFooterAndNotesWithoutRawTemplateSyntax()
      throws Exception {
    Company company = new Company();
    company.setId(companyId);
    company.setName("SOLVTECH");
    company.setLegalName("SOLVTECH SISTEMAS LTDA");
    company.setCnpj("11222333000181");
    company.setTaxIdentifier("11222333000181");
    company.setEmail("financeiro@solvtech.com.br");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.empty());

    PdfBrandingTheme theme = PdfBrandingTheme.resolve(null, null, null, null);
    theme.withPdfDesign(
        new CompanyPdfSettingsResponse(
            UUID.randomUUID(),
            companyId,
            "A4",
            "PORTRAIT",
            true,
            br.com.financial.pdf.design.DefaultPdfDesigns.defaultHeader(),
            true,
            br.com.financial.pdf.design.DefaultPdfDesigns.defaultFooter(),
            true,
            Instant.now()),
        company);
    when(pdfBrandingService.resolveTheme(companyId)).thenReturn(theme);

    UUID reservationId = UUID.randomUUID();
    when(reservationService.getReservation(reservationId))
        .thenReturn(
            buildReservation(
                reservationId,
                42,
                "Cliente Solvtech",
                null,
                new BigDecimal("1200.00"),
                new BigDecimal("1200.00"),
                BigDecimal.ZERO,
                new BigDecimal("100.00"),
                1,
                ReservationStatus.SALLE,
                ReservationFinancialStatus.PAID,
                null,
                "Emitido por {{company.name}} ({{company.legal_name}}) {{company.website}}",
                List.of(
                    new ReservationItemResponse(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "Licença {{company.name}}",
                        1,
                        new BigDecimal("1200.00"))),
                List.of()));

    String pdfText = extractPdfText(pdfService.generateReservationPdf(reservationId).content());
    assertThat(pdfText)
        .contains("SOLVTECH")
        .contains("SOLVTECH SISTEMAS LTDA")
        .contains("CNPJ: 11.222.333/0001-81")
        .contains("financeiro@solvtech.com.br")
        .contains("Emitido por SOLVTECH (SOLVTECH SISTEMAS LTDA)")
        .contains("Licença SOLVTECH")
        .doesNotContain("{{")
        .doesNotContain("}}");
  }

  @Test
  void shouldRepeatCustomHeaderAndNumberPagesAcrossMultiPageReservationPdf() throws Exception {
    Company company = new Company();
    company.setId(companyId);
    company.setName("Empresa MultiPagina");
    company.setTaxIdentifier("45997418000153");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.empty());

    PdfDesignDocument header =
        new PdfDesignDocument(
            2, 523f, 60f, 28f, 36f, 28f, 36f, "#1E293B", 1f, null, 0f, "#6366F1", 2f, false, 4f,
            List.of(
                PdfCanvasElement.text(
                    "mh1", "Header", 12f, 16f, 490f, 26f, 1,
                    "HDR-MULTIPAGE {{company.name}}",
                    "HELVETICA", 12f, true, false, "LEFT", "MIDDLE", "#FFFFFF")));
    PdfDesignDocument footer =
        new PdfDesignDocument(
            2, 523f, 26f, 28f, 36f, 28f, 36f, "#FFFFFF", 1f, "#CBD5E1", 1f, null, 0f, false, 4f,
            List.of(
                PdfCanvasElement.text(
                    "mf1", "Footer", 12f, 5f, 490f, 16f, 1,
                    "Página {{page.number}} de {{page.total}}",
                    "HELVETICA", 8f, false, false, "RIGHT", "MIDDLE", "#475569")));

    PdfBrandingTheme theme = PdfBrandingTheme.resolve(null, null, null, null);
    theme.withPdfDesign(
        new CompanyPdfSettingsResponse(
            UUID.randomUUID(), companyId, "A4", "PORTRAIT", true, header, true, footer, true,
            Instant.now()),
        company);
    when(pdfBrandingService.resolveTheme(companyId)).thenReturn(theme);

    List<ReservationItemResponse> manyItems =
        java.util.stream.IntStream.rangeClosed(1, 40)
            .mapToObj(
                i ->
                    new ReservationItemResponse(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "Produto de Exemplo #" + i,
                        1,
                        new BigDecimal("100.00")))
            .toList();

    UUID reservationId = UUID.randomUUID();
    when(reservationService.getReservation(reservationId))
        .thenReturn(
            buildReservation(
                reservationId, 99, "Cliente Multi", null,
                new BigDecimal("4000.00"), BigDecimal.ZERO, new BigDecimal("4000.00"),
                BigDecimal.ZERO, 0, ReservationStatus.CONFIRMED, ReservationFinancialStatus.UNPAID,
                null, null, manyItems, List.of()));

    byte[] pdf = pdfService.generateReservationPdf(reservationId).content();
    try (PdfReader reader = new PdfReader(pdf)) {
      int total = reader.getNumberOfPages();
      assertThat(total).isGreaterThanOrEqualTo(2);
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      for (int p = 1; p <= total; p++) {
        String pageText = extractor.getTextFromPage(p).replace('\u00a0', ' ').replaceAll(" +", " ");
        assertThat(pageText).contains("HDR-MULTIPAGE Empresa MultiPagina");
        assertThat(pageText).contains("Página " + p + " de " + total);
      }
    }
  }

  @Test
  void shouldHandleMissingOptionalCustomerDetailsGracefully() throws Exception {
    Company company = new Company();
    company.setId(companyId);
    company.setName("Aviario Simples");
    company.setTaxIdentifier("45997418000153");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.empty());

    UUID reservationId = UUID.randomUUID();
    when(reservationService.getReservation(reservationId))
        .thenReturn(
            buildReservation(
                reservationId, null, "Cliente Sem Opcionais", null,
                new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("1000.00"),
                BigDecimal.ZERO, 0, ReservationStatus.PENDING, ReservationFinancialStatus.UNPAID,
                null, null,
                List.of(
                    new ReservationItemResponse(
                        UUID.randomUUID(), UUID.randomUUID(), "Calopsita Mansa", 2,
                        new BigDecimal("500.00"))),
                List.of()));

    GeneratedPdf generated = pdfService.generateReservationPdf(reservationId);
    String normalizedText = extractPdfText(generated.content()).replace('\u00a0', ' ');

    assertThat(normalizedText).contains("Aviario Simples");
    assertThat(normalizedText).contains("Cliente Sem Opcionais");
    assertThat(normalizedText).contains("Calopsita Mansa");
    assertThat(normalizedText).contains("R$ 1.000,00");
    assertThat(normalizedText).contains("Pendente");
    assertThat(hasEmbeddedImage(generated.content())).isFalse();
  }

  @Test
  void shouldEmbedTransparentPngLogoAndBrandColorsInReservationPdf() throws Exception {
    Company company = new Company();
    company.setId(companyId);
    company.setName("Criadouro Identidade Visual");
    company.setTaxIdentifier("45997418000153");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.empty());

    UUID reservationId = UUID.randomUUID();
    when(reservationService.getReservation(reservationId))
        .thenReturn(
            buildReservation(
                reservationId, 1, "Helena Prado", null,
                new BigDecimal("1500.00"), BigDecimal.ZERO, new BigDecimal("1500.00"),
                BigDecimal.ZERO, 0, ReservationStatus.PENDING, ReservationFinancialStatus.UNPAID,
                null, null,
                List.of(
                    new ReservationItemResponse(
                        UUID.randomUUID(), UUID.randomUUID(), "Cacatua Alba", 1,
                        new BigDecimal("1500.00"))),
                List.of()));

    byte[] transparentLogo = TestFileFixtures.transparentPngBytes(120, 80);
    when(pdfBrandingService.resolveTheme(companyId))
        .thenReturn(PdfBrandingTheme.resolve("#7F1D1D", "#991B1B", "#D97706", transparentLogo));

    GeneratedPdf generated = pdfService.generateReservationPdf(reservationId);
    String text = extractPdfText(generated.content());
    assertThat(text).contains("Criadouro Identidade Visual").contains("Reserva #001");
    assertThat(hasEmbeddedImage(generated.content())).isTrue();
  }

  @Test
  void shouldRenderCompanyCnpjPriorityWithOptionalCtfOrCpfFallbackOrOmissionInReservationPdf()
      throws Exception {
    UUID reservationId = UUID.randomUUID();
    when(reservationService.getReservation(reservationId))
        .thenReturn(
            buildReservation(
                reservationId, 2, "Helena Prado", null,
                new BigDecimal("1500.00"), BigDecimal.ZERO, new BigDecimal("1500.00"),
                BigDecimal.ZERO, 0, ReservationStatus.PENDING, ReservationFinancialStatus.UNPAID,
                null, null, List.of(), List.of()));
    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.empty());

    Company cnpjAndCtfCompany = new Company();
    cnpjAndCtfCompany.setId(companyId);
    cnpjAndCtfCompany.setName("Criadouro Completo");
    cnpjAndCtfCompany.setCnpj("45997418000153");
    cnpjAndCtfCompany.setCpf("52998224725");
    cnpjAndCtfCompany.setTaxIdentifier("45997418000153");
    cnpjAndCtfCompany.setCtfNumber("987654-3");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(cnpjAndCtfCompany));

    String fullText = extractPdfText(pdfService.generateReservationPdf(reservationId).content());
    assertThat(fullText)
        .contains("CNPJ: 45.997.418/0001-53")
        .contains("CTF: 987654-3")
        .doesNotContain("CPF:");

    Company cpfOnlyCompany = new Company();
    cpfOnlyCompany.setId(companyId);
    cpfOnlyCompany.setName("Criadouro Individual");
    cpfOnlyCompany.setCpf("52998224725");
    cpfOnlyCompany.setTaxIdentifier("52998224725");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(cpfOnlyCompany));

    String cpfText = extractPdfText(pdfService.generateReservationPdf(reservationId).content());
    assertThat(cpfText)
        .contains("CPF: 529.982.247-25")
        .doesNotContain("CNPJ:")
        .doesNotContain("CTF:");

    Company noDocsCompany = new Company();
    noDocsCompany.setId(companyId);
    noDocsCompany.setName("Criadouro Minimal");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(noDocsCompany));

    String noDocsText = extractPdfText(pdfService.generateReservationPdf(reservationId).content());
    assertThat(noDocsText)
        .contains("Criadouro Minimal")
        .doesNotContain("CNPJ:")
        .doesNotContain("CPF:")
        .doesNotContain("CTF:");
  }

  @Test
  void shouldRenderReservationBeforeConversionSalleAfterConversionAndDirectSalleWithoutReservation()
      throws Exception {
    Company company = new Company();
    company.setId(companyId);
    company.setName("Aviário Horizonte");
    company.setTaxIdentifier("11222333000181");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));

    Customer customer = new Customer();
    customer.setId(customerId);
    customer.setCompanyId(companyId);
    customer.setName("Lucas Andrade");
    customer.setCpf("52998224725");
    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.of(customer));

    UUID recordId = UUID.randomUUID();
    UUID installmentId = UUID.randomUUID();
    List<ReservationItemResponse> items =
        List.of(
            new ReservationItemResponse(
                UUID.randomUUID(), UUID.randomUUID(), "Calopsita Lutino", 2, new BigDecimal("500.00")));
    List<ReservationInstallmentResponse> installments =
        List.of(
            new ReservationInstallmentResponse(
                installmentId,
                recordId,
                7,
                1,
                2,
                new BigDecimal("500.00"),
                new BigDecimal("500.00"),
                BigDecimal.ZERO,
                br.com.financial.installment.entity.InstallmentStatus.PAID,
                LocalDate.of(2026, 7, 15),
                Instant.parse("2026-07-01T14:00:00Z"),
                Instant.parse("2026-07-05T14:00:00Z")),
            new ReservationInstallmentResponse(
                UUID.randomUUID(),
                recordId,
                7,
                2,
                2,
                new BigDecimal("500.00"),
                BigDecimal.ZERO,
                new BigDecimal("500.00"),
                br.com.financial.installment.entity.InstallmentStatus.PENDING,
                LocalDate.of(2026, 8, 15),
                Instant.parse("2026-07-01T14:00:00Z"),
                Instant.parse("2026-07-01T14:00:00Z")));
    List<ReservationPaymentResponse> payments =
        List.of(
            new ReservationPaymentResponse(
                UUID.randomUUID(),
                recordId,
                7,
                installmentId,
                1,
                2,
                1,
                2,
                new BigDecimal("500.00"),
                PaymentMethod.PIX,
                Instant.parse("2026-07-05T15:00:00Z"),
                PaymentStatus.CONFIRMED,
                "PIX-77",
                "Primeira parcela",
                Instant.parse("2026-07-05T15:00:00Z"),
                ReservationStatus.PENDING,
                ReservationOrigin.RESERVATION));

    // 1. Before conversion: PENDING Reservation
    ReservationResponse pending =
        new ReservationResponse(
            recordId, 7, null, customerId, "Lucas Andrade", "52998224725", null,
            Instant.parse("2026-07-01T14:00:00Z"), LocalDate.of(2026, 8, 20),
            new BigDecimal("1000.00"), BigDecimal.ZERO, 15,
            new BigDecimal("500.00"), new BigDecimal("500.00"), new BigDecimal("50.00"), 1,
            ReservationStatus.PENDING, ReservationOrigin.RESERVATION,
            ReservationFinancialStatus.PARTIALLY_PAID, ReservationStatus.PENDING.allowedTransitions(),
            true, "Nota", null, null, null,
            Instant.parse("2026-07-01T14:00:00Z"), Instant.parse("2026-07-05T14:00:00Z"),
            items, installments, payments, List.of());
    when(reservationService.getReservation(recordId)).thenReturn(pending);

    GeneratedPdf beforePdf = pdfService.generateReservationPdf(recordId);
    assertThat(beforePdf.fileName()).isEqualTo("Lucas Andrade - Calopsita Lutino - 20-07-2026-12-00-00.pdf");
    String beforeText = extractPdfText(beforePdf.content());
    assertThat(beforeText)
        .contains("Comprovante de Reserva")
        .contains("Reserva #007")
        .contains("Informações da Reserva")
        .containsIgnoringCase("Data da Reserva")
        .contains("Parcelas da Reserva (2)")
        .contains("Reserva #007 — Parcela 1/2")
        .contains("Reserva #007 — Pagamento 1/2");

    // 2. After conversion: SALLE (origin = RESERVATION, salleAt != null)
    ReservationResponse convertedSalle =
        new ReservationResponse(
            recordId, 7, null, customerId, "Lucas Andrade", "52998224725", null,
            Instant.parse("2026-07-01T14:00:00Z"), LocalDate.of(2026, 8, 20),
            new BigDecimal("1000.00"), BigDecimal.ZERO, 15,
            new BigDecimal("500.00"), new BigDecimal("500.00"), new BigDecimal("50.00"), 1,
            ReservationStatus.SALLE, ReservationOrigin.RESERVATION,
            ReservationFinancialStatus.PARTIALLY_PAID, ReservationStatus.SALLE.allowedTransitions(),
            true, "Nota", Instant.parse("2026-07-02T14:00:00Z"),
            Instant.parse("2026-07-12T16:30:00Z"), null,
            Instant.parse("2026-07-01T14:00:00Z"), Instant.parse("2026-07-12T16:30:00Z"),
            items, installments, payments, List.of());
    when(reservationService.getReservation(recordId)).thenReturn(convertedSalle);

    GeneratedPdf afterPdf = pdfService.generateReservationPdf(recordId);
    assertThat(afterPdf.fileName()).isEqualTo("Lucas Andrade - Calopsita Lutino - 20-07-2026-12-00-00.pdf");
    String afterText = extractPdfText(afterPdf.content());
    assertThat(afterText)
        .contains("Comprovante de Venda")
        .contains("Venda #007")
        .contains("Informações da Venda")
        .containsIgnoringCase("Data da Venda")
        .containsIgnoringCase("Convertida em Venda Em")
        .contains("Resumo Financeiro da Venda")
        .contains("Parcelas da Venda (2)")
        .contains("Venda #007 — Parcela 1/2")
        .contains("Venda #007 — Pagamento 1/2")
        .doesNotContain("Comprovante de Reserva")
        .doesNotContain("Informações da Reserva");

    // 3. Direct Salle: origin = SALLE, status = SALLE, NO reference to previous reservation
    UUID directId = UUID.randomUUID();
    ReservationResponse directSalle =
        new ReservationResponse(
            directId, 8, null, customerId, "Lucas Andrade", "52998224725", null,
            Instant.parse("2026-07-18T14:00:00Z"), null,
            new BigDecimal("1000.00"), BigDecimal.ZERO, 15,
            new BigDecimal("500.00"), new BigDecimal("500.00"), new BigDecimal("50.00"), 1,
            ReservationStatus.SALLE, ReservationOrigin.SALLE,
            ReservationFinancialStatus.PARTIALLY_PAID, ReservationStatus.SALLE.allowedTransitions(),
            true, "Venda direta", null,
            Instant.parse("2026-07-18T14:00:00Z"), null,
            Instant.parse("2026-07-18T14:00:00Z"), Instant.parse("2026-07-18T14:00:00Z"),
            items, installments, payments, List.of());
    when(reservationService.getReservation(directId)).thenReturn(directSalle);

    GeneratedPdf directPdf = pdfService.generateReservationPdf(directId);
    assertThat(directPdf.fileName()).isEqualTo("Lucas Andrade - Calopsita Lutino - 20-07-2026-12-00-00.pdf");
    String directText = extractPdfText(directPdf.content());
    assertThat(directText)
        .contains("Comprovante de Venda")
        .contains("Venda #008")
        .contains("Informações da Venda")
        .containsIgnoringCase("Data da Venda")
        .contains("Resumo Financeiro da Venda")
        .contains("Lucas Andrade")
        .contains("R$ 1.000,00")
        .contains("R$ 500,00")
        .doesNotContain("Comprovante de Reserva")
        .doesNotContainIgnoringCase("Convertida em Venda")
        .doesNotContain("Reserva");
  }

  private static boolean hasEmbeddedImage(byte[] pdfBytes) throws Exception {
    try (PdfReader reader = new PdfReader(pdfBytes)) {
      PdfDictionary resources = reader.getPageN(1).getAsDict(PdfName.RESOURCES);
      PdfDictionary xObjects = resources != null ? resources.getAsDict(PdfName.XOBJECT) : null;
      if (xObjects == null) {
        return false;
      }
      for (PdfName key : xObjects.getKeys()) {
        PdfObject obj = PdfReader.getPdfObject(xObjects.get(key));
        if (obj instanceof PRStream stream
            && PdfName.IMAGE.equals(stream.getAsName(PdfName.SUBTYPE))) {
          return true;
        }
      }
      return false;
    }
  }

  private static String extractPdfText(byte[] bytes) throws Exception {
    try (PdfReader reader = new PdfReader(bytes)) {
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      StringBuilder sb = new StringBuilder();
      for (int i = 1; i <= reader.getNumberOfPages(); i++) {
        sb.append(extractor.getTextFromPage(i)).append('\n');
      }
      return sb.toString().replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
    }
  }
}
