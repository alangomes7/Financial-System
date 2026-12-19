package br.com.financial.sale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.financial.company.entity.Company;
import br.com.financial.company.entity.CompanyAddress;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.entity.CustomerAddress;
import br.com.financial.customer.repository.CustomerRepository;
import br.com.financial.installment.dto.InstallmentResponse;
import br.com.financial.installment.entity.InstallmentStatus;
import br.com.financial.payment.entity.Payment;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.payment.entity.PaymentStatus;
import br.com.financial.payment.repository.PaymentRepository;
import br.com.financial.pdf.PdfBrandingService;
import br.com.financial.pdf.PdfBrandingTheme;
import br.com.financial.sale.dto.SaleItemResponse;
import br.com.financial.sale.dto.SaleResponse;
import br.com.financial.sale.entity.SaleFinancialStatus;
import br.com.financial.sale.entity.SaleStatus;
import br.com.financial.sale.service.SaleService;
import br.com.financial.sale.service.SaleSummaryPdfService;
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

class SaleSummaryPdfServiceTest {

  private SaleService saleService;
  private CompanyRepository companyRepository;
  private CustomerRepository customerRepository;
  private PaymentRepository paymentRepository;
  private CompanySettingsService companySettingsService;
  private PdfBrandingService pdfBrandingService;
  private TenantAccessGuard tenantAccessGuard;
  private SaleSummaryPdfService pdfService;

  private UUID companyId;
  private UUID customerId;

  @BeforeEach
  void setUp() {
    saleService = mock(SaleService.class);
    companyRepository = mock(CompanyRepository.class);
    customerRepository = mock(CustomerRepository.class);
    paymentRepository = mock(PaymentRepository.class);
    companySettingsService = mock(CompanySettingsService.class);
    pdfBrandingService = mock(PdfBrandingService.class);
    tenantAccessGuard = mock(TenantAccessGuard.class);

    Clock fixedClock = Clock.fixed(Instant.parse("2026-06-15T15:30:00Z"), ZoneOffset.UTC);
    pdfService =
        new SaleSummaryPdfService(
            saleService,
            companyRepository,
            customerRepository,
            paymentRepository,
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
  void shouldGenerateComprehensiveSingleSaleAndSummaryPdfsWithBrazilianFormatting()
      throws Exception {
    Company company = new Company();
    company.setId(companyId);
    company.setName("Loja Modelo Brasil Ltda");
    company.setTaxIdentifier("11222333000181");
    company.setEmail("contato@lojamodelo.com.br");
    company.setPhone("5511999998888");
    company.setAddress(
        new CompanyAddress(
            "01310100", "Av. Paulista", "1000", "Sala 12", "Bela Vista", "Sao Paulo", "SP"));
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));

    Customer customer = new Customer();
    customer.setId(customerId);
    customer.setCompanyId(companyId);
    customer.setName("Maria Aparecida Silva");
    customer.setCpf("52998224725");
    customer.setWhatsapp("5511988887777");
    customer.setAddress(
        new CustomerAddress(
            "04538132", "Rua Funchal", "200", null, "Vila Olimpia", "Sao Paulo", "SP"));
    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.of(customer));
    when(customerRepository.findAllByIdInAndCompanyId(any(), eq(companyId)))
        .thenReturn(List.of(customer));

    UUID saleId = UUID.fromString("aaaaaaaa-1111-2222-3333-444444444444");
    UUID inst1Id = UUID.randomUUID();
    UUID inst2Id = UUID.randomUUID();
    Instant saleInstant = Instant.parse("2026-06-10T14:00:00Z");

