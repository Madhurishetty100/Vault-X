package com.vaultx.controller;

import com.vaultx.entity.User;
import com.vaultx.security.CustomUserDetails;
import com.vaultx.service.DocumentService;
import com.vaultx.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
public class HomeController {

    private final UserService userService;
    private final DocumentService documentService;

    private boolean isAdmin(User user) {
        return user != null && com.vaultx.enums.Role.ROLE_ADMIN.equals(user.getRole());
    }

    @GetMapping("/")
    public String home(@AuthenticationPrincipal CustomUserDetails principal, Model model) {
        if (principal == null) {
            return "redirect:/login";
        }
        User user = userService.getById(principal.getId());
        if (isAdmin(user)) {
            return "redirect:/admin/dashboard";
        }
        model.addAttribute("user", user);
        model.addAttribute("documents", documentService.getMyDocuments(user));
        model.addAttribute("sharedDocuments", documentService.getSharedWithMe(user));
        model.addAttribute("recycleBin", documentService.getRecycleBin(user));
        return "document/dashboard";
    }
}
