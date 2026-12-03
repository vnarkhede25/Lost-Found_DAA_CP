package com.lostfound.controller;

import com.lostfound.model.Notification;
import com.lostfound.security.AuthUtil;
import com.lostfound.service.StorageService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final StorageService storage;

    public NotificationController(StorageService storage) {
        this.storage = storage;
    }

    @GetMapping
    public ResponseEntity<?> getNotifications(@RequestParam(required = false) String email, Authentication authentication) {
        String authEmail = AuthUtil.resolveEmail(authentication);
        if (authEmail == null) {
            return ResponseEntity.status(401).body(Map.of("error", "Authentication required"));
        }
        String target = (AuthUtil.isAdmin(authentication) && email != null && !email.isBlank()) ? email : authEmail;
        return ResponseEntity.ok(storage.getNotificationsByEmail(target));
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<?> markAsRead(@PathVariable int id) {
        boolean ok = storage.markNotificationAsRead(id);
        return ResponseEntity.ok(Map.of("success", ok));
    }

    @PostMapping("/read-all")
    public ResponseEntity<?> markAllAsRead(@RequestParam(required = false) String email, Authentication authentication) {
        String authEmail = AuthUtil.resolveEmail(authentication);
        if (authEmail == null) {
            return ResponseEntity.status(401).body(Map.of("error", "Authentication required"));
        }
        String target = (AuthUtil.isAdmin(authentication) && email != null && !email.isBlank()) ? email : authEmail;
        storage.markAllNotificationsAsRead(target);
        return ResponseEntity.ok(Map.of("success", true));
    }

    @DeleteMapping
    public ResponseEntity<?> clearNotifications(@RequestParam(required = false) String email, Authentication authentication) {
        String authEmail = AuthUtil.resolveEmail(authentication);
        if (authEmail == null) {
            return ResponseEntity.status(401).body(Map.of("error", "Authentication required"));
        }
        String target = (AuthUtil.isAdmin(authentication) && email != null && !email.isBlank()) ? email : authEmail;
        storage.clearNotifications(target);
        return ResponseEntity.ok(Map.of("success", true));
    }
}
