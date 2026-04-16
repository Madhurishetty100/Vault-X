package com.vaultx.repository;

import com.vaultx.entity.AuditLog;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @EntityGraph(attributePaths = {"user"})
    List<AuditLog> findTop20ByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"user"})
    @Query("select a from AuditLog a order by a.createdAt desc")
    List<AuditLog> findAllWithUserOrderByCreatedAtDesc();
}
