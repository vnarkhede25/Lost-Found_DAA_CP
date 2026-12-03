package com.lostfound.controller;

import com.lostfound.model.User;
import com.lostfound.security.JwtService;
import com.lostfound.service.LostFoundService;
import com.lostfound.service.StorageService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final LostFoundService service;
    private final StorageService storage;
    private final JwtService jwtService;

    public AuthController(LostFoundService service, StorageService storage, JwtService jwtService) {
        this.service = service;
        this.storage = storage;
        this.jwtService = jwtService;
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody Map<String, String> payload) {
        String username = payload.get("username");
        String email = payload.get("email");
        String password = payload.get("password");

        if (username == null || username.trim().isEmpty()
                || email == null || email.trim().isEmpty()
                || password == null || password.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Username, email, and password required"));
        }
        if (password.length() < 6) {
            return ResponseEntity.badRequest().body(Map.of("error", "Password must be at least 6 characters long"));
        }

        boolean success = service.registerUser(username.trim(), email.trim(), password);
        if (!success) {
            return ResponseEntity.badRequest().body(Map.of("error", "Email already registered"));
        }

        User user = storage.getUserByEmail(email.trim());
        Map<String, Object> resp = new HashMap<>();
        resp.put("success", true);
        resp.put("token", jwtService.generateToken(user));
        resp.put("user", Map.of(
            "id", user.getId(),
            "username", user.getUsername(),
            "email", user.getEmail(),
            "role", user.getRole()
        ));
        return ResponseEntity.ok(resp);
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> payload) {
        String email = payload.get("email");
        String password = payload.get("password");

        if (email == null || email.trim().isEmpty() || password == null || password.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Email and password required"));
        }

        User user = service.loginUser(email.trim(), password);
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("error", "Invalid email or password"));
        }

        Map<String, Object> resp = new HashMap<>();
        resp.put("success", true);
        resp.put("token", jwtService.generateToken(user));
        resp.put("user", Map.of(
            "id", user.getId(),
            "username", user.getUsername(),
            "email", user.getEmail(),
            "role", user.getRole()
        ));
        return ResponseEntity.ok(resp);
    }
}
