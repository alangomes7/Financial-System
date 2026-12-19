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
import br.com.financial.pdf.PdfBrandingService;
import br.com.financial.pdf.PdfBrandingTheme;
import br.com.financial.reservation.dto.ReservationItemResponse;
import br.com.financial.reservation.dto.ReservationPaymentResponse;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.reservation.service.ReservationPdfService;
import br.com.financial.reservation.service.ReservationService;
import br.com.financial.sale.service.SaleSummaryPdfService.GeneratedPdf;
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
        new ReservationResponse(
            reservationId,
            customerId,
            "Mariana Costa",
            "52998224725",
            null,
            Instant.parse("2026-07-01T14:00:00Z"),
            LocalDate.of(2026, 8, 15),
            new BigDecimal("5000.00"),
            new BigDecimal("1700.00"),
            new BigDecimal("3300.00"),
            new BigDecimal("34.00"),
            2,
            ReservationStatus.PARTIALLY_PAID,
            "Entrega combinada apos desmame",
            null,
            null,
            Instant.parse("2026-07-01T14:00:00Z"),
            Instant.parse("2026-07-10T14:00:00Z"),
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
    assertThat(generated.fileName()).startsWith("reserva-").endsWith("-20260720.pdf");
    assertThat(generated.content()).isNotEmpty();

    String normalizedText = extractPdfText(generated.content()).replace('\u00a0', ' ');
    assertThat(normalizedText).contains("Criadouro Real Aves Ltda");
    assertThat(normalizedText).contains("11.222.333/0001-81");
    assertThat(normalizedText).contains("Mariana Costa");
    assertThat(normalizedText).contains("529.982.247-25");
    assertThat(normalizedText).contains("Arara Caninde");
    assertThat(normalizedText).contains("01/07/2026");
    assertThat(normalizedText).contains("15/08/2026");
    assertThat(normalizedText).contains("R$ 5.000,00");
    assertThat(normalizedText).contains("R$ 1.700,00");
    assertThat(normalizedText).contains("R$ 3.300,00");
    assertThat(normalizedText).contains("Parcialmente Paga");
    assertThat(normalizedText).contains("PIX");
    assertThat(normalizedText).contains("R$ 500,00");
    assertThat(normalizedText).contains("R$ 1.200,00");
    assertThat(normalizedText).contains("34,00%");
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
    ReservationResponse reservation =
        new ReservationResponse(
            reservationId,
            customerId,
            "Cliente Sem Opcionais",
            null,
            null,
            Instant.parse("2026-07-05T14:00:00Z"),
            null,
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            new BigDecimal("1000.00"),
            BigDecimal.ZERO,
            0,
            ReservationStatus.PENDING,
            null,
            null,
            null,
            Instant.parse("2026-07-05T14:00:00Z"),
            Instant.parse("2026-07-05T14:00:00Z"),
            List.of(
                new ReservationItemResponse(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    "Calopsita Mansa",
                    2,
                    new BigDecimal("500.00"))),
            List.of());
    when(reservationService.getReservation(reservationId)).thenReturn(reservation);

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
    ReservationResponse reservation =
        new ReservationResponse(
            reservationId,
            1,
            customerId,
            "Helena Prado",
            null,
            null,
            Instant.parse("2026-07-05T14:00:00Z"),
            null,
            new BigDecimal("1500.00"),
            BigDecimal.ZERO,
            new BigDecimal("1500.00"),
            BigDecimal.ZERO,
            0,
            ReservationStatus.PENDING,
            null,
            null,
            null,
            Instant.parse("2026-07-05T14:00:00Z"),
            Instant.parse("2026-07-05T14:00:00Z"),
            List.of(
                new ReservationItemResponse(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    "Cacatua Alba",
                    1,
                    new BigDecimal("1500.00"))),
            List.of(),
            List.of());
    when(reservationService.getReservation(reservationId)).thenReturn(reservation);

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
    ReservationResponse reservation =
        new ReservationResponse(
            reservationId,
            2,
            customerId,
            "Helena Prado",
            null,
            null,
            Instant.parse("2026-07-05T14:00:00Z"),
            null,
            new BigDecimal("1500.00"),
            BigDecimal.ZERO,
            new BigDecimal("1500.00"),
            BigDecimal.ZERO,
            0,
            ReservationStatus.PENDING,
            null,
            null,
            null,
            Instant.parse("2026-07-05T14:00:00Z"),
            Instant.parse("2026-07-05T14:00:00Z"),
            List.of(),
            List.of(),
            List.of());
    when(reservationService.getReservation(reservationId)).thenReturn(reservation);
    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.empty());

    // 1. CNPJ + CPF + CTF -> CNPJ + CTF shown, CPF never shown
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

    // 2. CPF-only without CTF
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

    // 3. Neither CNPJ/CPF nor CTF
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
      return sb.toString().replace('\u00a0', ' ').replaceAll(" +", " ");
    }
  }
}
