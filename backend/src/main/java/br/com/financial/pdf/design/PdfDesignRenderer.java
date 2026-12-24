package br.com.financial.pdf.design;

import br.com.financial.company.entity.Company;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfGState;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.PdfStamper;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.util.StringUtils;

/** Exact WYSIWYG renderer for v2 {@link PdfDesignDocument} canvases via OpenPDF. */
@Slf4j
public final class PdfDesignRenderer {

  private static final Color DEFAULT_TEXT = new Color(15, 23, 42);
  private static final Color DEFAULT_DIVIDER = new Color(203, 213, 225);
  private static final float DEFAULT_MARGIN_H = 36f;
  private static final float DEFAULT_MARGIN_V = 28f;

  private PdfDesignRenderer() {}

  public static Rectangle resolvePageSize(String pageSize, String orientation) {
    Rectangle base =
        switch (pageSize == null ? "A4" : pageSize.trim().toUpperCase()) {
          case "LETTER" -> PageSize.LETTER;
          case "LEGAL" -> PageSize.LEGAL;
          default -> PageSize.A4;
        };
    return "LANDSCAPE".equalsIgnoreCase(orientation) ? base.rotate() : base;
  }

  public static float effectiveMargin(Float custom, float fallback) {
    return custom != null && custom >= 0f ? custom : fallback;
  }

  public static float effectiveHeaderHeight(PdfDesignDocument doc, boolean enabled) {
    if (!enabled || doc == null) {
      return 0f;
    }
    return doc.height() != null && doc.height() > 0f ? doc.height() : 92f;
  }

  public static float effectiveFooterHeight(PdfDesignDocument doc, boolean enabled) {
    if (!enabled || doc == null) {
      return 0f;
    }
    return doc.height() != null && doc.height() > 0f ? doc.height() : 32f;
  }

  public static void drawCanvas(
      PdfContentByte cb,
      PdfDesignDocument doc,
      float originX,
      float originBottomY,
      float targetWidth,
      byte[] logoBytes,
      Map<String, byte[]> assetBytesMap,
      Map<String, String> tokenContext) {
    if (doc == null) {
      return;
    }
    float docW = doc.width() != null && doc.width() > 0f ? doc.width() : targetWidth;
    float docH = doc.height() != null && doc.height() > 0f ? doc.height() : 92f;
    float scale = targetWidth > 0f && docW > 0f ? targetWidth / docW : 1f;
    float scaledW = docW * scale;
    float scaledH = docH * scale;

    cb.saveState();
    cb.rectangle(originX, originBottomY, scaledW, scaledH);
    cb.clip();
    cb.newPath();

    // Scale coordinate system cleanly when target width differs from design width
    if (Math.abs(scale - 1f) > 0.001f) {
      cb.concatCTM(scale, 0f, 0f, scale, originX * (1f - scale), originBottomY * (1f - scale));
    }

    // Canvas background
    Color bg = parseHex(doc.backgroundColor());
    if (bg != null) {
      float bgOpacity = clamp01(doc.backgroundOpacity(), 1f);
      if (bgOpacity > 0f) {
        cb.saveState();
        applyOpacity(cb, bgOpacity);
        cb.setColorFill(bg);
        cb.rectangle(originX, originBottomY, docW, docH);
        cb.fill();
        cb.restoreState();
      }
    }

    // Canvas top & bottom borders
    float topBorderW = val(doc.borderTopWidth(), 0f);
    if (topBorderW > 0f) {
      cb.saveState();
      cb.setColorStroke(parseHexOr(doc.borderTopColor(), DEFAULT_DIVIDER));
      cb.setLineWidth(topBorderW);
      float ly = originBottomY + docH - (topBorderW / 2f);
      cb.moveTo(originX, ly);
      cb.lineTo(originX + docW, ly);
      cb.stroke();
      cb.restoreState();
    }

    float bottomBorderW = val(doc.borderBottomWidth(), 0f);
    if (bottomBorderW > 0f) {
      cb.saveState();
      cb.setColorStroke(parseHexOr(doc.borderBottomColor(), DEFAULT_DIVIDER));
      cb.setLineWidth(bottomBorderW);
      float ly = originBottomY + (bottomBorderW / 2f);
      cb.moveTo(originX, ly);
      cb.lineTo(originX + docW, ly);
      cb.stroke();
      cb.restoreState();
    }

    // Elements sorted by zIndex
    if (doc.elements() != null && !doc.elements().isEmpty()) {
      List<PdfCanvasElement> sorted = new ArrayList<>(doc.elements());
      sorted.sort(
          Comparator.comparingInt(el -> el != null && el.zIndex() != null ? el.zIndex() : 0));

      for (PdfCanvasElement el : sorted) {
        if (el == null || Boolean.FALSE.equals(el.visible()) || el.type() == null) {
          continue;
        }
        drawElement(cb, el, originX, originBottomY, docH, logoBytes, assetBytesMap, tokenContext);
      }
    }

    cb.restoreState();
  }

