package com.vaultx.util;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

@Component
public class PdfTextExtractor {

    public String extractText(byte[] fileBytes, String contentType, String fileName) {
        boolean isPdf = "application/pdf".equalsIgnoreCase(contentType) || fileName.toLowerCase().endsWith(".pdf");
        if (!isPdf) {
            return "";
        }
        try (PDDocument document = Loader.loadPDF(fileBytes)) {
            return new PDFTextStripper().getText(document);
        } catch (Exception exception) {
            return "";
        }
    }
}
