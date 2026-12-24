package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.company.dto.UpdateCompanyRequest;
import br.com.financial.customer.dto.CreateCustomerRequest;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.pdf.design.PdfAssetResponse;
import br.com.financial.pdf.design.PdfCanvasElement;
import br.com.financial.pdf.design.PdfDesignDocument;
import br.com.financial.pdf.design.UpdateCompanyPdfSettingsRequest;
import br.com.financial.support.TestFileFixtures;
import br.com.financial.payment.entity.PaymentMethod;
import br.com.financial.product.dto.CreateProductRequest;
import br.com.financial.product.dto.ProductResponse;
import br.com.financial.reservation.dto.CreateReservationItemRequest;
import br.com.financial.reservation.dto.CreateReservationPaymentRequest;
import br.com.financial.reservation.dto.CreateReservationRequest;
import br.com.financial.reservation.dto.ReservationResponse;
import br.com.financial.reservation.dto.UpdateReservationStatusRequest;
import br.com.financial.reservation.entity.ReservationStatus;
import br.com.financial.support.AbstractSqliteIntegrationTest;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class SqliteUnifiedReservationAndPdfDesignIntegrationTest extends AbstractSqliteIntegrationTest {

    @Test
    void shouldSupportUnifiedLifecycleAndCustomPdfHeaderFooterEndToEnd() throws Exception {
        String token = initDesktopCompany("11222333000181", "Aviário Unificado", "uni@test.com");

        // 1. Update extended company profile fields
        mockMvc
                .perform(
                        put("/api/company/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new UpdateCompanyRequest(
                                                        "11222333000181",
                                                        "11222333000181",
                                                        null,
                                                        null,
                                                        "Aviário Unificado",
                                                        "Aviário Unificado Agro Ltda",
                                                        "uni@test.com",
                                                        "+5511999990000",
                                                        "+5511988887777",
                                                        "https://unificado.com.br",
                                                        "Registro IBAMA 12345",
                                                        null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.legalName").value("Aviário Unificado Agro Ltda"))
                .andExpect(jsonPath("$.whatsapp").value("+5511988887777"))
                .andExpect(jsonPath("$.website").value("https://unificado.com.br"))
                .andExpect(jsonPath("$.additionalInformation").value("Registro IBAMA 12345"));

        // 2. Create customer & product
        CustomerResponse customer = objectMapper.readValue(
                mockMvc
                        .perform(
                                post("/api/customers")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CreateCustomerRequest(
                                                                "52998224725", "Carlos Teste", null, "+5511977776666",
                                                                null))))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                CustomerResponse.class);

        ProductResponse product = objectMapper.readValue(
                mockMvc
                        .perform(
                                post("/api/products")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CreateProductRequest(
                                                                "Arara Azul", 5, new BigDecimal("2500.00")))))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                ProductResponse.class);

        // 3. Create reservation -> PENDING (stock deducted from 5 to 3)
        ReservationResponse created = objectMapper.readValue(
                mockMvc
                        .perform(
                                post("/api/reservations")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CreateReservationRequest(
                                                                customer.id(),
                                                                List.of(new CreateReservationItemRequest(product.id(),
                                                                        2)),
                                                                Instant.now(),
                                                                null,
                                                                new BigDecimal("5000.00"),
                                                                "Initial note"))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("PENDING"))
                        .andExpect(jsonPath("$.financialStatus").value("UNPAID"))
                        .andExpect(jsonPath("$.statusHistory.length()").value(1))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                ReservationResponse.class);

        mockMvc
                .perform(get("/api/products/{id}", product.id()).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.quantity").value(3));

        // Verify PDF while PENDING uses Reservation terminology and no-store cache
        // headers
        MvcResult pendingPdf = mockMvc
                .perform(
                        get("/api/reservations/{id}/pdf", created.id())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(pendingPdf.getResponse().getHeader(HttpHeaders.CACHE_CONTROL))
                .contains("no-store");
        assertThat(pendingPdf.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .contains("Carlos Teste - Arara Azul");
        assertThat(extractText(pendingPdf.getResponse().getContentAsByteArray()))
                .contains("Comprovante de Reserva")
                .contains("Informações da Reserva");

        // 4. Manual transition: PENDING -> CONFIRMED -> SALLE (same record
        // ID, no duplicates)
        mockMvc
                .perform(
                        patch("/api/reservations/{id}/status", created.id())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new UpdateReservationStatusRequest(
                                                        ReservationStatus.CONFIRMED, "Confirmed by phone", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(created.id().toString()))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.confirmedAt").isNotEmpty());

        mockMvc
                .perform(
                        patch("/api/reservations/{id}/status", created.id())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new UpdateReservationStatusRequest(
                                                        ReservationStatus.SALLE, "Converted manually", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(created.id().toString()))
                .andExpect(jsonPath("$.status").value("SALLE"))
                .andExpect(jsonPath("$.salleAt").isNotEmpty())
                .andExpect(jsonPath("$.statusHistory.length()").value(3));

        // View filter: reservations view empty, salles view has the same 1 record
        mockMvc
                .perform(
                        get("/api/reservations?view=reservations")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc
                .perform(
                        get("/api/reservations?view=salles")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(created.id().toString()));

        // Invalid reverse transition SALLE -> CONFIRMED rejected; financialStatus becomes PAID on full payment
        mockMvc
                .perform(
                        patch("/api/reservations/{id}/status", created.id())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new UpdateReservationStatusRequest(ReservationStatus.CONFIRMED, null,
                                                        null))))
                .andExpect(status().isConflict());

        mockMvc
                .perform(
                        post("/api/reservations/{id}/payments", created.id())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CreateReservationPaymentRequest(
                                                        new BigDecimal("5000.00"),
                                                        PaymentMethod.PIX,
                                                        Instant.now(),
                                                        "PIX-FULL-1",
                                                        "Full payment",
                                                        null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reservationStatus").value("SALLE"));

        mockMvc
                .perform(get("/api/reservations/{id}", created.id()).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SALLE"))
                .andExpect(jsonPath("$.financialStatus").value("PAID"));

        // Still only 1 total record in DB (never duplicated!)
        mockMvc
                .perform(get("/api/reservations").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Upload a PDF asset image for use in the custom WYSIWYG header
        MvcResult assetRes = mockMvc
                .perform(
                        multipart("/api/settings/pdf-design/assets")
                                .file(
                                        new org.springframework.mock.web.MockMultipartFile(
                                                "file",
                                                "seal.png",
                                                "image/png",
                                                TestFileFixtures.opaquePngBytes(60, 60)))
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn();
        PdfAssetResponse uploadedAsset = objectMapper.readValue(assetRes.getResponse().getContentAsString(),
                PdfAssetResponse.class);

        // 5. Save custom v2 WYSIWYG PDF Header & Footer design and verify it renders in
        // real reservation PDF
        PdfCanvasElement imgEl = new PdfCanvasElement(
                "img1", "IMAGE", "Seal", 450f, 10f, 48f, 48f, 0f, 1, 1f, false, true, null,
                null, null, null, null, null, null, null, null, null, null, null,
                null, null, 0f, "SOLID", 0f, 0f, 0f, 0f, 0f,
                false, null, 0f, 0f, 0f, 0f,
                null, null, null, null,
                uploadedAsset.id().toString(), true, "CONTAIN", 0f, 0f, 1f, 1f);
        PdfDesignDocument header = new PdfDesignDocument(
                2, 523f, 70f, 28f, 36f, 28f, 36f, "#1E293B", 1f, null, 0f, "#6366F1", 2f, false, 4f,
                List.of(
                        PdfCanvasElement.text(
                                "hdr1", "Header Text", 12f, 18f, 420f, 30f, 2,
                                "CUSTOM HEADER {{company.name}} | {{company.legal_name}}",
                                "HELVETICA", 11f, true, false, "LEFT", "MIDDLE", "#FFFFFF"),
                        imgEl));
        PdfDesignDocument footer = new PdfDesignDocument(
                2, 523f, 28f, 28f, 36f, 28f, 36f, "#FFFFFF", 1f, "#CBD5E1", 0.75f, null, 0f, false, 4f,
                List.of(
                        PdfCanvasElement.text(
                                "ftr1", "Footer Text", 12f, 6f, 490f, 16f, 1,
                                "FOOTER {{company.website}} | Página {{page.number}} de {{page.total}}",
                                "HELVETICA", 8f, false, false, "CENTER", "MIDDLE", "#475569")));
        UpdateCompanyPdfSettingsRequest pdfReq = new UpdateCompanyPdfSettingsRequest("A4", "PORTRAIT", true, header,
                true, footer);

        // Reject out-of-bounds element positioning
        PdfDesignDocument badHeader = new PdfDesignDocument(
                2, 523f, 70f, 28f, 36f, 28f, 36f, "#1E293B", 1f, null, 0f, null, 0f, false, 4f,
                List.of(
                        PdfCanvasElement.text(
                                "bad1", "Overflow", 500f, 10f, 100f, 20f, 1, "Too wide",
                                "HELVETICA", 10f, false, false, "LEFT", "TOP", "#FFFFFF")));
        mockMvc
                .perform(
                        put("/api/settings/pdf-design")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new UpdateCompanyPdfSettingsRequest(
                                                        "A4", "PORTRAIT", true, badHeader, true, footer))))
                .andExpect(status().isBadRequest());

        mockMvc
                .perform(
                        put("/api/settings/pdf-design")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(pdfReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customized").value(true));

        MvcResult previewRes = mockMvc
                .perform(
                        post("/api/settings/pdf-design/preview")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(pdfReq)))
                .andExpect(status().isOk())
                .andReturn();
        String previewText = extractText(previewRes.getResponse().getContentAsByteArray());
        assertThat(previewText)
                .contains("CUSTOM HEADER Aviário Unificado")
                .contains("Aviário Unificado Agro Ltda")
                .contains("FOOTER https://unificado.com.br")
                .contains("Página 1 de 2")
                .contains("Página 2 de 2");

        MvcResult resPdf = mockMvc
                .perform(
                        get("/api/reservations/{id}/pdf", created.id())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        String resPdfText = extractText(resPdf.getResponse().getContentAsByteArray());
        assertThat(resPdf.getResponse().getHeader(HttpHeaders.CACHE_CONTROL))
                .contains("no-store");
        assertThat(resPdf.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .contains("Carlos Teste - Arara Azul");
        assertThat(resPdfText)
                .contains("CUSTOM HEADER Aviário Unificado")
                .contains("FOOTER https://unificado.com.br")
                .contains("Página 1 de 1")
                .contains("Informações da Venda")
                .contains("Resumo Financeiro da Venda")
                .containsIgnoringCase("Convertida em Venda Em")
                .doesNotContain("Informações da Reserva")
                .doesNotContain("Comprovante de Reserva");

        // Reset restores default
        mockMvc
                .perform(
                        post("/api/settings/pdf-design/reset")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customized").value(false));
    }

    @Test
    void shouldSupportDirectSalleCreationFinancialOperationsAndAccuratePdfWithoutReservation()
            throws Exception {
        String token = initDesktopCompany("45997418000153", "Aviário Direto", "direto@test.com");

        CustomerResponse customer = objectMapper.readValue(
                mockMvc
                        .perform(
                                post("/api/customers")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CreateCustomerRequest(
                                                                "52998224725", "Fernanda Direta", null,
                                                                "+5511966665555", null))))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                CustomerResponse.class);

        ProductResponse product = objectMapper.readValue(
                mockMvc
                        .perform(
                                post("/api/products")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CreateProductRequest(
                                                                "Ring Neck Verde", 10, new BigDecimal("1200.00")))))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                ProductResponse.class);

        // Reject invalid initial statuses (only PENDING and SALLE are allowed)
        for (ReservationStatus invalid : List.of(ReservationStatus.CONFIRMED,
                ReservationStatus.CANCELLED)) {
            mockMvc
                    .perform(
                            post("/api/reservations")
                                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(
                                            objectMapper.writeValueAsString(
                                                    new CreateReservationRequest(
                                                            customer.id(),
                                                            List.of(new CreateReservationItemRequest(product.id(), 1)),
                                                            Instant.now(),
                                                            null,
                                                            new BigDecimal("1200.00"),
                                                            BigDecimal.ZERO,
                                                            null,
                                                            null,
                                                            null,
                                                            null,
                                                            null,
                                                            invalid))))
                    .andExpect(status().isBadRequest());
        }

        // Create direct Salle via POST /api/reservations with initialStatus = SALLE
        ReservationResponse directSalle = objectMapper.readValue(
                mockMvc
                        .perform(
                                post("/api/reservations")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CreateReservationRequest(
                                                                customer.id(),
                                                                List.of(new CreateReservationItemRequest(product.id(),
                                                                        2)),
                                                                Instant.now(),
                                                                null,
                                                                new BigDecimal("2400.00"),
                                                                BigDecimal.ZERO,
                                                                "Venda balcão",
                                                                2,
                                                                java.time.LocalDate.now().plusDays(30),
                                                                null,
                                                                10,
                                                                ReservationStatus.SALLE))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("SALLE"))
                        .andExpect(jsonPath("$.origin").value("SALLE"))
                        .andExpect(jsonPath("$.salleAt").isNotEmpty())
                        .andExpect(jsonPath("$.statusHistory.length()").value(1))
                        .andExpect(jsonPath("$.statusHistory[0].fromStatus").doesNotExist())
                        .andExpect(jsonPath("$.statusHistory[0].toStatus").value("SALLE"))
                        .andExpect(jsonPath("$.installments.length()").value(2))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                ReservationResponse.class);

        // Create another direct Salle via POST /api/reservations/salles convenience
        // endpoint
        ReservationResponse directSalleViaEndpoint = objectMapper.readValue(
                mockMvc
                        .perform(
                                post("/api/reservations/salles")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        new CreateReservationRequest(
                                                                customer.id(),
                                                                List.of(new CreateReservationItemRequest(product.id(),
                                                                        1)),
                                                                Instant.now(),
                                                                null,
                                                                new BigDecimal("1200.00"),
                                                                "Venda endpoint direto"))))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.status").value("SALLE"))
                        .andExpect(jsonPath("$.origin").value("SALLE"))
                        .andExpect(jsonPath("$.salleAt").isNotEmpty())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                ReservationResponse.class);

        // Stock deducted for both direct Salles (10 -> 7)
        mockMvc
                .perform(
                        get("/api/products/{id}", product.id())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(jsonPath("$.quantity").value(7));

        // Appears in view=salles and NOT in view=reservations
        mockMvc
                .perform(
                        get("/api/reservations?view=reservations")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc
                .perform(
                        get("/api/reservations?view=salles")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Financial operations on direct Salle: record partial payment on first
        // installment
        mockMvc
                .perform(
                        post("/api/reservations/{id}/payments", directSalle.id())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new CreateReservationPaymentRequest(
                                                        new BigDecimal("1000.00"),
                                                        PaymentMethod.PIX,
                                                        Instant.now(),
                                                        "PIX-DIR-1",
                                                        "Entrada direta",
                                                        directSalle.installments().getFirst().id()))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reservationStatus").value("SALLE"))
                .andExpect(jsonPath("$.reservationOrigin").value("SALLE"));

        // Payments list returns single record with live Salle state (no duplicates)
        mockMvc
                .perform(
                        get("/api/reservations/payments")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].reservationStatus").value("SALLE"))
                .andExpect(jsonPath("$[0].reservationOrigin").value("SALLE"));

        // Direct Salle PDF uses Salle terminology with NO reference to a previous
        // Reservation
        MvcResult directPdf = mockMvc
                .perform(
                        get("/api/reservations/{id}/pdf", directSalle.id())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(directPdf.getResponse().getHeader(HttpHeaders.CACHE_CONTROL))
                .contains("no-store");
        assertThat(directPdf.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .contains("Fernanda Direta - Ring Neck Verde");
        String directPdfText = extractText(directPdf.getResponse().getContentAsByteArray());
        assertThat(directPdfText)
                .contains("Comprovante de Venda")
                .contains("Fernanda Direta")
                .contains("Ring Neck Verde")
                .contains("R$ 2.400,00")
                .contains("R$ 1.000,00")
                .doesNotContain("Comprovante de Reserva")
                .doesNotContain("Convertida em Venda")
                .doesNotContain("Reserva");

        assertThat(directSalleViaEndpoint.id()).isNotEqualTo(directSalle.id());
    }

    private String initDesktopCompany(String taxId, String name, String email) throws Exception {
        MvcResult initResult = mockMvc
                .perform(
                        post("/api/desktop/setup/initialize")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new DesktopFirstRunSetupRequest(
                                                        taxId, name, email, "+5511999990000", null, email,
                                                        "StrongPass123!", "America/Sao_Paulo"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper
                .readValue(initResult.getResponse().getContentAsString(), AuthTokenResponse.class)
                .accessToken();
    }

    private static String extractText(byte[] bytes) throws Exception {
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