  private static void drawElement(
      PdfContentByte cb,
      PdfCanvasElement el,
      float originX,
      float originBottomY,
      float canvasH,
      byte[] logoBytes,
      Map<String, byte[]> assetBytesMap,
      Map<String, String> tokenContext) {
    float w = Math.max(1f, val(el.width(), 10f));
    float h = Math.max(1f, val(el.height(), 10f));
    float pdfX = originX + val(el.x(), 0f);
    float pdfY = originBottomY + (canvasH - val(el.y(), 0f) - h);
    float rotation = val(el.rotation(), 0f);
    float opacity = clamp01(el.opacity(), 1f);
    String type = el.type().trim().toUpperCase();

    cb.saveState();
    if (Math.abs(rotation) > 0.01f) {
      double cx = pdfX + (w / 2.0);
      double cy = pdfY + (h / 2.0);
      AffineTransform at = new AffineTransform();
      at.translate(cx, cy);
      // CSS rotation is clockwise; PDF Y-up rotation is counter-clockwise
      at.rotate(Math.toRadians(-rotation));
      at.translate(-cx, -cy);
      double[] m = new double[6];
      at.getMatrix(m);
      cb.concatCTM((float) m[0], (float) m[1], (float) m[2], (float) m[3], (float) m[4], (float) m[5]);
    }

    // Drop shadow (rendered beneath element)
    if (Boolean.TRUE.equals(el.shadowEnabled()) && !"LINE".equals(type)) {
      float sx = val(el.shadowOffsetX(), 1f);
      float sy = -val(el.shadowOffsetY(), 2f); // CSS Y-down -> PDF Y-up
      float sOpacity = clamp01(el.shadowOpacity(), 0.2f);
      Color sColor = parseHexOr(el.shadowColor(), DEFAULT_TEXT);
      cb.saveState();
      applyOpacity(cb, sOpacity * opacity);
      cb.setColorFill(sColor);
      if ("CIRCLE".equals(type)) {
        cb.ellipse(pdfX + sx, pdfY + sy, pdfX + sx + w, pdfY + sy + h);
      } else {
        float r = Math.min(val(el.borderRadius(), 0f), Math.min(w, h) / 2f);
        if (r > 0.1f) {
          cb.roundRectangle(pdfX + sx, pdfY + sy, w, h, r);
        } else {
          cb.rectangle(pdfX + sx, pdfY + sy, w, h);
        }
      }
      cb.fill();
      cb.restoreState();
    }

    applyOpacity(cb, opacity);

    switch (type) {
      case "RECTANGLE" -> drawRectangle(cb, el, pdfX, pdfY, w, h);
      case "CIRCLE" -> drawCircle(cb, el, pdfX, pdfY, w, h);
      case "LINE" -> drawLine(cb, el, pdfX, pdfY, w, h);
      case "LOGO" -> drawImageBox(cb, el, pdfX, pdfY, w, h, logoBytes);
      case "IMAGE" -> {
        byte[] imgBytes =
            StringUtils.hasText(el.assetId()) && assetBytesMap != null
                ? assetBytesMap.get(el.assetId().trim())
                : null;
        drawImageBox(cb, el, pdfX, pdfY, w, h, imgBytes);
      }
      case "TEXT" -> drawTextElement(cb, el, pdfX, pdfY, w, h, tokenContext);
      default -> log.debug("Skipping unknown PDF canvas element type={}", type);
    }

    cb.restoreState();
  }

