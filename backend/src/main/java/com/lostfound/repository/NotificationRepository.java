package com.lostfound.repository;

import com.lostfound.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Integer> {
    List<Notification> findByRecipientEmailIgnoreCaseOrderByIdDesc(String recipientEmail);

    @Modifying
    @Transactional
    @Query("UPDATE Notification n SET n.read = true WHERE LOWER(n.recipientEmail) = LOWER(:email)")
    void markAllReadByEmail(@Param("email") String email);

    @Modifying
    @Transactional
    @Query("DELETE FROM Notification n WHERE LOWER(n.recipientEmail) = LOWER(:email)")
    void deleteByRecipientEmailIgnoreCase(@Param("email") String email);

    @Query("SELECT COALESCE(MAX(n.id), 0) FROM Notification n")
    int findMaxId();
}
