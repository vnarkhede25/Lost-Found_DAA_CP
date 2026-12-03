package com.lostfound.repository;

import com.lostfound.model.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Integer> {
    List<AuditLog> findByOrderByIdDesc();

    @Query("SELECT COALESCE(MAX(a.id), 0) FROM AuditLog a")
    int findMaxId();
}
