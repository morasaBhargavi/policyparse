package com.policyparse;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Tiny CLI to write a sample policy PDF for manual smoke-testing. */
public class TestPdfGenerator {
    public static void main(String[] args) throws IOException {
        Path src = Path.of(args.length > 0 ? args[0] : "src/test/resources/sample-policy.pdf-source.txt");
        Path out = Path.of(args.length > 1 ? args[1] : "target/sample-policy.pdf");
        Files.createDirectories(out.getParent());

        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                float y = page.getMediaBox().getHeight() - 50;
                cs.beginText();
                cs.newLineAtOffset(50, y);
                cs.setLeading(14);
                for (String line : Files.readString(src).split("\\r?\\n")) {
                    cs.showText(line.replaceAll("[^\\x00-\\xFF]", "?"));
                    cs.newLine();
                }
                cs.endText();
            }
            doc.save(out.toFile());
        }
        System.out.println("wrote " + out.toAbsolutePath());
    }
}
