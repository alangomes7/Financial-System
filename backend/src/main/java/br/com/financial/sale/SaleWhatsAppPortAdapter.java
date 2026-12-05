package br.com.financial.sale;

import br.com.financial.sale.SaleDocumentPdfService.SalePdfDocument;
import br.com.financial.whatsapp.service.WhatsAppSalePort;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class SaleWhatsAppPortAdapter implements WhatsAppSalePort {

  private final SaleRepository saleRepository;
  private final SaleDocumentPdfService saleDocumentPdfService;

  public SaleWhatsAppPortAdapter(
      SaleRepository saleRepository, SaleDocumentPdfService saleDocumentPdfService) {
    this.saleRepository = saleRepository;
    this.saleDocumentPdfService = saleDocumentPdfService;
  }

  @Override
  public boolean existsSaleOwnedByCompanyAndCustomer(UUID companyId, UUID saleId, UUID customerId) {
    if (companyId == null || saleId == null || customerId == null) {
      return false;
    }
    return saleRepository
        .findWithCustomerByIdAndCompanyId(saleId, companyId)
        .map(sale -> sale.getCustomer().getId().equals(customerId))
        .orElse(false);
  }

  @Override
  public Optional<GeneratedSaleDocument> generateLatestSalePdf(
      UUID companyId, UUID saleId, UUID customerId) {
    if (!existsSaleOwnedByCompanyAndCustomer(companyId, saleId, customerId)) {
      return Optional.empty();
    }
    SalePdfDocument pdf = saleDocumentPdfService.generateSalePdf(companyId, saleId);
    return Optional.of(new GeneratedSaleDocument(pdf.filename(), pdf.content()));
  }
}
