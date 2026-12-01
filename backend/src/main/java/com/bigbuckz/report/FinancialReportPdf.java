package com.bigbuckz.report;

import com.bigbuckz.exception.JournalOperationException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.http.HttpStatus;

import javax.swing.text.MutableAttributeSet;
import javax.swing.text.html.HTML;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.parser.ParserDelegator;
import java.io.*;
import java.util.ArrayList;
import java.util.List;

/** Converts only our generated report table to PDF. No external resource or HTML execution. */
public final class FinancialReportPdf {
    public byte[] render(String html) {
        try (var document = new PDDocument();
             var fontStream = FinancialReportPdf.class.getResourceAsStream("/fonts/NotoSans-Regular.ttf");
             var bytes = new ByteArrayOutputStream()) {
            if (fontStream == null) throw new IOException("Report font unavailable");
            var font = PDType0Font.load(document, fontStream);
            var table = parse(html);
            document.getDocumentInformation().setTitle("BigBuckz " + table.title);
            document.getDocumentInformation().setAuthor("BigBuckz");
            try (var writer = new Pages(document, font, table)) {
                writer.nextPage();
                for (var row : table.rows) writer.row(row.cells(), row.style());
                for (String note : table.notes) writer.row(List.of(note), "");
            }
            document.save(bytes);
            return bytes.toByteArray();
        } catch (IOException | IllegalArgumentException ex) {
            // Includes unsupported font glyphs; never silently replace account names or amounts.
            throw new JournalOperationException(HttpStatus.SERVICE_UNAVAILABLE, "UNAVAILABLE");
        }
    }

    private static final class Table {
        String title = "Financial Report";
        String dates = "";
        List<String> headings = new ArrayList<>();
        List<Row> rows = new ArrayList<>();
        List<String> notes = new ArrayList<>();
    }

    private record Row(List<String> cells, String style) {}

    private static Table parse(String html) throws IOException {
        var table = new Table();
        new ParserDelegator().parse(new StringReader(html), new HTMLEditorKit.ParserCallback() {
            private HTML.Tag capture;
            private final StringBuilder text = new StringBuilder();
            private List<String> row;
            private boolean header;
            private String rowStyle;
            private boolean afterTable;
            @Override public void handleStartTag(HTML.Tag tag, MutableAttributeSet attributes, int pos) {
                if (tag == HTML.Tag.TR) {
                    row = new ArrayList<>(); header = false;
                    Object style = attributes.getAttribute(HTML.Attribute.CLASS);
                    rowStyle = style == null ? "" : style.toString();
                }
                if (tag == HTML.Tag.H1 || tag == HTML.Tag.H2 || tag == HTML.Tag.P || tag == HTML.Tag.TH || tag == HTML.Tag.TD) {
                    capture = tag;
                    text.setLength(0);
                    if (tag == HTML.Tag.TH) header = true;
                }
            }
            @Override public void handleText(char[] data, int pos) {
                if (capture != null) text.append(data);
            }
            @Override public void handleEndTag(HTML.Tag tag, int pos) {
                if (tag == capture) {
                    String value = text.toString().replaceAll("\\s+", " ").trim();
                    if (tag == HTML.Tag.H1 || tag == HTML.Tag.H2) table.title = value;
                    else if (tag == HTML.Tag.P) {
                        if (afterTable) table.notes.add(value); else table.dates = value;
                    } else if (row != null) row.add(value);
                    capture = null;
                }
                if (tag == HTML.Tag.TR && row != null) {
                    if (header) table.headings = row; else table.rows.add(new Row(row, rowStyle));
                    row = null;
                }
                if (tag == HTML.Tag.TABLE) afterTable = true;
            }
        }, true);
        if (table.headings.isEmpty()) throw new IOException("Report table required");
        return table;
    }

