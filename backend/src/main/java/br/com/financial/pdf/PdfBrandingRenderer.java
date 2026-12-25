package br.com.financial.pdf;

import br.com.financial.common.util.BrazilianFormatters;
import br.com.financial.company.entity.Company;
import br.com.financial.pdf.design.CompanyPdfSettingsResponse;
import br.com.financial.pdf.design.PdfDesignRenderer;
import br.com.financial.pdf.design.PdfTokenResolver;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Image;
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
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

@Slf4j
public final class PdfBrandingRenderer {

  private static final float MAX_LOGO_WIDTH_PT = 82f;
  private static final float MAX_LOGO_HEIGHT_PT = 42f;
  private static final Color SLATE_500 = new Color(100, 116, 139);

  private PdfBrandingRenderer() {}

  public static Image loadLogoImage(byte[] logoBytes, float maxWidthPt, float maxHeightPt) {
    if (logoBytes == null || logoBytes.length == 0) {
      return null;
    }
    try {
      Image image = Image.getInstance(logoBytes);
      if (image.getPlainWidth() <= 0f || image.getPlainHeight() <= 0f) {
        return null;
      }
      image.scaleToFit(maxWidthPt, maxHeightPt);
      image.setAlignment(Element.ALIGN_CENTER);
      return image;
    } catch (Exception ex) {
      log.warn("Ignoring invalid company logo image during PDF rendering: {}", ex.getMessage());
      return null;
    }
  }

  @FunctionalInterface
  public interface PdfBodyWriter {
    void write(Document document) throws DocumentException;
  }