  private static void drawRectangle(
      PdfContentByte cb, PdfCanvasElement el, float pdfX, float pdfY, float w, float h) {
    float radius = Math.min(Math.max(0f, val(el.borderRadius(), 0f)), Math.min(w, h) / 2f);
    Color bg = parseHex(el.backgroundColor());
    if (bg != null) {
      cb.setColorFill(bg);
      if (radius > 0.1f) {
        cb.roundRectangle(pdfX, pdfY, w, h, radius);
      } else {
        cb.rectangle(pdfX, pdfY, w, h);
      }
      cb.fill();
    }
    float bw = val(el.borderWidth(), 0f);
    if (bw > 0f) {
      cb.saveState();
      cb.setColorStroke(parseHexOr(el.borderColor(), DEFAULT_DIVIDER));
      cb.setLineWidth(bw);
      applyStrokeDash(cb, el.borderStyle(), bw);
      if (radius > 0.1f) {
        cb.roundRectangle(pdfX + bw / 2f, pdfY + bw / 2f, Math.max(0.5f, w - bw), Math.max(0.5f, h - bw), radius);
      } else {
        cb.rectangle(pdfX + bw / 2f, pdfY + bw / 2f, Math.max(0.5f, w - bw), Math.max(0.5f, h - bw));
      }
      cb.stroke();
      cb.restoreState();
    }
  }

  private static void drawCircle(
      PdfContentByte cb, PdfCanvasElement el, float pdfX, float pdfY, float w, float h) {
    Color bg = parseHex(el.backgroundColor());
    if (bg != null) {
      cb.setColorFill(bg);
      cb.ellipse(pdfX, pdfY, pdfX + w, pdfY + h);
      cb.fill();
    }
    float bw = val(el.borderWidth(), 0f);
    if (bw > 0f) {
      cb.saveState();
      cb.setColorStroke(parseHexOr(el.borderColor(), DEFAULT_DIVIDER));
      cb.setLineWidth(bw);
      applyStrokeDash(cb, el.borderStyle(), bw);
      float inset = bw / 2f;
      cb.ellipse(pdfX + inset, pdfY + inset, pdfX + w - inset, pdfY + h - inset);
      cb.stroke();
      cb.restoreState();
    }
  }

  private static void drawLine(
      PdfContentByte cb, PdfCanvasElement el, float pdfX, float pdfY, float w, float h) {
    float sw = Math.max(0.5f, val(el.strokeWidth(), 1f));
    Color sc = parseHexOr(el.strokeColor(), DEFAULT_DIVIDER);
    String dir = el.lineDirection() != null ? el.lineDirection().trim().toUpperCase() : "HORIZONTAL";
    cb.saveState();
    cb.setColorStroke(sc);
    cb.setLineWidth(sw);
    applyStrokeDash(cb, el.strokeStyle(), sw);
    switch (dir) {
      case "VERTICAL" -> {
        float midX = pdfX + w / 2f;
        cb.moveTo(midX, pdfY);
        cb.lineTo(midX, pdfY + h);
      }
      case "DIAGONAL" -> {
        cb.moveTo(pdfX, pdfY + h);
        cb.lineTo(pdfX + w, pdfY);
      }
      default -> {
        float midY = pdfY + h / 2f;
        cb.moveTo(pdfX, midY);
        cb.lineTo(pdfX + w, midY);
      }
    }
    cb.stroke();
    cb.restoreState();
  }

