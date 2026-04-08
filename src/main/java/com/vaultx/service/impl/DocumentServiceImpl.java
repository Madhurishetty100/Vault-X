package com.vaultx.service.impl;

import com.vaultx.dto.DocumentSearchResult;
import com.vaultx.dto.DocumentUpdateRequest;
import com.vaultx.dto.DocumentUploadRequest;
import com.vaultx.dto.MergePdfRequest;
import com.vaultx.dto.ShareDocumentRequest;
import com.vaultx.entity.Document;
import com.vaultx.entity.DocumentData;
import com.vaultx.entity.DocumentVersion;
import com.vaultx.entity.RecycleBin;
import com.vaultx.entity.SharedDocument;
import com.vaultx.entity.User;
import com.vaultx.repository.DocumentDataRepository;
import com.vaultx.repository.DocumentRepository;
import com.vaultx.repository.DocumentVersionRepository;
import com.vaultx.repository.RecycleBinRepository;
import com.vaultx.repository.SharedDocumentRepository;
import com.vaultx.repository.UserRepository;
import com.vaultx.service.AuditService;
import com.vaultx.service.DigitalSignatureService;
import com.vaultx.service.DocumentService;
import com.vaultx.util.AesEncryptionUtil;
import com.vaultx.util.HashUtil;
import com.vaultx.util.PdfTextExtractor;
import com.vaultx.util.PdfProcessingUtil;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class DocumentServiceImpl implements DocumentService {

    private final DocumentRepository documentRepository;
    private final DocumentDataRepository documentDataRepository;
    private final DocumentVersionRepository documentVersionRepository;
    private final SharedDocumentRepository sharedDocumentRepository;
    private final RecycleBinRepository recycleBinRepository;
    private final UserRepository userRepository;
    private final AesEncryptionUtil aesEncryptionUtil;
    private final PdfTextExtractor pdfTextExtractor;
    private final PdfProcessingUtil pdfProcessingUtil;
    private final HashUtil hashUtil;
    private final DigitalSignatureService digitalSignatureService;
    private final AuditService auditService;

    @Override
    @Transactional
    public Document upload(User user, MultipartFile file, DocumentUploadRequest request) {
        try {
            byte[] bytes = file.getBytes();
            Document document = storeDocument(user, bytes, file.getOriginalFilename(), file.getContentType(), request.getTitle(),
                    request.getCategory(), request.getCustomCategory(), request.getSignerName());
            auditService.log(user, "DOCUMENT_UPLOADED", "Uploaded " + document.getTitle(), null);
            return document;
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to upload document", exception);
        }
    }

    @Override
    @Transactional
    public Document updateVersion(Long documentId, User user, MultipartFile file) {
        try {
            Document document = getAccessibleDocument(documentId, user);
            byte[] bytes = file.getBytes();
            AesEncryptionUtil.EncryptionResult encryptionResult = aesEncryptionUtil.encrypt(bytes);
            DocumentData documentData = documentDataRepository.findByDocumentId(documentId)
                    .orElseThrow(() -> new IllegalArgumentException("Document data not found"));
            documentData.setEncryptedData(encryptionResult.getEncryptedData());
            documentData.setEncryptionIv(encryptionResult.getIv());
            documentData.setChecksum(hashUtil.sha256(bytes));

            int nextVersion = document.getCurrentVersion() + 1;
            document.setCurrentVersion(nextVersion);
            document.setSizeInBytes(file.getSize());
            document.setOriginalFileName(file.getOriginalFilename());
            document.setExtractedText(pdfTextExtractor.extractText(bytes, file.getContentType(), file.getOriginalFilename()));
            documentRepository.save(document);
            documentDataRepository.save(documentData);
            documentVersionRepository.save(buildVersion(document, nextVersion, file.getOriginalFilename(), file.getSize(), encryptionResult));
            digitalSignatureService.createSignature(document, bytes, document.getOwner().getFullName());
            auditService.log(user, "DOCUMENT_VERSIONED", "Updated version for " + document.getTitle(), null);
            return document;
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to update document version", exception);
        }
    }

    @Override
    @Transactional
    public Document updateMetadata(Long documentId, User user, DocumentUpdateRequest request) {
        Document document = getAccessibleDocument(documentId, user);
        document.setTitle(request.getTitle() == null || request.getTitle().isBlank() ? document.getOriginalFileName() : request.getTitle().trim());
        applyCategory(document, request.getCategory(), request.getCustomCategory());
        Document saved = documentRepository.save(document);
        auditService.log(user, "DOCUMENT_UPDATED", "Updated document details for " + saved.getTitle(), null);
        return saved;
    }

    @Override
    @Transactional
    public Document mergePdfDocuments(User user, MergePdfRequest request) {
        if (request.getDocumentIds() == null || request.getDocumentIds().size() < 2) {
            throw new IllegalArgumentException("Select at least two PDF documents to merge.");
        }
        List<Document> documents = request.getDocumentIds().stream()
                .distinct()
                .map(documentId -> {
                    Document document = getAccessibleDocument(documentId, user);
                    if (!document.getOwner().getId().equals(user.getId())) {
                        throw new IllegalArgumentException("You can only merge PDF files that you uploaded.");
                    }
                    if (!isPdfDocument(document)) {
                        throw new IllegalArgumentException("Only PDF documents can be merged.");
                    }
                    return document;
                })
                .toList();
        List<byte[]> pdfBytes = documents.stream()
                .map(this::loadDocumentBytes)
                .toList();
        byte[] mergedPdf = pdfProcessingUtil.mergePdfDocuments(pdfBytes);
        String title = request.getTitle() == null || request.getTitle().isBlank() ? "Merged PDF Document" : request.getTitle().trim();
        String fileName = title.replaceAll("[^a-zA-Z0-9-_ ]", "").trim().replace(' ', '_');
        if (fileName.isBlank()) {
            fileName = "merged_document";
        }
        Document mergedDocument = storeDocument(user, mergedPdf, fileName + ".pdf", "application/pdf", title,
                com.vaultx.enums.DocumentCategory.OTHER, "Merged PDFs", request.getSignerName());
        auditService.log(user, "DOCUMENT_MERGED", "Merged " + documents.size() + " PDF documents into " + mergedDocument.getTitle(), null);
        return mergedDocument;
    }

    @Override
    @Transactional
    public Document convertImageToPdf(Long documentId, User user, String title, String signerName) {
        Document sourceDocument = getAccessibleDocument(documentId, user);
        if (!sourceDocument.getOwner().getId().equals(user.getId())) {
            throw new IllegalArgumentException("You can only convert image files that you uploaded.");
        }
        if (!isImageDocument(sourceDocument)) {
            throw new IllegalArgumentException("Only image documents can be converted to PDF.");
        }
        byte[] pdfBytes = pdfProcessingUtil.imageToPdf(loadDocumentBytes(sourceDocument), sourceDocument.getOriginalFileName());
        String baseTitle = title == null || title.isBlank() ? sourceDocument.getTitle() + " PDF" : title.trim();
        String baseFileName = sourceDocument.getOriginalFileName();
        int dotIndex = baseFileName.lastIndexOf('.');
        if (dotIndex > 0) {
            baseFileName = baseFileName.substring(0, dotIndex);
        }
        Document convertedDocument = storeDocument(user, pdfBytes, baseFileName + ".pdf", "application/pdf", baseTitle,
                sourceDocument.getCategory(), sourceDocument.getCustomCategory(), signerName);
        auditService.log(user, "DOCUMENT_CONVERTED_TO_PDF", "Converted image to PDF: " + convertedDocument.getTitle(), null);
        return convertedDocument;
    }

    @Override
    public byte[] download(Long documentId, User user) {
        Document document = getAccessibleDocument(documentId, user);
        byte[] decrypted = loadDocumentBytes(document);
        digitalSignatureService.verifySignature(document, decrypted);
        auditService.log(user, "DOCUMENT_DOWNLOADED", "Downloaded " + document.getTitle(), null);
        return decrypted;
    }

    @Override
    public byte[] downloadByQrToken(String qrToken) {
        Document document = getByQrToken(qrToken);
        return loadDocumentBytes(document);
    }

    @Override
    public Document getAccessibleDocument(Long documentId, User user) {
        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("Document not found"));
        boolean owner = document.getOwner().getId().equals(user.getId());
        boolean shared = sharedDocumentRepository.findBySharedWithUserId(user.getId())
                .stream()
                .anyMatch(item -> item.getDocument().getId().equals(documentId));
        boolean admin = user.getRole().name().equals("ROLE_ADMIN");
        if (!owner && !shared && !admin) {
            throw new IllegalArgumentException("Access denied");
        }
        if (document.getQrToken() == null || document.getQrToken().isBlank()) {
            document.setQrToken(UUID.randomUUID().toString());
            document = documentRepository.save(document);
        }
        return document;
    }

    @Override
    public Document getByQrToken(String qrToken) {
        return documentRepository.findByQrTokenAndDeletedFalse(qrToken)
                .orElseThrow(() -> new IllegalArgumentException("Document not found"));
    }

    @Override
    public List<Document> getMyDocuments(User user) {
        return documentRepository.findByOwnerAndDeletedFalseOrderByUpdatedAtDesc(user);
    }

    @Override
    public List<Document> getMyDocuments(User user, String sortBy, String categoryFilter) {
        return applyDocumentFilters(documentRepository.findByOwnerAndDeletedFalseOrderByUpdatedAtDesc(user), sortBy, categoryFilter);
    }

    @Override
    public List<SharedDocument> getSharedWithMe(User user) {
        return sharedDocumentRepository.findBySharedWithUserId(user.getId());
    }

    @Override
    public List<DocumentSearchResult> searchDocuments(User user, String keyword) {
        return documentRepository.findByExtractedTextContainingIgnoreCaseAndDeletedFalse(keyword)
                .stream()
                .filter(doc -> doc.getOwner().getId().equals(user.getId()) || user.getRole().name().equals("ROLE_ADMIN"))
                .map(doc -> new DocumentSearchResult(doc.getId(), doc.getTitle(), doc.getCategory().name(), buildSnippet(doc.getExtractedText(), keyword)))
                .toList();
    }

    @Override
    @Transactional
    public void deleteDocument(Long documentId, User user) {
        Document document = getAccessibleDocument(documentId, user);
        document.setDeleted(true);
        documentRepository.save(document);

        RecycleBin recycleBin = recycleBinRepository.findByDocumentId(documentId).orElse(new RecycleBin());
        recycleBin.setDocument(document);
        recycleBin.setDeletedBy(user);
        recycleBin.setDeletedAt(LocalDateTime.now());
        recycleBin.setRestoreDeadline(LocalDateTime.now().plusDays(30));
        recycleBinRepository.save(recycleBin);
        auditService.log(user, "DOCUMENT_DELETED", "Moved to recycle bin: " + document.getTitle(), null);
    }

    @Override
    @Transactional
    public void restoreDocument(Long documentId, User user) {
        Document document = getAccessibleDocument(documentId, user);
        document.setDeleted(false);
        documentRepository.save(document);
        recycleBinRepository.findByDocumentId(documentId).ifPresent(recycleBinRepository::delete);
        auditService.log(user, "DOCUMENT_RESTORED", "Restored: " + document.getTitle(), null);
    }

    @Override
    public List<RecycleBin> getRecycleBin(User user) {
        return recycleBinRepository.findByDeletedByIdOrderByDeletedAtDesc(user.getId());
    }

    @Override
    @Transactional
    public SharedDocument shareDocument(Long documentId, User user, ShareDocumentRequest request) {
        Document document = getAccessibleDocument(documentId, user);
        User recipient = userRepository.findByEmail(request.getRecipientEmail().toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException("Recipient not found"));
        if (recipient.getId().equals(user.getId())) {
            throw new IllegalArgumentException("You cannot share a document with yourself");
        }
        SharedDocument sharedDocument = sharedDocumentRepository.findByDocumentIdAndSharedWithUserId(documentId, recipient.getId())
                .orElse(new SharedDocument());
        sharedDocument.setDocument(document);
        sharedDocument.setOwner(user);
        sharedDocument.setSharedWithUser(recipient);
        sharedDocument.setPermission(request.getPermission());
        auditService.log(user, "DOCUMENT_SHARED", "Shared " + document.getTitle() + " with " + recipient.getEmail(), null);
        return sharedDocumentRepository.save(sharedDocument);
    }

    @Override
    public List<DocumentVersion> getVersions(Long documentId, User user) {
        getAccessibleDocument(documentId, user);
        return documentVersionRepository.findByDocumentIdOrderByVersionNumberDesc(documentId);
    }

    @Override
    public List<String> getAvailableCategories(User user) {
        return documentRepository.findByOwnerAndDeletedFalseOrderByUpdatedAtDesc(user).stream()
                .map(this::displayCategory)
                .filter(category -> category != null && !category.isBlank())
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    private DocumentVersion buildVersion(Document document, int versionNumber, String fileName, long size,
                                         AesEncryptionUtil.EncryptionResult encryptionResult) {
        DocumentVersion version = new DocumentVersion();
        version.setDocument(document);
        version.setVersionNumber(versionNumber);
        version.setFileName(fileName);
        version.setEncryptedData(encryptionResult.getEncryptedData());
        version.setEncryptionIv(encryptionResult.getIv());
        version.setSizeInBytes(size);
        return version;
    }

    private String buildSnippet(String text, String keyword) {
        if (text == null || text.isBlank()) {
            return "No extracted preview available";
        }
        String normalized = text.replaceAll("\\s+", " ");
        int index = normalized.toLowerCase().indexOf(keyword.toLowerCase());
        if (index < 0) {
            return normalized.substring(0, Math.min(120, normalized.length()));
        }
        int start = Math.max(0, index - 40);
        int end = Math.min(normalized.length(), index + 80);
        return normalized.substring(start, end);
    }

    private byte[] loadDocumentBytes(Document document) {
        DocumentData data = documentDataRepository.findByDocumentId(document.getId())
                .orElseThrow(() -> new IllegalArgumentException("Document file not found"));
        return aesEncryptionUtil.decrypt(data.getEncryptedData(), data.getEncryptionIv());
    }

    private Document storeDocument(User user, byte[] bytes, String originalFileName, String contentType, String title,
                                   com.vaultx.enums.DocumentCategory category, String customCategory, String signerName) {
        AesEncryptionUtil.EncryptionResult encryptionResult = aesEncryptionUtil.encrypt(bytes);

        Document document = new Document();
        document.setOwner(user);
        document.setTitle(title == null || title.isBlank() ? originalFileName : title.trim());
        document.setOriginalFileName(originalFileName);
        document.setContentType(contentType);
        applyCategory(document, category, customCategory);
        document.setSizeInBytes((long) bytes.length);
        document.setQrToken(UUID.randomUUID().toString());
        document.setExtractedText(pdfTextExtractor.extractText(bytes, contentType, originalFileName));
        document = documentRepository.save(document);

        DocumentData documentData = new DocumentData();
        documentData.setDocument(document);
        documentData.setEncryptedData(encryptionResult.getEncryptedData());
        documentData.setEncryptionIv(encryptionResult.getIv());
        documentData.setChecksum(hashUtil.sha256(bytes));
        documentDataRepository.save(documentData);

        documentVersionRepository.save(buildVersion(document, 1, originalFileName, bytes.length, encryptionResult));
        digitalSignatureService.createSignature(document, bytes, signerName);
        return document;
    }

    private boolean isPdfDocument(Document document) {
        String contentType = document.getContentType() == null ? "" : document.getContentType().toLowerCase();
        return contentType.equals("application/pdf") || document.getOriginalFileName().toLowerCase().endsWith(".pdf");
    }

    private boolean isImageDocument(Document document) {
        String contentType = document.getContentType() == null ? "" : document.getContentType().toLowerCase();
        return contentType.startsWith("image/");
    }

    private void applyCategory(Document document, com.vaultx.enums.DocumentCategory category, String customCategory) {
        String normalizedCustomCategory = customCategory == null ? "" : customCategory.trim();
        if (!normalizedCustomCategory.isBlank()) {
            document.setCategory(com.vaultx.enums.DocumentCategory.OTHER);
            document.setCustomCategory(normalizedCustomCategory);
            return;
        }
        document.setCategory(category == null ? com.vaultx.enums.DocumentCategory.OTHER : category);
        document.setCustomCategory(null);
    }

    private List<Document> applyDocumentFilters(List<Document> documents, String sortBy, String categoryFilter) {
        return documents.stream()
                .filter(document -> matchesCategory(document, categoryFilter))
                .sorted(buildComparator(sortBy))
                .toList();
    }

    private boolean matchesCategory(Document document, String categoryFilter) {
        if (categoryFilter == null || categoryFilter.isBlank() || "ALL".equalsIgnoreCase(categoryFilter)) {
            return true;
        }
        return displayCategory(document).equalsIgnoreCase(categoryFilter.trim());
    }

    private Comparator<Document> buildComparator(String sortBy) {
        if ("dateAsc".equalsIgnoreCase(sortBy)) {
            return Comparator.comparing(Document::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()));
        }
        if ("categoryAsc".equalsIgnoreCase(sortBy)) {
            return Comparator.comparing(this::displayCategory, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(Document::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
        }
        if ("categoryDesc".equalsIgnoreCase(sortBy)) {
            return Comparator.comparing(this::displayCategory, String.CASE_INSENSITIVE_ORDER.reversed())
                    .thenComparing(Document::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
        }
        return Comparator.comparing(Document::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
    }

    private String displayCategory(Document document) {
        if (document.getCustomCategory() != null && !document.getCustomCategory().isBlank()) {
            return document.getCustomCategory();
        }
        return document.getCategory() == null ? "OTHER" : document.getCategory().name();
    }
}
