package br.com.financial.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.company.entity.Company;
import br.com.financial.company.entity.CompanyAddress;
import br.com.financial.pdf.design.DefaultPdfDesigns;
import br.com.financial.pdf.design.PdfCanvasElement;
import br.com.financial.pdf.design.PdfDesignDocument;
import br.com.financial.pdf.design.PdfDesignRenderer;
import br.com.financial.pdf.design.PdfDesignValidator;
import br.com.financial.pdf.design.PdfTokenResolver;
import br.com.financial.pdf.design.UpdateCompanyPdfSettingsRequest;
import br.com.financial.support.TestFileFixtures;
import com.lowagie.text.pdf.PRStream;
import com.lowagie.text.pdf.PdfDictionary;
import com.lowagie.text.pdf.PdfName;
import com.lowagie.text.pdf.PdfObject;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PdfDesignEngineTest {

  @Test
  void shouldValidateDefaultV2HeaderAndFooterDesigns() {
    PdfDesignValidator.validateDocument(DefaultPdfDesigns.defaultHeader(), "headerDesign");
    PdfDesignValidator.validateDocument(DefaultPdfDesigns.defaultFooter(), "footerDesign");
  }

  @Test
  void shouldRejectInvalidColorScriptOutOfBoundsAndBadCrop() {
    PdfCanvasElement badColor =
        PdfCanvasElement.text(
            "t1", "Text", 0f, 0f, 100f, 20f, 1, "Hello", "HELVETICA", 10f,
            false, false, "LEFT", "TOP", "not-a-color");
    PdfDesignDocument docBadColor =
        new PdfDesignDocument(
            2, 523f, 80f, 28f, 36f, 28f, 36f, "#FFFFFF", 1f, null, 0f, null, 0f, false, 4f,
            List.of(badColor));
    assertThatThrownBy(() -> PdfDesignValidator.validateDocument(docBadColor, "headerDesign"))
        .isInstanceOf(BadRequestException.class);

    PdfCanvasElement scriptEl =
        PdfCanvasElement.text(
            "t2", "Script", 0f, 0f, 100f, 20f, 1, "<script>alert(1)</script>", "HELVETICA", 10f,
            false, false, "LEFT", "TOP", "#000000");
    PdfDesignDocument docScript =
        new PdfDesignDocument(
            2, 523f, 80f, 28f, 36f, 28f, 36f, "#FFFFFF", 1f, null, 0f, null, 0f, false, 4f,
            List.of(scriptEl));
    assertThatThrownBy(() -> PdfDesignValidator.validateDocument(docScript, "headerDesign"))
        .isInstanceOf(BadRequestException.class);

    PdfCanvasElement overflowEl =
        PdfCanvasElement.text(
            "t3", "Overflow", 480f, 0f, 100f, 20f, 1, "Out of bounds", "HELVETICA", 10f,
            false, false, "LEFT", "TOP", "#000000");
    PdfDesignDocument docOverflow =
        new PdfDesignDocument(
            2, 523f, 80f, 28f, 36f, 28f, 36f, "#FFFFFF", 1f, null, 0f, null, 0f, false, 4f,
            List.of(overflowEl));
    assertThatThrownBy(() -> PdfDesignValidator.validateDocument(docOverflow, "headerDesign"))
        .isInstanceOf(BadRequestException.class);

    PdfCanvasElement badCrop =
        new PdfCanvasElement(
            "img1", "IMAGE", "Cropped", 10f, 10f, 50f, 50f, 0f, 1, 1f, false, true, null,
            null, null, null, null, null, null, null, null, null, null, null,
            null, null, 0f, "SOLID", 0f, 0f, 0f, 0f, 0f,
            false, "#000000", 0f, 0f, 0f, 0f,
            null, null, null, null,
            UUID.randomUUID().toString(), true, "CONTAIN", 0.7f, 0f, 0.5f, 1f);
    PdfDesignDocument docBadCrop =
        new PdfDesignDocument(
            2, 523f, 80f, 28f, 36f, 28f, 36f, "#FFFFFF", 1f, null, 0f, null, 0f, false, 4f,
            List.of(badCrop));
    assertThatThrownBy(() -> PdfDesignValidator.validateDocument(docBadCrop, "headerDesign"))
        .isInstanceOf(BadRequestException.class);
  }

  @Test
  void shouldResolveCompanyDocumentAndPageTokensAndPreserveMultiline() {
    Company company = new Company();
    company.setName("Aviário Aurora");
    company.setLegalName("Aurora Agro Ltda");
    company.setCnpj("11222333000181");
    company.setTaxIdentifier("11222333000181");
    company.setEmail("contato@aurora.com.br");
    company.setWebsite("https://aurora.com.br");
    CompanyAddress addr = new CompanyAddress();
    addr.setCity("Campinas");
    addr.setState("SP");
    company.setAddress(addr);

    Map<String, String> ctx =
        PdfTokenResolver.buildContext(
            company, "Comprovante", "#001", Instant.parse("2026-12-20T12:00:00Z"),
            ZoneId.of("America/Sao_Paulo"), 1, 3);

    assertThat(PdfTokenResolver.resolve("{{company.name}} · {{company.phone}}", ctx))
        .isEqualTo("Aviário Aurora");
    assertThat(PdfTokenResolver.resolve("{{company.legal_name}}\n{{company.website}}", ctx))
        .isEqualTo("Aurora Agro Ltda\nhttps://aurora.com.br");
    assertThat(PdfTokenResolver.resolve("Página {{page.number}} de {{page.total}}", ctx))
        .isEqualTo("Página 1 de 3");
    assertThat(PdfTokenResolver.resolve("{{company.cnpj}}", ctx))
        .isEqualTo("11.222.333/0001-81");
  }

  @Test
  void shouldRenderAllCanvasElementTypesAndMultiPagePreviewPdf() throws Exception {
    Company company = new Company();
    company.setName("Aviário Teste");
    company.setTaxIdentifier("11222333000181");
    company.setEmail("teste@aviario.com");
    company.setWebsite("https://aviarioteste.com");

    byte[] logoBytes = TestFileFixtures.transparentPngBytes(120, 60);
    String assetId = UUID.randomUUID().toString();
    byte[] assetBytes = TestFileFixtures.opaquePngBytes(80, 80);

    PdfCanvasElement bgRect =
        new PdfCanvasElement(
            "el-rect", "RECTANGLE", "Card", 4f, 4f, 515f, 84f, 0f, 0, 0.95f, false, true, null,
            null, null, null, null, null, null, null, null, null, null, null,
            "#1E293B", "#4F46E5", 1.5f, "SOLID", 6f, 0f, 0f, 0f, 0f,
            true, "#0F172A", 1f, 2f, 4f, 0.25f,
            null, null, null, null, null, null, null, null, null, null, null);
    PdfCanvasElement circle =
        new PdfCanvasElement(
            "el-circle", "CIRCLE", "Badge", 460f, 16f, 44f, 44f, 0f, 1, 0.4f, false, true, null,
            null, null, null, null, null, null, null, null, null, null, null,
            "#6366F1", "#FFFFFF", 1f, "SOLID", 0f, 0f, 0f, 0f, 0f,
            false, null, 0f, 0f, 0f, 0f,
            null, null, null, null, null, null, null, null, null, null, null);
    PdfCanvasElement line =
        new PdfCanvasElement(
            "el-line", "LINE", "Divider", 16f, 70f, 490f, 4f, 0f, 2, 1f, false, true, null,
            null, null, null, null, null, null, null, null, null, null, null,
            null, null, 0f, "SOLID", 0f, 0f, 0f, 0f, 0f,
            false, null, 0f, 0f, 0f, 0f,
            "HORIZONTAL", "#94A3B8", 1f, "DASHED",
            null, null, null, null, null, null, null);
    PdfCanvasElement logo = PdfCanvasElement.logo("el-logo", "Logo", 14f, 14f, 64f, 48f, 3);
    PdfCanvasElement image =
        new PdfCanvasElement(
            "el-img", "IMAGE", "Seal", 390f, 16f, 44f, 44f, 10f, 4, 0.9f, false, true, null,
            null, null, null, null, null, null, null, null, null, null, null,
            null, null, 0f, "SOLID", 0f, 0f, 0f, 0f, 0f,
            false, null, 0f, 0f, 0f, 0f,
            null, null, null, null,
            assetId, true, "CONTAIN", 0.1f, 0.1f, 0.8f, 0.8f);
    PdfCanvasElement title =
        PdfCanvasElement.text(
            "el-title", "Title", 90f, 18f, 290f, 24f, 5, "{{company.name}}", "HELVETICA", 14f,
            true, false, "LEFT", "MIDDLE", "#FFFFFF");

    PdfDesignDocument header =
        new PdfDesignDocument(
            2, 523f, 92f, 28f, 36f, 28f, 36f, "#FFFFFF", 1f, null, 0f, null, 0f, false, 4f,
            List.of(bgRect, circle, line, logo, image, title));
    PdfDesignDocument footer = DefaultPdfDesigns.defaultFooter();

    UpdateCompanyPdfSettingsRequest draft =
        new UpdateCompanyPdfSettingsRequest("A4", "PORTRAIT", true, header, true, footer);
    PdfDesignValidator.validateSettings(draft);

    byte[] pdf =
        PdfDesignRenderer.generatePreviewPdf(
            company, logoBytes, Map.of(assetId, assetBytes), draft, ZoneId.of("America/Sao_Paulo"));
    assertThat(pdf).isNotEmpty();
    assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

    try (PdfReader reader = new PdfReader(pdf)) {
      assertThat(reader.getNumberOfPages()).isEqualTo(2);
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      String p1 = extractor.getTextFromPage(1).replace('\u00a0', ' ').replaceAll(" +", " ");
      String p2 = extractor.getTextFromPage(2).replace('\u00a0', ' ').replaceAll(" +", " ");
      assertThat(p1).contains("Aviário Teste").contains("Página 1 de 2").doesNotContain("{{", "}}");
      assertThat(p2).contains("Aviário Teste").contains("Página 2 de 2").doesNotContain("{{", "}}");
      assertThat(hasEmbeddedImage(reader, 1)).isTrue();
    }
  }

  @Test
  void shouldResolveAllDynamicVariablesAcrossCompanyConfigurationsWithZeroUnresolvedPlaceholders()
      throws Exception {
    String allTokensBlock =
        String.join(
            " · ",
            "{{company.name}}",
            "{{company.legal_name}}",
            "{{company.legalName}}",
            "{{company.tax_identifier}}",
            "{{company.cnpj}}",
            "{{company.cpf}}",
            "{{company.ctf_number}}",
            "{{company.email}}",
            "{{company.phone}}",
            "{{company.whatsapp}}",
            "{{company.website}}",
            "{{company.address}}",
            "{{company.city}}",
            "{{company.state}}",
            "{{company.postal_code}}",
            "{{company.additional_information}}",
            "{{document.title}}",
            "{{document.subtitle}}",
            "{{document.date}}",
            "{{company.nonexistent_placeholder}}");

    PdfDesignDocument richHeader =
        new PdfDesignDocument(
            2,
            523f,
            92f,
            28f,
            36f,
            28f,
            36f,
            "#0F172A",
            1f,
            null,
            0f,
            "#4F46E5",
            2f,
            false,
            4f,
            List.of(
                PdfCanvasElement.text(
                    "hdr-all",
                    "All Tokens",
                    8f,
                    8f,
                    507f,
                    76f,
                    1,
                    allTokensBlock,
                    "HELVETICA",
                    7.5f,
                    false,
                    false,
                    "LEFT",
                    "TOP",
                    "#FFFFFF")));
    PdfDesignDocument richFooter =
        new PdfDesignDocument(
            2,
            523f,
            32f,
            28f,
            36f,
            28f,
            36f,
            "#FFFFFF",
            1f,
            "#CBD5E1",
            0.75f,
            null,
            0f,
            false,
            4f,
            List.of(
                PdfCanvasElement.text(
                    "ftr-all",
                    "Footer Tokens",
                    8f,
                    6f,
                    507f,
                    20f,
                    1,
                    "{{company.name}} · {{company.website}} · Página {{page.number}} de {{page.total}}",
                    "HELVETICA",
                    8f,
                    false,
                    false,
                    "LEFT",
                    "MIDDLE",
                    "#475569")));

    UpdateCompanyPdfSettingsRequest draft =
        new UpdateCompanyPdfSettingsRequest("A4", "PORTRAIT", true, richHeader, true, richFooter);

    // 1. Complete company configuration (SOLVTECH with CNPJ, CTF, contacts, address, extra info)
    Company fullCompany = new Company();
    fullCompany.setId(UUID.randomUUID());
    fullCompany.setName("SOLVTECH");
    fullCompany.setLegalName("SOLVTECH TECNOLOGIA LTDA");
    fullCompany.setCnpj("11222333000181");
    fullCompany.setTaxIdentifier("11222333000181");
    fullCompany.setCtfNumber("765432-1");
    fullCompany.setEmail("contato@solvtech.com.br");
    fullCompany.setPhone("1133334444");
    fullCompany.setWhatsapp("11988887777");
    fullCompany.setWebsite("https://solvtech.com.br");
    fullCompany.setAdditionalInformation("Suporte corporativo");
    CompanyAddress addr =
        new CompanyAddress(
            "01310100", "Av. Paulista", "1000", "Sala 12", "Bela Vista", "Sao Paulo", "SP");
    fullCompany.setAddress(addr);

    byte[] fullPdf =
        PdfDesignRenderer.generatePreviewPdf(
            fullCompany, null, Map.of(), draft, ZoneId.of("America/Sao_Paulo"));
    try (PdfReader reader = new PdfReader(fullPdf)) {
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      for (int p = 1; p <= reader.getNumberOfPages(); p++) {
        String text = extractor.getTextFromPage(p).replace('\u00a0', ' ').replaceAll("\\s+", " ");
        assertThat(text)
            .contains("SOLVTECH")
            .contains("SOLVTECH TECNOLOGIA LTDA")
            .contains("11.222.333/0001-81")
            .contains("765432-1")
            .contains("contato@solvtech.com.br")
            .contains("(11) 3333-4444")
            .contains("(11) 98888-7777")
            .contains("https://solvtech.com.br")
            .contains("Av. Paulista, 1000")
            .contains("Sao Paulo")
            .contains("01310-100")
            .contains("Suporte corporativo")
            .contains("Documento de Exemplo")
            .contains("Página " + p + " de " + reader.getNumberOfPages())
            .doesNotContain("{{")
            .doesNotContain("}}")
            .doesNotContain("company.name");
      }
    }

    // 2. Minimal company configuration (only name + CPF, all optional fields null)
    Company minimalCompany = new Company();
    minimalCompany.setId(UUID.randomUUID());
    minimalCompany.setName("SOLVTECH");
    minimalCompany.setCpf("52998224725");
    minimalCompany.setTaxIdentifier("52998224725");

    byte[] minimalPdf =
        PdfDesignRenderer.generatePreviewPdf(
            minimalCompany, null, Map.of(), draft, ZoneId.of("America/Sao_Paulo"));
    try (PdfReader reader = new PdfReader(minimalPdf)) {
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      for (int p = 1; p <= reader.getNumberOfPages(); p++) {
        String text = extractor.getTextFromPage(p).replace('\u00a0', ' ').replaceAll("\\s+", " ");
        assertThat(text)
            .contains("SOLVTECH")
            .contains("529.982.247-25")
            .contains("Página " + p + " de " + reader.getNumberOfPages())
            .doesNotContain("{{")
            .doesNotContain("}}")
            .doesNotContain("null");
      }
    }

    // 3. Default header & footer design with null company fields
    UpdateCompanyPdfSettingsRequest defaultDraft =
        new UpdateCompanyPdfSettingsRequest(
            "A4",
            "PORTRAIT",
            true,
            DefaultPdfDesigns.defaultHeader(),
            true,
            DefaultPdfDesigns.defaultFooter());
    Company nameOnlyCompany = new Company();
    nameOnlyCompany.setName("SOLVTECH");
    byte[] defaultPdf =
        PdfDesignRenderer.generatePreviewPdf(
            nameOnlyCompany, null, Map.of(), defaultDraft, ZoneId.of("America/Sao_Paulo"));
    try (PdfReader reader = new PdfReader(defaultPdf)) {
      PdfTextExtractor extractor = new PdfTextExtractor(reader);
      for (int p = 1; p <= reader.getNumberOfPages(); p++) {
        String text = extractor.getTextFromPage(p).replace('\u00a0', ' ').replaceAll("\\s+", " ");
        assertThat(text)
            .contains("SOLVTECH")
            .doesNotContain("{{")
            .doesNotContain("}}");
      }
    }
  }

  private static boolean hasEmbeddedImage(PdfReader reader, int page) {
    PdfDictionary resources = reader.getPageN(page).getAsDict(PdfName.RESOURCES);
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