  private static void drawImageBox(
      PdfContentByte cb,
      PdfCanvasElement el,
      float pdfX,
      float pdfY,
      float w,
      float h,
      byte[] rawBytes) {
    // Optional background & border box
    drawRectangle(cb, el, pdfX, pdfY, w, h);
    if (rawBytes == null || rawBytes.length == 0) {
      return;
    }
    try {
      byte[] effectiveBytes = applyCropIfNeeded(rawBytes, el);
      Image image = Image.getInstance(effectiveBytes);
      float natW = image.getPlainWidth();
      float natH = image.getPlainHeight();
      if (natW <= 0f || natH <= 0f) {
        return;
      }

      float padL = val(el.paddingLeft(), 0f);
      float padR = val(el.paddingRight(), 0f);
      float padT = val(el.paddingTop(), 0f);
      float padB = val(el.paddingBottom(), 0f);
      float boxX = pdfX + padL;
      float boxY = pdfY + padB;
      float boxW = Math.max(1f, w - padL - padR);
      float boxH = Math.max(1f, h - padT - padB);

      String fit = el.objectFit() != null ? el.objectFit().trim().toUpperCase() : "CONTAIN";
      boolean preserve = el.preserveAspectRatio() == null || el.preserveAspectRatio();

      cb.saveState();
      float radius = Math.min(Math.max(0f, val(el.borderRadius(), 0f)), Math.min(w, h) / 2f);
      if ("COVER".equals(fit) || radius > 0.1f) {
        if (radius > 0.1f) {
          cb.roundRectangle(boxX, boxY, boxW, boxH, radius);
        } else {
          cb.rectangle(boxX, boxY, boxW, boxH);
        }
        cb.clip();
        cb.newPath();
      }

      float drawW;
      float drawH;
      if ("FILL".equals(fit) || !preserve) {
        drawW = boxW;
        drawH = boxH;
      } else if ("COVER".equals(fit)) {
        float scale = Math.max(boxW / natW, boxH / natH);
        drawW = natW * scale;
        drawH = natH * scale;
      } else {
        float scale = Math.min(boxW / natW, boxH / natH);
        drawW = natW * scale;
        drawH = natH * scale;
      }

      float drawX = boxX + (boxW - drawW) / 2f;
      float drawY = boxY + (boxH - drawH) / 2f;
      image.scaleAbsolute(drawW, drawH);
      image.setAbsolutePosition(drawX, drawY);
      cb.addImage(image);
      cb.restoreState();
    } catch (Exception ex) {
      log.warn("Ignoring invalid image in PDF canvas element id={}: {}", el.id(), ex.getMessage());
    }
  }

  private static byte[] applyCropIfNeeded(byte[] rawBytes, PdfCanvasElement el) {
    float cx = clamp01(el.cropX(), 0f);
    float cy = clamp01(el.cropY(), 0f);
    float cw = clamp01(el.cropWidth(), 1f);
    float ch = clamp01(el.cropHeight(), 1f);
    if (cx <= 0.001f && cy <= 0.001f && cw >= 0.999f && ch >= 0.999f) {
      return rawBytes;
    }
    try {
      BufferedImage src = ImageIO.read(new ByteArrayInputStream(rawBytes));
      if (src == null || src.getWidth() <= 0 || src.getHeight() <= 0) {
        return rawBytes;
      }
      int px = Math.min(src.getWidth() - 1, Math.round(cx * src.getWidth()));
      int py = Math.min(src.getHeight() - 1, Math.round(cy * src.getHeight()));
      int pw = Math.max(1, Math.min(src.getWidth() - px, Math.round(cw * src.getWidth())));
      int ph = Math.max(1, Math.min(src.getHeight() - py, Math.round(ch * src.getHeight())));
      BufferedImage cropped = src.getSubimage(px, py, pw, ph);
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      ImageIO.write(cropped, "png", out);
      return out.toByteArray();
    } catch (Exception ex) {
      log.warn("Failed to crop image for element id={}: {}", el.id(), ex.getMessage());
      return rawBytes;
    }
  }

