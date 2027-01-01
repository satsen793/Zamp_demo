package com.invoicedesk.extract;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

/** A PDF opened once: its text layer if it has one, and a way to render pages as images. */
public record PdfDocument(byte[] content, int pages, String text) {

    /** Fewer characters than this means a scan: a picture of an invoice with no text layer. */
    private static final int MIN_TEXT = 60;

    public static PdfDocument open(byte[] content, int maxPages) {
        if (content.length < 5 || content[0] != '%' || content[1] != 'P' || content[2] != 'D' || content[3] != 'F') {
            throw new UnreadableDocumentException("This file is not a PDF.");
        }
        try (PDDocument doc = Loader.loadPDF(content)) {
            int pages = doc.getNumberOfPages();
            if (pages == 0) throw new UnreadableDocumentException("This PDF has no pages.");
            if (pages > maxPages) {
                throw new UnreadableDocumentException("This PDF has " + pages + " pages; the limit is " + maxPages + ".");
            }
            var stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return new PdfDocument(content, pages, stripper.getText(doc).strip());
        } catch (IOException e) {
            throw new UnreadableDocumentException("This PDF is damaged or password protected.");
        }
    }

    public boolean scanned() {
        return text.length() < MIN_TEXT;
    }

    public List<byte[]> render(int dpi, String format, int limit) {
        try (PDDocument doc = Loader.loadPDF(content)) {
            var renderer = new PDFRenderer(doc);
            var images = new ArrayList<byte[]>();
            for (int i = 0; i < Math.min(limit, doc.getNumberOfPages()); i++) {
                BufferedImage image = renderer.renderImageWithDPI(i, dpi, ImageType.RGB);
                var out = new ByteArrayOutputStream();
                ImageIO.write(image, format, out);
                images.add(out.toByteArray());
            }
            return images;
        } catch (IOException e) {
            throw new UnreadableDocumentException("This PDF could not be rendered.");
        }
    }
}