    SaleResponse partialSale =
        new SaleResponse(
            saleId,
            customerId,
            saleInstant,
            new BigDecimal("1250.00"),
            new BigDecimal("50.00"),
            new BigDecimal("625.00"),
            new BigDecimal("625.00"),
            SaleFinancialStatus.PARTIALLY_PAID,
            "Entrega agendada",
            SaleStatus.CONFIRMED,
            null,
            saleInstant,
            saleInstant,
            List.of(
                new SaleItemResponse(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    "Notebook Pro 15",
                    2,
                    new BigDecimal("650.00"),
                    new BigDecimal("1300.00"))),
            List.of(
                new InstallmentResponse(
                    inst1Id,
                    saleId,
                    1,
                    new BigDecimal("625.00"),
                    new BigDecimal("625.00"),
                    BigDecimal.ZERO.setScale(2),
                    InstallmentStatus.PAID,
                    false,
                    LocalDate.of(2026, 6, 12),
                    saleInstant,
                    saleInstant),
                new InstallmentResponse(
                    inst2Id,
                    saleId,
                    2,
                    new BigDecimal("625.00"),
                    BigDecimal.ZERO.setScale(2),
                    new BigDecimal("625.00"),
                    InstallmentStatus.PENDING,
                    false,
                    LocalDate.of(2026, 7, 12),
                    saleInstant,
                    saleInstant)));

    Payment payment = new Payment();
    payment.setId(UUID.randomUUID());
    payment.setCompanyId(companyId);
    payment.setInstallmentId(inst1Id);
    payment.setAmount(new BigDecimal("625.00"));
    payment.setPaymentMethod(PaymentMethod.PIX);
    payment.setPaymentDate(Instant.parse("2026-06-11T16:00:00Z"));
    payment.setStatus(PaymentStatus.CONFIRMED);
    payment.setTransactionReference("PIX-9988");

    when(saleService.getSale(saleId)).thenReturn(partialSale);
    when(saleService.listSales(customerId, null)).thenReturn(List.of(partialSale));
    when(paymentRepository.findAllByCompanyIdAndInstallmentIdInOrderByPaymentDateDescCreatedAtDesc(
            eq(companyId), any()))
        .thenReturn(List.of(payment));

    // Single sale PDF
    GeneratedPdf singlePdf = pdfService.generateSingleSalePdf(saleId);
    assertThat(singlePdf.fileName()).startsWith("resumo-venda-aaaaaaaa-");
    String singleText = extractPdfText(singlePdf.content());
    assertThat(singleText)
        .contains("Loja Modelo Brasil Ltda")
        .contains("11.222.333/0001-81")
        .contains("Maria Aparecida Silva")
        .contains("529.982.247-25")
        .contains("Notebook Pro 15")
        .contains("1.250,00")
        .contains("625,00")
        .contains("10/06/2026")
        .contains("15/06/2026")
        .contains("Parcialmente Pago")
        .contains("PIX");