  /**
   * Shared PDF generation wrapper used by all document modules. When the company has a customized
   * v2 WYSIWYG header/footer design, reserves exact margins and stamps the header and footer onto
   * every generated page with resolved dynamic company and page tokens. Otherwise falls back to
   * the branded default header/footer palette.
   */
  public static byte[] renderBrandedDocument(
      Company company,
      PdfBrandingTheme theme,
      String reportTitle,
      String reportSubtitle,
      Instant generatedAt,
      ZoneId zoneId,
      PdfBodyWriter bodyWriter) {
    CompanyPdfSettingsResponse custom = theme != null ? theme.pdfSettings() : null;
    boolean useCustomCanvas = custom != null && custom.customized();

    try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
      if (useCustomCanvas) {
        Rectangle pageRect =
            PdfDesignRenderer.resolvePageSize(custom.pageSize(), custom.pageOrientation());
        float ml =
            PdfDesignRenderer.effectiveMargin(
                custom.headerDesign() != null ? custom.headerDesign().marginLeft() : null, 36f);
        float mr =
            PdfDesignRenderer.effectiveMargin(
                custom.headerDesign() != null ? custom.headerDesign().marginRight() : null, 36f);
        float mt =
            PdfDesignRenderer.effectiveMargin(
                custom.headerDesign() != null ? custom.headerDesign().marginTop() : null, 28f);
        float mb =
            PdfDesignRenderer.effectiveMargin(
                custom.footerDesign() != null ? custom.footerDesign().marginBottom() : null, 28f);
        float headerH =
            PdfDesignRenderer.effectiveHeaderHeight(custom.headerDesign(), custom.headerEnabled());
        float footerH =
            PdfDesignRenderer.effectiveFooterHeight(custom.footerDesign(), custom.footerEnabled());

        float docTop = mt + (custom.headerEnabled() ? headerH + 12f : 0f);
        float docBottom = mb + (custom.footerEnabled() ? footerH + 12f : 0f);

        Document document = new Document(pageRect, ml, mr, docTop, docBottom);
        PdfWriter.getInstance(document, baos);
        document.open();
        bodyWriter.write(document);
        document.close();

        return PdfDesignRenderer.stampHeaderAndFooter(
            baos.toByteArray(),
            company != null ? company : theme.company(),
            custom,
            theme.logoBytes(),
            theme.assetBytes(),
            reportTitle,
            reportSubtitle,
            generatedAt,
            zoneId);
      }

      Company effectiveCompany =
          company != null ? company : (theme != null ? theme.company() : null);
      Map<String, String> defaultTokenCtx =
          PdfTokenResolver.buildContext(
              effectiveCompany, reportTitle, reportSubtitle, generatedAt, zoneId, 1, 1);
      String resolvedReportTitle = PdfTokenResolver.resolve(reportTitle, defaultTokenCtx);
      String resolvedReportSubtitle = PdfTokenResolver.resolve(reportSubtitle, defaultTokenCtx);
      String resolvedCompanyName =
          effectiveCompany != null
              ? PdfTokenResolver.resolve(effectiveCompany.getName(), defaultTokenCtx)
              : "";

      Document document = new Document(PageSize.A4, 34f, 34f, 32f, 44f);
      PdfWriter pdfWriter = PdfWriter.getInstance(document, baos);
      pdfWriter.setPageEvent(
          new BrandedFooterPageEvent(
              resolvedCompanyName,
              BrazilianFormatters.formatDateTime(generatedAt, zoneId),
              theme));
      document.open();
      addBrandedCompanyHeader(
          document,
          effectiveCompany,
          theme,
          resolvedReportTitle,
          resolvedReportSubtitle,
          generatedAt,
          zoneId);
      bodyWriter.write(document);
      document.close();
      return baos.toByteArray();
    } catch (Exception ex) {
      throw new IllegalStateException("Failed to generate branded PDF document", ex);
    }
  }

  public static void addBrandedCompanyHeader(
      Document document,
      Company company,
      PdfBrandingTheme theme,
      String reportTitle,
      String reportSubtitle,
      Instant generatedAt,
      ZoneId zoneId)
      throws DocumentException {
    Image logoImage =
        loadLogoImage(theme.logoBytes(), MAX_LOGO_WIDTH_PT, MAX_LOGO_HEIGHT_PT);

    PdfPTable banner = new PdfPTable(new float[] {64f, 36f});
    banner.setWidthPercentage(100);
    banner.setSpacingAfter(12f);

    PdfPCell leftCell = new PdfPCell();
    leftCell.setBackgroundColor(theme.primary());
    leftCell.setBorder(Rectangle.BOTTOM);
    leftCell.setBorderColorBottom(theme.accent());
    leftCell.setBorderWidthBottom(2.5f);
    leftCell.setPadding(12f);
    leftCell.setVerticalAlignment(Element.ALIGN_MIDDLE);

    if (logoImage != null) {
      PdfPTable identityGrid = new PdfPTable(new float[] {28f, 72f});
      identityGrid.setWidthPercentage(100);

      PdfPCell logoCell = new PdfPCell(logoImage, false);
      logoCell.setBackgroundColor(theme.primary());
      logoCell.setBorder(Rectangle.NO_BORDER);
      logoCell.setPadding(0f);
      logoCell.setPaddingRight(10f);
      logoCell.setHorizontalAlignment(Element.ALIGN_CENTER);
      logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);

      PdfPCell textCell = new PdfPCell();
      textCell.setBackgroundColor(theme.primary());
      textCell.setBorder(Rectangle.NO_BORDER);
      textCell.setPadding(0f);
      textCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
      populateCompanyIdentity(textCell, company, theme);

      identityGrid.addCell(logoCell);
      identityGrid.addCell(textCell);
      leftCell.addElement(identityGrid);
    } else {
      populateCompanyIdentity(leftCell, company, theme);
    }

    PdfPCell rightCell = new PdfPCell();
    rightCell.setBackgroundColor(theme.primary());
    rightCell.setBorder(Rectangle.BOTTOM);
    rightCell.setBorderColorBottom(theme.accent());
    rightCell.setBorderWidthBottom(2.5f);
    rightCell.setPadding(12f);
    rightCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
    rightCell.setVerticalAlignment(Element.ALIGN_MIDDLE);

    Paragraph titlePara = new Paragraph(reportTitle, theme.titleFont());
    titlePara.setAlignment(Element.ALIGN_RIGHT);
    titlePara.setSpacingAfter(4f);
    rightCell.addElement(titlePara);

    if (StringUtils.hasText(reportSubtitle)) {
      Paragraph subPara = new Paragraph(reportSubtitle, theme.headerSubFont());
      subPara.setAlignment(Element.ALIGN_RIGHT);
      subPara.setSpacingAfter(4f);
      rightCell.addElement(subPara);
    }

    Paragraph genPara =
        new Paragraph(
            "Emitido em: " + BrazilianFormatters.formatDateTime(generatedAt, zoneId),
            theme.headerSubFont());
    genPara.setAlignment(Element.ALIGN_RIGHT);
    rightCell.addElement(genPara);

    banner.addCell(leftCell);
    banner.addCell(rightCell);
    document.add(banner);
  }

  private static void populateCompanyIdentity(
      PdfPCell cell, Company company, PdfBrandingTheme theme) {
    if (company == null) {
      return;
    }
    Map<String, String> ctx = PdfTokenResolver.buildContext(company, null, null, null, null, null, null);
    String cleanName = PdfTokenResolver.resolve(company.getName(), ctx);
    if (StringUtils.hasText(cleanName)) {
      Paragraph companyName = new Paragraph(cleanName, theme.companyNameFont());
      companyName.setSpacingAfter(3f);
      cell.addElement(companyName);
    }

    String identificationLine =
        CompanyIdentificationFormatter.formatHeaderIdentificationLine(company);
    if (identificationLine != null) {
      Paragraph taxLine =
          new Paragraph(PdfTokenResolver.resolve(identificationLine, ctx), theme.headerSubFont());
      taxLine.setSpacingAfter(2f);
      cell.addElement(taxLine);
    }

    List<String> contacts = new ArrayList<>();
    if (StringUtils.hasText(company.getEmail())) {
      String cleanEmail = PdfTokenResolver.resolve(company.getEmail().trim(), ctx);
      if (StringUtils.hasText(cleanEmail)) {
        contacts.add(cleanEmail);
      }
    }
    String phone = BrazilianFormatters.formatPhone(company.getPhone());
    if (phone != null) {
      String cleanPhone = PdfTokenResolver.resolve(phone, ctx);
      if (StringUtils.hasText(cleanPhone)) {
        contacts.add(cleanPhone);
      }
    }
    if (!contacts.isEmpty()) {
      Paragraph contactLine = new Paragraph(String.join(" · ", contacts), theme.headerSubFont());
      contactLine.setSpacingAfter(2f);
      cell.addElement(contactLine);
    }

    String address = BrazilianFormatters.formatCompanyAddress(company.getAddress());
    if (address != null) {
      String cleanAddr = PdfTokenResolver.resolve(address, ctx);
      if (StringUtils.hasText(cleanAddr)) {
        cell.addElement(new Paragraph(cleanAddr, theme.headerSubFont()));
      }
    }
  }

  public static final class BrandedFooterPageEvent extends PdfPageEventHelper {
    private final String companyName;
    private final String generatedAtText;
    private final Color ruleColor;
    private final PdfBrandingTheme theme;
    private PdfTemplate totalTemplate;
    private BaseFont baseFont;

    public BrandedFooterPageEvent(
        String companyName, String generatedAtText, PdfBrandingTheme theme) {
      this.companyName = StringUtils.hasText(companyName) ? companyName.trim() : "";
      this.generatedAtText = generatedAtText;
      this.ruleColor = theme != null ? theme.borderAccent() : new Color(203, 213, 225);
      this.theme = theme;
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

      cb.saveState();
      cb.setColorStroke(ruleColor);
      cb.setLineWidth(0.75f);
      cb.moveTo(document.left(), bottom + 11f);
      cb.lineTo(document.right(), bottom + 11f);
      cb.stroke();
      cb.restoreState();

      String leftText =
          (companyName.isEmpty() ? "" : companyName + " · ") + "Gerado em " + generatedAtText;
      ColumnText.showTextAligned(
          cb,
          Element.ALIGN_LEFT,
          new Phrase(leftText, PdfBrandingTheme.font(8f, 0, SLATE_500)),
          document.left(),
          bottom,
          0);

      String pagePrefix = "Página " + writer.getPageNumber() + " de ";
      float prefixWidth = baseFont.getWidthPoint(pagePrefix, 8f);
      float rightBase = document.right() - 24f;
      cb.beginText();
      cb.setFontAndSize(baseFont, 8f);
      cb.setColorFill(SLATE_500);
      cb.setTextMatrix(rightBase - prefixWidth, bottom);
      cb.showText(pagePrefix);
      cb.endText();
      cb.addTemplate(totalTemplate, rightBase, bottom);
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
