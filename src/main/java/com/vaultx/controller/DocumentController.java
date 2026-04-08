package com.vaultx.controller;

import com.vaultx.dto.MergePdfRequest;
import com.vaultx.dto.DocumentUpdateRequest;
import com.vaultx.dto.DocumentUploadRequest;
import com.vaultx.dto.ShareDocumentRequest;
import com.vaultx.entity.Document;
import com.vaultx.entity.User;
import com.vaultx.security.CustomUserDetails;
import com.vaultx.service.DocumentService;
import com.vaultx.service.UserService;
import com.vaultx.util.QrCodeGenerator;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;
    private final UserService userService;
    private final QrCodeGenerator qrCodeGenerator;

    @Value("${vaultx.app.base-url:http://localhost:8080}")
    private String baseUrl;

    @GetMapping
    public String documentsPage(@AuthenticationPrincipal CustomUserDetails principal,
                                @RequestParam(value = "sortBy", defaultValue = "dateDesc") String sortBy,
                                @RequestParam(value = "category", defaultValue = "ALL") String category,
                                Model model) {
        User user = userService.getById(principal.getId());
        model.addAttribute("documents", documentService.getMyDocuments(user, sortBy, category));
        model.addAttribute("sharedDocuments", documentService.getSharedWithMe(user));
        model.addAttribute("recycleBin", documentService.getRecycleBin(user));
        model.addAttribute("documentUploadRequest", new DocumentUploadRequest());
        model.addAttribute("mergePdfRequest", new MergePdfRequest());
        model.addAttribute("categoryOptions", documentService.getAvailableCategories(user));
        model.addAttribute("selectedSort", sortBy);
        model.addAttribute("selectedCategory", category);
        model.addAttribute("shareDocumentRequest", new ShareDocumentRequest());
        return "document/list";
    }

    @PostMapping("/upload")
    public String upload(@AuthenticationPrincipal CustomUserDetails principal,
                         @RequestParam("file") MultipartFile file,
                         @ModelAttribute DocumentUploadRequest request,
                         RedirectAttributes redirectAttributes) {
        User user = userService.getById(principal.getId());
        documentService.upload(user, file, request);
        redirectAttributes.addFlashAttribute("successMessage", "Document uploaded securely.");
        return "redirect:/documents";
    }

    @GetMapping("/{id}/edit")
    public String editPage(@AuthenticationPrincipal CustomUserDetails principal,
                           @PathVariable Long id,
                           Model model) {
        User user = userService.getById(principal.getId());
        Document document = documentService.getAccessibleDocument(id, user);
        DocumentUpdateRequest request = new DocumentUpdateRequest();
        request.setTitle(document.getTitle());
        request.setCategory(document.getCategory());
        request.setCustomCategory(document.getCustomCategory());
        model.addAttribute("document", document);
        model.addAttribute("documentUpdateRequest", request);
        model.addAttribute("categoryOptions", documentService.getAvailableCategories(user));
        return "document/edit";
    }

    @PostMapping("/{id}/edit")
    public String updateMetadata(@AuthenticationPrincipal CustomUserDetails principal,
                                 @PathVariable Long id,
                                 @ModelAttribute DocumentUpdateRequest request,
                                 RedirectAttributes redirectAttributes) {
        User user = userService.getById(principal.getId());
        documentService.updateMetadata(id, user, request);
        redirectAttributes.addFlashAttribute("successMessage", "Document details updated.");
        return "redirect:/documents";
    }

    @PostMapping("/merge-pdf")
    public String mergePdfs(@AuthenticationPrincipal CustomUserDetails principal,
                            @ModelAttribute MergePdfRequest request,
                            RedirectAttributes redirectAttributes) {
        User user = userService.getById(principal.getId());
        documentService.mergePdfDocuments(user, request);
        redirectAttributes.addFlashAttribute("successMessage", "PDF documents merged successfully.");
        return "redirect:/documents";
    }

    @PostMapping("/{id}/convert-to-pdf")
    public String convertImageToPdf(@AuthenticationPrincipal CustomUserDetails principal,
                                    @PathVariable Long id,
                                    @RequestParam(value = "title", required = false) String title,
                                    @RequestParam(value = "signerName", required = false) String signerName,
                                    RedirectAttributes redirectAttributes) {
        User user = userService.getById(principal.getId());
        documentService.convertImageToPdf(id, user, title, signerName);
        redirectAttributes.addFlashAttribute("successMessage", "Image converted to PDF and saved in your vault.");
        return "redirect:/documents";
    }

    @PostMapping("/{id}/version")
    public String uploadVersion(@AuthenticationPrincipal CustomUserDetails principal,
                                @PathVariable Long id,
                                @RequestParam("file") MultipartFile file,
                                RedirectAttributes redirectAttributes) {
        User user = userService.getById(principal.getId());
        documentService.updateVersion(id, user, file);
        redirectAttributes.addFlashAttribute("successMessage", "New document version uploaded.");
        return "redirect:/documents";
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal CustomUserDetails principal,
                                           @PathVariable Long id) {
        User user = userService.getById(principal.getId());
        Document document = documentService.getAccessibleDocument(id, user);
        byte[] content = documentService.download(id, user);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + document.getOriginalFileName() + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(content);
    }

    @GetMapping("/{id}/view")
    public ResponseEntity<byte[]> view(@AuthenticationPrincipal CustomUserDetails principal,
                                       @PathVariable Long id) {
        User user = userService.getById(principal.getId());
        Document document = documentService.getAccessibleDocument(id, user);
        byte[] content = documentService.download(id, user);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + document.getOriginalFileName() + "\"")
                .contentType(resolveContentType(document))
                .body(content);
    }

    @GetMapping("/{id}/preview")
    public String preview(@AuthenticationPrincipal CustomUserDetails principal,
                          @PathVariable Long id,
                          Model model) {
        User user = userService.getById(principal.getId());
        Document document = documentService.getAccessibleDocument(id, user);
        String contentType = document.getContentType() == null ? "" : document.getContentType().toLowerCase();
        boolean previewable = contentType.startsWith("image/")
                || contentType.equals("application/pdf")
                || contentType.startsWith("text/");
        model.addAttribute("document", document);
        model.addAttribute("previewable", previewable);
        model.addAttribute("contentType", contentType);
        return "document/preview";
    }

    @GetMapping("/public/{qrToken}")
    public ResponseEntity<byte[]> publicDownload(@PathVariable String qrToken) {
        Document document = documentService.getByQrToken(qrToken);
        byte[] content = documentService.downloadByQrToken(qrToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + document.getOriginalFileName() + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(content);
    }

    @GetMapping("/public/{qrToken}/view")
    public ResponseEntity<byte[]> publicView(@PathVariable String qrToken) {
        Document document = documentService.getByQrToken(qrToken);
        byte[] content = documentService.downloadByQrToken(qrToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + document.getOriginalFileName() + "\"")
                .contentType(resolveContentType(document))
                .body(content);
    }

    @PostMapping("/{id}/delete")
    public String delete(@AuthenticationPrincipal CustomUserDetails principal,
                         @PathVariable Long id,
                         RedirectAttributes redirectAttributes) {
        User user = userService.getById(principal.getId());
        documentService.deleteDocument(id, user);
        redirectAttributes.addFlashAttribute("successMessage", "Document moved to recycle bin.");
        return "redirect:/documents";
    }

    @PostMapping("/{id}/restore")
    public String restore(@AuthenticationPrincipal CustomUserDetails principal,
                          @PathVariable Long id,
                          RedirectAttributes redirectAttributes) {
        User user = userService.getById(principal.getId());
        documentService.restoreDocument(id, user);
        redirectAttributes.addFlashAttribute("successMessage", "Document restored.");
        return "redirect:/documents";
    }

    @PostMapping("/{id}/share")
    public String share(@AuthenticationPrincipal CustomUserDetails principal,
                        @PathVariable Long id,
                        @RequestParam("recipientEmail") String recipientEmail,
                        @RequestParam(value = "permission", defaultValue = "VIEW") String permission,
                        RedirectAttributes redirectAttributes) {
        User user = userService.getById(principal.getId());
        try {
            ShareDocumentRequest request = new ShareDocumentRequest();
            request.setRecipientEmail(recipientEmail == null ? "" : recipientEmail.trim());
            request.setPermission(com.vaultx.enums.SharePermission.valueOf(permission));
            documentService.shareDocument(id, user, request);
            redirectAttributes.addFlashAttribute("successMessage", "Document shared successfully.");
        } catch (IllegalArgumentException exception) {
            redirectAttributes.addFlashAttribute("errorMessage", exception.getMessage());
        }
        return "redirect:/documents";
    }

    @GetMapping("/search")
    public String search(@AuthenticationPrincipal CustomUserDetails principal,
                         @RequestParam("keyword") String keyword,
                         Model model) {
        User user = userService.getById(principal.getId());
        model.addAttribute("results", documentService.searchDocuments(user, keyword));
        model.addAttribute("keyword", keyword);
        return "document/search";
    }

    @GetMapping("/{id}/qr")
    public void qr(@AuthenticationPrincipal CustomUserDetails principal,
                   @PathVariable Long id,
                   HttpServletResponse response) throws IOException {
        User user = userService.getById(principal.getId());
        Document document = documentService.getAccessibleDocument(id, user);
        byte[] png = qrCodeGenerator.generatePng(baseUrl + "/documents/public/" + document.getQrToken() + "/view");
        response.setContentType(MediaType.IMAGE_PNG_VALUE);
        response.getOutputStream().write(png);
    }

    private MediaType resolveContentType(Document document) {
        try {
            if (document.getContentType() != null && !document.getContentType().isBlank()) {
                return MediaType.parseMediaType(document.getContentType());
            }
        } catch (Exception ignored) {
        }
        return MediaTypeFactory.getMediaType(document.getOriginalFileName())
                .orElse(MediaType.APPLICATION_OCTET_STREAM);
    }
}
