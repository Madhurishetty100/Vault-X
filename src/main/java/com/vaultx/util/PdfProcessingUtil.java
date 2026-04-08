package com.vaultx.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.stereotype.Component;

@Component
public class PdfProcessingUtil {

    public byte[] mergePdfDocuments(List<byte[]> pdfDocuments) {
        try {
            PDFMergerUtility merger = new PDFMergerUtility();
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            merger.setDestinationStream(outputStream);
            for (byte[] pdfDocument : pdfDocuments) {
                merger.addSource(new RandomAccessReadBuffer(pdfDocument));
            }
            merger.mergeDocuments(IOUtils.createMemoryOnlyStreamCache());
            return outputStream.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to merge PDF documents", exception);
        }
    }

    public byte[] imageToPdf(byte[] imageBytes, String imageName) {
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            PDImageXObject image = PDImageXObject.createFromByteArray(document, imageBytes, imageName);
            PDPage page = new PDPage(new PDRectangle(image.getWidth(), image.getHeight()));
            document.addPage(page);
            try (var contentStream = new org.apache.pdfbox.pdmodel.PDPageContentStream(document, page)) {
                contentStream.drawImage(image, 0, 0, image.getWidth(), image.getHeight());
            }
            document.save(outputStream);
            return outputStream.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to convert image to PDF", exception);
        }
    }

    public boolean isPdf(byte[] bytes) {
        try (PDDocument ignored = Loader.loadPDF(bytes)) {
            return true;
        } catch (IOException exception) {
            return false;
        }
    }
}