  private static void drawTextElement(
      PdfContentByte cb,
      PdfCanvasElement el,
      float pdfX,
      float pdfY,
      float w,
      float h,
      Map<String, String> tokenContext) {
    // Optional background & border box
    drawRectangle(cb, el, pdfX, pdfY, w, h);

    String resolved = PdfTokenResolver.resolve(el.content(), tokenContext);
    if (!StringUtils.hasText(resolved)) {
      return;
    }

    float padL = val(el.paddingLeft(), 0f);
    float padR = val(el.paddingRight(), 0f);
    float padT = val(el.paddingTop(), 0f);
    float padB = val(el.paddingBottom(), 0f);

    float left = pdfX + padL;
    float right = pdfX + w - padR;
    float top = pdfY + h - padT;
    float bottom = pdfY + padB;
    if (right <= left || top <= bottom) {
      return;
    }

    float fontSize = Math.max(6f, val(el.fontSize(), 9f));
    float lineHeight = Math.max(0.8f, val(el.lineHeight(), 1.25f));
    float leading = fontSize * lineHeight;
    float letterSpacing = val(el.letterSpacing(), 0f);

    Font font =
        buildFont(
            el.fontFamily(),
            fontSize,
            Boolean.TRUE.equals(el.bold()),
            Boolean.TRUE.equals(el.italic()),
            Boolean.TRUE.equals(el.underline()),
            parseHexOr(el.textColor(), DEFAULT_TEXT));

    int hAlign = parseTextAlign(el.textAlign());
    String vAlign =
        el.verticalAlign() != null ? el.verticalAlign().trim().toUpperCase() : "TOP";

    try {
      cb.saveState();
      cb.rectangle(pdfX, pdfY, w, h);
      cb.clip();
      cb.newPath();

      Phrase phrase = buildPhrase(resolved, font, letterSpacing);

      // Compute starting top coordinate for vertical alignment using simulation pass
      float effectiveTop = top;
      if ("MIDDLE".equals(vAlign) || "BOTTOM".equals(vAlign)) {
        ColumnText measure = new ColumnText(cb);
        measure.setSimpleColumn(phrase, left, bottom, right, top, leading, hAlign);
        measure.setLeading(leading);
        measure.setUseAscender(true);
        measure.go(true);
        float usedHeight = top - measure.getYLine();
        float available = top - bottom;
        if (usedHeight > 0f && usedHeight < available) {
          float free = available - usedHeight;
          effectiveTop = "MIDDLE".equals(vAlign) ? top - (free / 2f) : top - free;
        }
      }

      ColumnText ct = new ColumnText(cb);
      ct.setSimpleColumn(phrase, left, bottom, right, effectiveTop, leading, hAlign);
      ct.setLeading(leading);
      ct.setUseAscender(true);
      ct.go();

      cb.restoreState();
    } catch (Exception ex) {
      log.warn("Failed to render text element id={}: {}", el.id(), ex.getMessage());
    }
  }

  private static Phrase buildPhrase(String text, Font font, float letterSpacing) {
    Phrase phrase = new Phrase();
    Chunk chunk = new Chunk(text, font);
    if (Math.abs(letterSpacing) > 0.01f) {
      chunk.setCharacterSpacing(letterSpacing);
    }
    phrase.add(chunk);
    return phrase;
  }

  public static byte[] stampHeaderAndFooter(
      byte[] bodyPdfBytes,
      Company company,
      CompanyPdfSettingsResponse pdfSettings,
      byte[] logoBytes,
      Map<String, byte[]> assetBytesMap,
      String docTitle,
      String docSubtitle,
      Instant generatedAt,
      ZoneId zoneId) {
    if (pdfSettings == null) {
      return bodyPdfBytes;
    }
    PdfDesignDocument header = pdfSettings.headerDesign();
    PdfDesignDocument footer = pdfSettings.footerDesign();
    boolean drawHeader = pdfSettings.headerEnabled() && header != null;
    boolean drawFooter = pdfSettings.footerEnabled() && footer != null;
    if (!drawHeader && !drawFooter) {
      return bodyPdfBytes;
    }

    try (PdfReader reader = new PdfReader(bodyPdfBytes);
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      PdfStamper stamper = new PdfStamper(reader, out);
      int totalPages = reader.getNumberOfPages();

      for (int page = 1; page <= totalPages; page++) {
        Rectangle pageSize = reader.getPageSizeWithRotation(page);
        float pageW = pageSize.getWidth();
        float pageH = pageSize.getHeight();
        PdfContentByte over = stamper.getOverContent(page);

        Map<String, String> ctx =
            PdfTokenResolver.buildContext(
                company, docTitle, docSubtitle, generatedAt, zoneId, page, totalPages);

        if (drawHeader) {
          float ml = effectiveMargin(header.marginLeft(), DEFAULT_MARGIN_H);
          float mr = effectiveMargin(header.marginRight(), DEFAULT_MARGIN_H);
          float mt = effectiveMargin(header.marginTop(), DEFAULT_MARGIN_V);
          float headerH = effectiveHeaderHeight(header, true);
          float targetW = Math.max(50f, pageW - ml - mr);
          float originBottomY = pageH - mt - headerH;
          drawCanvas(over, header, ml, originBottomY, targetW, logoBytes, assetBytesMap, ctx);
        }

        if (drawFooter) {
          float ml = effectiveMargin(footer.marginLeft(), DEFAULT_MARGIN_H);
          float mr = effectiveMargin(footer.marginRight(), DEFAULT_MARGIN_H);
          float mb = effectiveMargin(footer.marginBottom(), DEFAULT_MARGIN_V);
          float targetW = Math.max(50f, pageW - ml - mr);
          drawCanvas(over, footer, ml, mb, targetW, logoBytes, assetBytesMap, ctx);
        }
      }

      stamper.close();
      return out.toByteArray();
    } catch (Exception ex) {
      throw new IllegalStateException("Failed to stamp custom PDF header/footer", ex);
    }
  }

