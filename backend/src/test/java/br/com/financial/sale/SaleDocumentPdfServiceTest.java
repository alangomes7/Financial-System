package br.com.financial.sale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.financial.company.CompanyModel;
import br.com.financial.company.CompanyRepository;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SaleDocumentPdfServiceTest {

  @Test
  void generatesValidPdfStatementForOwnedSale() {
    UUID companyId = UUID.randomUUID();
    UUID saleId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();

    SaleService saleService = mock(SaleService.class);
    CompanyRepository companyRepository = mock(CompanyRepository.class);
    SaleDocumentPdfService pdfService = new SaleDocumentPdfService(saleService, companyRepository);

    CompanyModel company = new CompanyModel();
    company.setId(companyId);
    company.setLegalName("Empresa Teste Ltda");
    company.setDisplayName("Empresa Teste");
    company.setContactPhone("1133334444");
    company.setContactEmail("contato@empresa.com");

    SaleResponse sale =
        new SaleResponse(
            saleId,
            customerId,
            "Cliente Exemplo",
            "52998224725",
            "11999990000",
            LocalDate.of(2026, 12, 4),
            SaleStatus.PENDING,
            SaleStatus.PENDING,
            "100.00",
            "0.00",
            "0.00",
            "0.00",
            "100.00",
            "0.00",
            "100.00",
            "Entrega agendada",
            null,
            null,
            null,
            List.of(
                new SaleItemResponse(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    br.com.financial.product.ProductKind.PRODUCT,
                    "P01",
                    "Item Teste",
                    "UN",
                    "1.0000",
                    "100.00",
                    "100.00",
                    "0.00",
                    "100.00",
                    Instant.now())),
            List.of(
                new InstallmentScheduleResponse(
                    UUID.randomUUID(), 1, 1, LocalDate.of(2026, 12, 31), "100.00")),
            List.of(),
            Instant.now(),
            Instant.now());

    when(saleService.getSaleById(companyId, saleId)).thenReturn(sale);
    when(companyRepository.findById(companyId)).thenReturn(Optional.of(company));

    var doc = pdfService.generateSalePdf(companyId, saleId);

    assertThat(doc.filename()).startsWith("comprovante-venda-").endsWith(".pdf");
    assertThat(doc.content().length).isGreaterThan(100);
    assertThat(new String(doc.content(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
  }
}
