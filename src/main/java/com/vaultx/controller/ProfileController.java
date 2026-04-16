package com.vaultx.controller;

import com.vaultx.entity.User;
import com.vaultx.security.CustomUserDetails;
import com.vaultx.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
public class ProfileController {

    private final UserService userService;

    @GetMapping("/profile")
    public String profilePage(@AuthenticationPrincipal CustomUserDetails principal,
                              @RequestParam(value = "picture", required = false) String picture,
                              Model model) {
        User user = currentUser(principal);
        model.addAttribute("profileUser", user);
        if ("success".equalsIgnoreCase(picture)) {
            model.addAttribute("successMessage", "Profile picture updated successfully.");
        }
        return "document/profile";
    }

    @PostMapping("/profile/name")
    public String updateProfileName(@AuthenticationPrincipal CustomUserDetails principal,
                                    @RequestParam("fullName") String fullName,
                                    RedirectAttributes redirectAttributes) {
        User user = currentUser(principal);
        try {
            userService.updateProfile(user.getId(), fullName, null);
            redirectAttributes.addFlashAttribute("successMessage", "Name updated successfully.");
        } catch (IllegalArgumentException exception) {
            redirectAttributes.addFlashAttribute("errorMessage", exception.getMessage());
        }
        return "redirect:/profile";
    }

    private User currentUser(CustomUserDetails principal) {
        if (principal == null) {
            throw new IllegalArgumentException("Please sign in first.");
        }
        return userService.getById(principal.getId());
    }
}