    private static final class Pages implements AutoCloseable {
        private static final float MARGIN = 36, WIDTH = 720, SIZE = 9, LEADING = 14;
        private final PDDocument document;
        private final PDType0Font font;
        private final Table table;
        private PDPageContentStream stream;
        private float y;
        private int page;
        Pages(PDDocument document, PDType0Font font, Table table) {
            this.document = document; this.font = font; this.table = table;
        }
        void nextPage() throws IOException {
            if (stream != null) stream.close();
            var pdfPage = new PDPage(new PDRectangle(792, 612));
            document.addPage(pdfPage);
            stream = new PDPageContentStream(document, pdfPage);
            textCentered("BigBuckz", 396, 582, 10);
            textCentered(table.title, 396, 564, 14);
            textCentered(table.dates, 396, 545, 10);
            text("Page " + (++page), 700, 576, SIZE);
            y = 520;
            float columnWidth = WIDTH / table.headings.size();
            for (int c = 0; c < table.headings.size(); c++) {
                if (isMoneyColumn(c)) textRight(table.headings.get(c), MARGIN + (c + 1) * columnWidth - 4, y, SIZE);
                else text(table.headings.get(c), MARGIN + c * columnWidth, y, SIZE);
            }
            y -= LEADING * 1.5f;
        }
        void row(List<String> cells, String style) throws IOException {
            boolean finalTotal = "final-total".equals(style) || "section-total".equals(style);
            boolean subtotal = "subtotal".equals(style);
            float width = WIDTH / table.headings.size();
            List<List<String>> wrapped = new ArrayList<>();
            for (String cell : cells) wrapped.add(wrap(cell, width - 12));
            int count = wrapped.stream().mapToInt(List::size).max().orElse(1);
            float rowHeight = count * LEADING + 4;
            // Reserve space for the ruled total *before* drawing the row, so the
            // final amount and its accounting rules can never split across pages.
            if (rowHeight <= 509 - MARGIN && y - rowHeight - (finalTotal ? 15 : 0) < MARGIN) nextPage();
            if ("final-total".equals(style)) y -= 6;
            if (finalTotal || subtotal) drawFinalAmountRule(cells, width, y + 10, false);
            for (int line = 0; line < count; line++) {
                if (y < MARGIN + LEADING) nextPage();
                for (int col = 0; col < wrapped.size(); col++) {
                    if (line < wrapped.get(col).size()) {
                        String value = wrapped.get(col).get(line);
                        if (isMoneyColumn(col)) textRight(value, MARGIN + (col + 1) * width - 4, y, SIZE);
                        else text(value, MARGIN + col * width, y, SIZE);
                    }
                }
                y -= LEADING;
            }
            y -= 4;
            if (finalTotal) {
                drawFinalAmountRule(cells, width, y + 11, true);
                y -= 9;
            } else if (subtotal) {
                drawFinalAmountRule(cells, width, y + 11, false);
            }
        }
        private void drawFinalAmountRule(List<String> cells, float width, float baseline, boolean doubleRule) throws IOException {
            int firstMoneyColumn = table.title.endsWith("Trial Balance")
                ? Math.max(0, cells.size() - 2) : cells.size() - 1;
            for (int col = firstMoneyColumn; col < cells.size(); col++) {
                String amount = cells.get(col);
                if (amount == null || amount.isBlank()) continue;
                float amountWidth = Math.max(28f, font.getStringWidth(amount) * SIZE / 1000f);
                float end = MARGIN + (col + 1) * width - 4;
                float x = Math.max(MARGIN + col * width, end - amountWidth);
                stream.setLineWidth(0.7f);
                stream.moveTo(x, baseline);
                stream.lineTo(end, baseline);
                if (doubleRule) {
                    stream.moveTo(x, baseline - 3);
                    stream.lineTo(end, baseline - 3);
                }
                stream.stroke();
            }
        }
        private boolean isMoneyColumn(int column) {
            if (column < 0 || column >= table.headings.size()) return false;
            String heading = table.headings.get(column).trim().toLowerCase();
            return heading.equals("debit") || heading.equals("credit") || heading.equals("amount") || heading.equals("total");
        }
        private List<String> wrap(String value, float maxWidth) throws IOException {
            List<String> lines = new ArrayList<>();
            StringBuilder line = new StringBuilder();
            // Split by code point so supplementary characters are never cut into surrogate halves.
            for (int point : value.codePoints().toArray()) {
                String next = new String(Character.toChars(point));
                if (!line.isEmpty() && font.getStringWidth(line + next) * SIZE / 1000 > maxWidth) {
                    int space = line.lastIndexOf(" ");
                    if (space > 0) {
                        lines.add(line.substring(0, space));
                        String remainder = line.substring(space + 1);
                        line.setLength(0);
                        line.append(remainder);
                    } else {
                        lines.add(line.toString());
                        line.setLength(0);
                    }
                }
                if (!line.isEmpty() || !next.isBlank()) line.append(next);
            }
            lines.add(line.toString());
            return lines;
        }
        private void textRight(String text, float right, float baseline, float size) throws IOException {
            float width = font.getStringWidth(text) * size / 1000f;
            text(text, right - width, baseline, size);
        }
        private void textCentered(String text, float center, float baseline, float size) throws IOException {
            float width = font.getStringWidth(text) * size / 1000f;
            text(text, center - width / 2, baseline, size);
        }
        private void text(String text, float x, float baseline, float size) throws IOException {
            stream.beginText();
            stream.setFont(font, size);
            stream.newLineAtOffset(x, baseline);
            stream.showText(text);
            stream.endText();
        }
        @Override public void close() throws IOException { if (stream != null) stream.close(); }
    }
}
