package com.vaultx.service.impl;

import com.vaultx.entity.Document;
import com.vaultx.entity.StorageReport;
import com.vaultx.entity.User;
import com.vaultx.repository.DocumentRepository;
import com.vaultx.repository.StorageReportRepository;
import com.vaultx.repository.UserRepository;
import com.vaultx.service.AdminService;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AdminServiceImpl implements AdminService {

    private final UserRepository userRepository;
    private final DocumentRepository documentRepository;
    private final StorageReportRepository storageReportRepository;

    @Override
    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    @Override
    public List<Document> getAllDocuments() {
        return documentRepository.findAll();
    }

    @Override
    public List<StorageReport> getStorageReports() {
        refreshStorageReport();
        return storageReportRepository.findTop7ByOrderByReportDateDesc()
                .stream()
                .sorted((a, b) -> a.getReportDate().compareTo(b.getReportDate()))
                .toList();
    }

    @Override
    public void refreshStorageReport() {
        boolean exists = storageReportRepository.findTop7ByOrderByReportDateDesc()
                .stream()
                .anyMatch(report -> report.getReportDate().equals(LocalDate.now()));
        if (exists) {
            return;
        }
        StorageReport report = new StorageReport();
        report.setReportDate(LocalDate.now());
        report.setTotalDocuments((long) documentRepository.findAll().size());
        report.setTotalSizeBytes(documentRepository.findAll().stream().mapToLong(Document::getSizeInBytes).sum());
        report.setActiveUsers((long) userRepository.findAll().size());
        storageReportRepository.save(report);
    }
}
