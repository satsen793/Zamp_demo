package com.invoicedesk.extract;

import com.invoicedesk.config.AppProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Service;

/** Turns a scanned page into text with Tesseract, for when no AI model is available. */
@Service
public class OcrService {
    private final AppProperties.Ocr config;

    public OcrService(AppProperties properties) {
        this.config = properties.ocr();
    }

    public String read(PdfDocument pdf) {
        var text = new StringBuilder();
        for (byte[] page : pdf.render(300, "png", pdf.pages())) {
            text.append(readImage(page)).append('\n');
        }
        return text.toString().strip();
    }

    private String readImage(byte[] png) {
        Path image = null;
        Path output = null;
        try {
            image = Files.createTempFile("page", ".png");
            output = Files.createTempFile("page", ".txt");
            Files.write(image, png);
            var process = new ProcessBuilder(config.command(), image.toString(), "stdout", "--psm", "6")
                    .redirectOutput(output.toFile())
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            if (!process.waitFor(config.timeout().toSeconds(), TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new UnreadableDocumentException("Reading the scan took too long.");
            }
            if (process.exitValue() != 0) throw new UnreadableDocumentException("The scan could not be read.");
            return Files.readString(output, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UnreadableDocumentException("This is a scan, and no scan reader is installed on the server.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UnreadableDocumentException("Reading the scan was interrupted.");
        } finally {
            delete(image);
            delete(output);
        }
    }

    private static void delete(Path path) {
        try {
            if (path != null) Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // a leftover temp file is harmless
        }
    }
}
