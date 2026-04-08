package com.vaultx.controller;

import com.vaultx.service.AdminService;
import com.vaultx.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;
    private final AuditService auditService;

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        model.addAttribute("users", adminService.getAllUsers());
        model.addAttribute("documents", adminService.getAllDocuments());
        model.addAttribute("logs", auditService.getRecentLogs());
        model.addAttribute("reports", adminService.getStorageReports());
        return "admin/dashboard";
    }
}