  public static byte[] generatePreviewPdf(
      Company company,
      byte[] logoBytes,
      Map<String, byte[]> assetBytesMap,
      UpdateCompanyPdfSettingsRequest draft,
      ZoneId zoneId) {
    try {
      String pageSize = draft.pageSize() != null ? draft.pageSize() : "A4";
      String orientation = draft.pageOrientation() != null ? draft.pageOrientation() : "PORTRAIT";
      boolean headerEnabled = draft.headerEnabled() == null || draft.headerEnabled();
      boolean footerEnabled = draft.footerEnabled() == null || draft.footerEnabled();
      PdfDesignDocument header =
          draft.headerDesign() != null ? draft.headerDesign() : DefaultPdfDesigns.defaultHeader();
      PdfDesignDocument footer =
          draft.footerDesign() != null ? draft.footerDesign() : DefaultPdfDesigns.defaultFooter();
      Instant now = Instant.now();

      float ml = effectiveMargin(header.marginLeft(), DEFAULT_MARGIN_H);
      float mr = effectiveMargin(header.marginRight(), DEFAULT_MARGIN_H);
      float mt = effectiveMargin(header.marginTop(), DEFAULT_MARGIN_V);
      float mb = effectiveMargin(footer.marginBottom(), DEFAULT_MARGIN_V);
      float headerH = effectiveHeaderHeight(header, headerEnabled);
      float footerH = effectiveFooterHeight(footer, footerEnabled);

      float docTopMargin = mt + (headerEnabled ? headerH + 14f : 0f);
      float docBottomMargin = mb + (footerEnabled ? footerH + 14f : 0f);

      ByteArrayOutputStream bodyOut = new ByteArrayOutputStream();
      Document document =
          new Document(resolvePageSize(pageSize, orientation), ml, mr, docTopMargin, docBottomMargin);
      PdfWriter.getInstance(document, bodyOut);
      document.open();

      Font headingFont = buildFont("HELVETICA", 11f, true, false, false, DEFAULT_TEXT);
      Font bodyFont = buildFont("HELVETICA", 9f, false, false, false, new Color(71, 85, 105));

      for (int page = 1; page <= 2; page++) {
        if (page > 1) {
          document.newPage();
        }
        Paragraph p1 =
            new Paragraph(
                page == 1
                    ? "Página 1 — Conteúdo de Exemplo"
                    : "Página 2 — Continuação (Múltiplas Páginas)",
                headingFont);
        p1.setSpacingAfter(6f);
        document.add(p1);

        Paragraph p2 =
            new Paragraph(
                "Esta pré-visualização utiliza o motor real de geração de PDFs (OpenPDF) com o seu design visual WYSIWYG atual de cabeçalho, rodapé, logo, imagens e dados da empresa.",
                bodyFont);
        p2.setSpacingAfter(12f);
        document.add(p2);

        PdfPTable sample = new PdfPTable(new float[] {55f, 15f, 30f});
        sample.setWidthPercentage(100);
        String[] headers = {"Descrição do Item", "Qtd.", "Valor"};
        for (String h : headers) {
          PdfPCell hc =
              new PdfPCell(
                  new Phrase(h, buildFont("HELVETICA", 8.5f, true, false, false, DEFAULT_TEXT)));
          hc.setBackgroundColor(new Color(241, 245, 249));
          hc.setBorderColor(DEFAULT_DIVIDER);
          hc.setPadding(6f);
          sample.addCell(hc);
        }
        String[][] rows = {
          {"Item Demonstrativo A", "2", "R$ 450,00"},
          {"Item Demonstrativo B", "1", "R$ 1.200,00"},
          {"Serviço de Exemplo", "1", "R$ 300,00"},
        };
        for (String[] row : rows) {
          for (String cellVal : row) {
            PdfPCell dc = new PdfPCell(new Phrase(cellVal, bodyFont));
            dc.setBorderColor(DEFAULT_DIVIDER);
            dc.setPadding(6f);
            sample.addCell(dc);
          }
        }
        document.add(sample);
      }

      document.close();

      CompanyPdfSettingsResponse response =
          new CompanyPdfSettingsResponse(
              null,
              company != null ? company.getId() : null,
              pageSize,
              orientation,
              headerEnabled,
              header,
              footerEnabled,
              footer,
              true,
              now);
      return stampHeaderAndFooter(
          bodyOut.toByteArray(),
          company,
          response,
          logoBytes,
          assetBytesMap,
          "Documento de Exemplo",
          "Pré-visualização do PDF #001",
          now,
          zoneId);
    } catch (Exception ex) {
      throw new IllegalStateException("Failed to generate PDF preview", ex);
    }
  }