    // Multi-sale summary PDF
    GeneratedPdf summaryPdf = pdfService.generateSalesSummaryPdf(customerId, null);
    assertThat(summaryPdf.fileName()).startsWith("resumo-vendas-cliente-");
    String summaryText = extractPdfText(summaryPdf.content());
    assertThat(summaryText)
        .contains("Loja Modelo Brasil Ltda")
        .contains("Maria Aparecida Silva")
        .contains("Vendas por Status")
        .contains("Parcialmente Pago")
        .contains("1.250,00")
        .contains("625,00");
  }

  @Test
  void shouldHandleMissingOptionalCompanyAndCustomerFieldsGracefully() throws Exception {
    Company minimalCompany = new Company();
    minimalCompany.setId(companyId);
    minimalCompany.setName("Empresa Simples");
    minimalCompany.setTaxIdentifier("11222333000181");
    minimalCompany.setEmail("a@b.com");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(minimalCompany));

    Customer minimalCustomer = new Customer();
    minimalCustomer.setId(customerId);
    minimalCustomer.setCompanyId(companyId);
    minimalCustomer.setName("Joao Sem Endereco");
    minimalCustomer.setCpf("52998224725");
    when(customerRepository.findByIdAndCompanyId(customerId, companyId))
        .thenReturn(Optional.of(minimalCustomer));
    when(saleService.listSales(null, null)).thenReturn(List.of());

    GeneratedPdf pdf = pdfService.generateSalesSummaryPdf(null, null);
    String text = extractPdfText(pdf.content());
    assertThat(text)
        .contains("Empresa Simples")
        .contains("Nenhuma venda encontrada")
        .doesNotContain("null");
    assertThat(hasEmbeddedImage(pdf.content())).isFalse();
  }

  @Test
  void shouldEmbedTransparentPngLogoAndBrandColorsInSalesSummaryPdf() throws Exception {
    Company company = new Company();
    company.setId(companyId);
    company.setName("Aviario Custom Marca");
    company.setTaxIdentifier("11222333000181");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));
    when(saleService.listSales(null, null)).thenReturn(List.of());

    byte[] transparentLogo = TestFileFixtures.transparentPngBytes(180, 60);
    when(pdfBrandingService.resolveTheme(companyId))
        .thenReturn(PdfBrandingTheme.resolve("#065F46", "#047857", "#10B981", transparentLogo));

    GeneratedPdf pdf = pdfService.generateSalesSummaryPdf(null, null);
    assertThat(extractPdfText(pdf.content())).contains("Aviario Custom Marca");
    assertThat(hasEmbeddedImage(pdf.content())).isTrue();
  }

  @Test
  void shouldRenderCompanyCnpjPriorityWithOptionalCtfOrCpfFallbackOrOmissionInSalesPdf()
      throws Exception {
    when(saleService.listSales(null, null)).thenReturn(List.of());

    // 1. Both CNPJ and CPF + CTF -> CNPJ + CTF displayed, CPF never shown
    Company cnpjAndCtfCompany = new Company();
    cnpjAndCtfCompany.setId(companyId);
    cnpjAndCtfCompany.setName("Aviario Completo");
    cnpjAndCtfCompany.setCnpj("11222333000181");
    cnpjAndCtfCompany.setCpf("52998224725");
    cnpjAndCtfCompany.setTaxIdentifier("11222333000181");
    cnpjAndCtfCompany.setCtfNumber("1234567-8");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(cnpjAndCtfCompany));

    String fullText = extractPdfText(pdfService.generateSalesSummaryPdf(null, null).content());
    assertThat(fullText)
        .contains("CNPJ: 11.222.333/0001-81")
        .contains("CTF: 1234567-8")
        .doesNotContain("CPF:");

    // 2. CPF only without CTF -> CPF displayed cleanly, no CNPJ or CTF
    Company cpfOnlyCompany = new Company();
    cpfOnlyCompany.setId(companyId);
    cpfOnlyCompany.setName("Criador Pessoa Fisica");
    cpfOnlyCompany.setCpf("52998224725");
    cpfOnlyCompany.setTaxIdentifier("52998224725");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(cpfOnlyCompany));

    String cpfText = extractPdfText(pdfService.generateSalesSummaryPdf(null, null).content());
    assertThat(cpfText)
        .contains("CPF: 529.982.247-25")
        .doesNotContain("CNPJ:")
        .doesNotContain("CTF:");

    // 3. Neither CNPJ nor CPF nor CTF -> omit cleanly without placeholder dashes
    Company noDocsCompany = new Company();
    noDocsCompany.setId(companyId);
    noDocsCompany.setName("Aviario Sem Docs");
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(noDocsCompany));

    String noDocsText = extractPdfText(pdfService.generateSalesSummaryPdf(null, null).content());
    assertThat(noDocsText)
        .contains("Aviario Sem Docs")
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

  private static String extractPdfText(byte[] pdfBytes) throws Exception {
    try (PdfReader reader = new PdfReader(pdfBytes)) {
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      StringBuilder sb = new StringBuilder();
      for (int page = 1; page <= reader.getNumberOfPages(); page++) {
        sb.append(extractor.getTextFromPage(page)).append('\n');
      }
      return sb.toString();
    }
  }
}
