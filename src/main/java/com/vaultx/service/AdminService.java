package com.vaultx.service;

import com.vaultx.entity.Document;
import com.vaultx.entity.StorageReport;
import com.vaultx.entity.User;
import java.util.List;

public interface AdminService {

    List<User> getAllUsers();

    List<Document> getAllDocuments();

    List<StorageReport> getStorageReports();

    void refreshStorageReport();
}
