package br.com.financial.payroll;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

public final class SimplePdf {
  private SimplePdf() {}

  public static byte[] document(String text) {
    var lines = text.split("\\n");
    var objects = new ArrayList<String>();
    objects.add("<< /Type /Catalog /Pages 2 0 R >>");
    objects.add("<< /Type /Pages /Kids [3 0 R] /Count 1 >>");
    objects.add(
        "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 5 0 R >> >> /Contents 4 0 R >>");
    var content = new StringBuilder("BT /F1 10 Tf 50 740 Td ");
    for (int i = 0; i < lines.length; i++) {
      if (i > 0) content.append(" 0 -16 Td ");
      content
          .append("(")
          .append(lines[i].replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)"))
          .append(") Tj");
    }
    content.append(" ET");
    objects.add("<< /Length " + content.length() + " >>\nstream\n" + content + "\nendstream");
    objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>");
    var out = new StringBuilder("%PDF-1.4\n");
    var offsets = new ArrayList<Integer>();
    for (int i = 0; i < objects.size(); i++) {
      offsets.add(out.length());
      out.append(i + 1).append(" 0 obj\n").append(objects.get(i)).append("\nendobj\n");
    }
    int xref = out.length();
    out.append("xref\n0 ").append(objects.size() + 1).append("\n0000000000 65535 f \n");
    for (int offset : offsets) out.append(String.format("%010d 00000 n \n", offset));
    out.append("trailer << /Size ")
        .append(objects.size() + 1)
        .append(" /Root 1 0 R >>\nstartxref\n")
        .append(xref)
        .append("\n%%EOF");
    return out.toString().getBytes(StandardCharsets.ISO_8859_1);
  }
}