  private static void applyOpacity(PdfContentByte cb, float opacity) {
    float clamped = clamp01(opacity, 1f);
    if (clamped < 0.999f) {
      PdfGState gs = new PdfGState();
      gs.setFillOpacity(clamped);
      gs.setStrokeOpacity(clamped);
      cb.setGState(gs);
    }
  }

  private static void applyStrokeDash(PdfContentByte cb, String style, float lineWidth) {
    if (style == null) {
      return;
    }
    switch (style.trim().toUpperCase()) {
      case "DASHED" -> cb.setLineDash(Math.max(2f, lineWidth * 4f), Math.max(2f, lineWidth * 2.5f));
      case "DOTTED" -> cb.setLineDash(Math.max(0.8f, lineWidth), Math.max(1.5f, lineWidth * 2f));
      default -> {
        // solid
      }
    }
  }

  private static Font buildFont(
      String family, float size, boolean bold, boolean italic, boolean underline, Color color) {
    String pdfFamily =
        switch (family == null ? "HELVETICA" : family.trim().toUpperCase()) {
          case "TIMES_ROMAN" -> FontFactory.TIMES_ROMAN;
          case "COURIER" -> FontFactory.COURIER;
          default -> FontFactory.HELVETICA;
        };
    int style = Font.NORMAL;
    if (bold) {
      style |= Font.BOLD;
    }
    if (italic) {
      style |= Font.ITALIC;
    }
    if (underline) {
      style |= Font.UNDERLINE;
    }
    return FontFactory.getFont(
        pdfFamily, BaseFont.CP1252, BaseFont.NOT_EMBEDDED, size, style, color);
  }

  private static int parseTextAlign(String alignment) {
    if (alignment == null) {
      return Element.ALIGN_LEFT;
    }
    return switch (alignment.trim().toUpperCase()) {
      case "CENTER" -> Element.ALIGN_CENTER;
      case "RIGHT" -> Element.ALIGN_RIGHT;
      case "JUSTIFY" -> Element.ALIGN_JUSTIFIED;
      default -> Element.ALIGN_LEFT;
    };
  }

  private static Color parseHex(String hex) {
    if (!StringUtils.hasText(hex)) {
      return null;
    }
    String t = hex.trim();
    if (!t.matches("^#[0-9A-Fa-f]{6}$")) {
      return null;
    }
    return new Color(
        Integer.parseInt(t.substring(1, 3), 16),
        Integer.parseInt(t.substring(3, 5), 16),
        Integer.parseInt(t.substring(5, 7), 16));
  }

  private static Color parseHexOr(String hex, Color fallback) {
    Color parsed = parseHex(hex);
    return parsed != null ? parsed : fallback;
  }

  private static float val(Float v, float fallback) {
    return v != null ? v : fallback;
  }

  private static float clamp01(Float v, float fallback) {
    float x = v != null ? v : fallback;
    return Math.max(0f, Math.min(1f, x));
  }
}
