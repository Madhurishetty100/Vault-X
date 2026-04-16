package com.vaultx.util;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.springframework.stereotype.Component;

@Component
public class WordProcessingUtil {

    private final PdfTextExtractor pdfTextExtractor;
    private final PdfProcessingUtil pdfProcessingUtil;

    public WordProcessingUtil(PdfTextExtractor pdfTextExtractor, PdfProcessingUtil pdfProcessingUtil) {
        this.pdfTextExtractor = pdfTextExtractor;
        this.pdfProcessingUtil = pdfProcessingUtil;
    }

    public byte[] docxToPdf(byte[] docxBytes, String sourceName) {
        String extractedText = extractDocxText(docxBytes);
        if (extractedText.isBlank()) {
            throw new IllegalArgumentException("No extractable text was found in this DOCX document.");
        }
        return pdfProcessingUtil.textToPdf(extractedText, sourceName);
    }

    public byte[] docToPdf(byte[] docBytes, String sourceName) {
        String extractedText = extractDocText(docBytes);
        if (extractedText.isBlank()) {
            throw new IllegalArgumentException("No extractable text was found in this DOC document.");
        }
        return pdfProcessingUtil.textToPdf(extractedText, sourceName);
    }

    public byte[] pdfToDocx(byte[] pdfBytes, String sourceName) {
        String extractedText = pdfTextExtractor.extractText(pdfBytes, "application/pdf", sourceName);
        if (extractedText == null || extractedText.isBlank()) {
            throw new IllegalArgumentException("No extractable text was found in this PDF.");
        }
        return textToDocx(extractedText);
    }

    public byte[] textToDocx(String text) {
        String safeText = text == null ? "" : text;
        try (XWPFDocument document = new XWPFDocument();
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            for (String paragraphText : safeText.split("\\R", -1)) {
                XWPFParagraph paragraph = document.createParagraph();
                if (!paragraphText.isBlank()) {
                    XWPFRun run = paragraph.createRun();
                    run.setText(paragraphText);
                }
            }
            document.write(outputStream);
            return outputStream.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to convert text to DOCX", exception);
        }
    }

    private String extractDocxText(byte[] docxBytes) {
        try (OPCPackage packageHandle = OPCPackage.open(new ByteArrayInputStream(docxBytes));
             XWPFDocument document = new XWPFDocument(packageHandle);
             XWPFWordExtractor extractor = new XWPFWordExtractor(document)) {
            String text = extractor.getText();
            return text == null ? "" : text.trim();
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to read DOCX document", exception);
        }
    }

    private String extractDocText(byte[] docBytes) {
        try (HWPFDocument document = new HWPFDocument(new ByteArrayInputStream(docBytes));
             WordExtractor extractor = new WordExtractor(document)) {
            String text = extractor.getText();
            return text == null ? "" : text.trim();
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to read DOC document", exception);
        }
    }
}
