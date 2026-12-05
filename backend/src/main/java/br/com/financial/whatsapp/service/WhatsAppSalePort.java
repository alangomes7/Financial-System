package br.com.financial.whatsapp.service;

import java.util.Optional;
import java.util.UUID;

public interface WhatsAppSalePort {

  boolean existsSaleOwnedByCompanyAndCustomer(UUID companyId, UUID saleId, UUID customerId);

  Optional<GeneratedSaleDocument> generateLatestSalePdf(
      UUID companyId, UUID saleId, UUID customerId);

  record GeneratedSaleDocument(String filename, byte[] content) {}
}
