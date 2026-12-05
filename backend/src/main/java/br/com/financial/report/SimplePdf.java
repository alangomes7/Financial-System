package br.com.financial.report;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class SimplePdf {
  private static final int LINES_PER_PAGE = 42;

  private SimplePdf() {}

  public static byte[] document(String text) {
    String normalized = text == null ? "" : text.replace("\r\n", "\n").replace("\r", "\n");
    String[] rawLines = normalized.split("\n", -1);
    List<List<String>> pages = new ArrayList<>();
    for (int i = 0; i < rawLines.length; i += LINES_PER_PAGE) {
      int end = Math.min(rawLines.length, i + LINES_PER_PAGE);
      List<String> pageLines = new ArrayList<>(end - i);
      for (int j = i; j < end; j++) {
        pageLines.add(rawLines[j]);
      }
      pages.add(pageLines);
    }
    if (pages.isEmpty()) {
      pages.add(List.of(""));
    }

    int pageCount = pages.size();
    int fontObjNum = 3 + pageCount * 2;
    List<String> objects = new ArrayList<>();
    objects.add("<< /Type /Catalog /Pages 2 0 R >>");

    StringBuilder kids = new StringBuilder("[");
    for (int i = 0; i < pageCount; i++) {
      if (i > 0) {
        kids.append(' ');
      }
      kids.append(3 + i * 2).append(" 0 R");
    }
    kids.append(']');
    objects.add("<< /Type /Pages /Kids " + kids + " /Count " + pageCount + " >>");

    for (int i = 0; i < pageCount; i++) {
      int contentObjNum = 4 + i * 2;
      objects.add(
          "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 "
              + fontObjNum
              + " 0 R >> >> /Contents "
              + contentObjNum
              + " 0 R >>");

      List<String> pageLines = pages.get(i);
      StringBuilder content = new StringBuilder("BT /F1 10 Tf 50 740 Td ");
      for (int lineIdx = 0; lineIdx < pageLines.size(); lineIdx++) {
        if (lineIdx > 0) {
          content.append(" 0 -16 Td ");
        }
        String sanitized = toWinAnsiSafe(pageLines.get(lineIdx));
        content
            .append('(')
            .append(sanitized.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)"))
            .append(") Tj");
      }
      content.append(" ET");
      byte[] streamBytes = content.toString().getBytes(StandardCharsets.ISO_8859_1);
      objects.add(
          "<< /Length "
              + streamBytes.length
              + " >>\nstream\n"
              + new String(streamBytes, StandardCharsets.ISO_8859_1)
              + "\nendstream");
    }

    objects.add(
        "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>");

    StringBuilder out = new StringBuilder("%PDF-1.4\n");
    List<Integer> offsets = new ArrayList<>(objects.size());
    for (int i = 0; i < objects.size(); i++) {
      offsets.add(out.length());
      out.append(i + 1).append(" 0 obj\n").append(objects.get(i)).append("\nendobj\n");
    }
    int xref = out.length();
    out.append("xref\n0 ").append(objects.size() + 1).append("\n0000000000 65535 f \n");
    for (int offset : offsets) {
      out.append(String.format("%010d 00000 n \n", offset));
    }
    out.append("trailer << /Size ")
        .append(objects.size() + 1)
        .append(" /Root 1 0 R >>\nstartxref\n")
        .append(xref)
        .append("\n%%EOF");
    return out.toString().getBytes(StandardCharsets.ISO_8859_1);
  }

  private static String toWinAnsiSafe(String input) {
    if (input == null) {
      return "";
    }
    StringBuilder sb = new StringBuilder(input.length());
    for (int i = 0; i < input.length(); i++) {
      char c = input.charAt(i);
      if (c == '\t') {
        sb.append("  ");
      } else if (c >= 0x20 && c <= 0xFF) {
        sb.append(c);
      } else if (c == '—' || c == '–') {
        sb.append('-');
      } else {
        sb.append(' ');
      }
    }
    return sb.toString();
  }
}
