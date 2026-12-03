package com.lostfound.controller;

import com.lostfound.model.Claim;
import com.lostfound.security.AuthUtil;
import com.lostfound.service.ClaimService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/claims")
public class ClaimController {
    private final ClaimService claimService;

    public ClaimController(ClaimService claimService) {
        this.claimService = claimService;
    }

    @PostMapping
    public ResponseEntity<?> submitClaim(@RequestBody Claim claim, Authentication authentication) {
        String authEmail = AuthUtil.resolveEmail(authentication);
        if (authEmail != null) {
            claim.setClaimantEmail(authEmail);
        }
        try {
            Claim created = claimService.submitClaim(claim);
            return ResponseEntity.ok(created);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(409).body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "Failed to submit claim: " + e.getMessage()));
        }
    }

    @GetMapping("/my")
    public ResponseEntity<?> getUserClaims(@RequestParam(required = false) String email, Authentication authentication) {
        String authEmail = AuthUtil.resolveEmail(authentication);
        if (authEmail == null) {
            return ResponseEntity.status(401).body(Map.of("error", "Authentication required"));
        }
        String target = (AuthUtil.isAdmin(authentication) && email != null && !email.isBlank()) ? email : authEmail;
        return ResponseEntity.ok(claimService.getUserClaims(target));
    }

    @GetMapping
    public ResponseEntity<List<Claim>> getAllClaims(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String viewerEmail,
            Authentication authentication) {
        String authEmail = AuthUtil.resolveEmail(authentication);
        List<Claim> all = claimService.getAllClaims(status, authEmail);
        if (AuthUtil.isAdmin(authentication)) {
            return ResponseEntity.ok(all);
        }
        if (authEmail == null) {
            return ResponseEntity.ok(List.of());
        }
        List<Claim> visibleToUser = all.stream()
                .filter(c -> authEmail.equalsIgnoreCase(c.getClaimantEmail())
                        || (c.getItem() != null && authEmail.equalsIgnoreCase(c.getItem().getReporterEmail())))
                .collect(Collectors.toList());
        return ResponseEntity.ok(visibleToUser);
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getClaimById(@PathVariable int id,
                                          @RequestParam(required = false) String viewerEmail,
                                          Authentication authentication) {
        String authEmail = AuthUtil.resolveEmail(authentication);
        Claim claim = claimService.getClaimById(id, authEmail);
        if (claim == null) {
            return ResponseEntity.notFound().build();
        }
        boolean isOwnerOrFinder = authEmail != null && (authEmail.equalsIgnoreCase(claim.getClaimantEmail())
                || (claim.getItem() != null && authEmail.equalsIgnoreCase(claim.getItem().getReporterEmail())));
        if (!AuthUtil.isAdmin(authentication) && !isOwnerOrFinder) {
            return ResponseEntity.status(403).body(Map.of("error", "Access denied to this claim"));
        }
        return ResponseEntity.ok(claim);
    }

    @PostMapping("/{id}/review")
    public ResponseEntity<?> reviewClaim(@PathVariable int id,
                                         @RequestBody Map<String, String> payload,
                                         Authentication authentication) {
        String decision = payload.get("decision"); // APPROVED or REJECTED
        String adminNotes = payload.get("adminNotes");
        String authEmail = AuthUtil.resolveEmail(authentication);
        String adminEmail = authEmail != null ? authEmail : payload.getOrDefault("adminEmail", "security@university.edu");

        if (decision == null || adminNotes == null || adminNotes.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Decision ('APPROVED' or 'REJECTED') and recorded adminNotes reason are required."));
        }

        try {
            Claim reviewed = claimService.reviewClaim(id, decision, adminNotes, adminEmail);
            return ResponseEntity.ok(reviewed);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(409).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/{id}/handover")
    public ResponseEntity<?> confirmHandover(@PathVariable int id,
                                             @RequestBody Map<String, String> payload,
                                             Authentication authentication) {
        String handoverNotes = payload.get("handoverNotes");
        String authEmail = AuthUtil.resolveEmail(authentication);
        String adminEmail = authEmail != null ? authEmail : payload.getOrDefault("adminEmail", "security@university.edu");

        try {
            Claim completed = claimService.confirmHandover(id, handoverNotes, adminEmail);
            return ResponseEntity.ok(completed);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(409).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/{id}/verify-and-share")
    public ResponseEntity<?> verifyAndShareByFinder(@PathVariable int id,
                                                    @RequestBody Map<String, Object> payload,
                                                    Authentication authentication) {
        String authEmail = AuthUtil.resolveEmail(authentication);
        String finderEmail = authEmail != null ? authEmail : (String) payload.get("finderEmail");
        Boolean isCorrect = payload.get("isCorrect") != null ? (Boolean) payload.get("isCorrect") : true;
        Boolean sharePhone = payload.get("sharePhone") != null ? (Boolean) payload.get("sharePhone") : false;
        Boolean shareEmail = payload.get("shareEmail") != null ? (Boolean) payload.get("shareEmail") : false;
        String notes = (String) payload.get("notes");

        if (finderEmail == null || finderEmail.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Finder email is required"));
        }
        Claim existing = claimService.getClaimById(id, authEmail);
        if (existing != null && !AuthUtil.isAdmin(authentication)
                && existing.getItem() != null && existing.getItem().getReporterEmail() != null
                && !existing.getItem().getReporterEmail().equalsIgnoreCase(finderEmail.trim())) {
            return ResponseEntity.status(403).body(Map.of("error", "Only the item finder or an admin can verify this claim"));
        }
        try {
            Claim result = claimService.verifyAndShareByFinder(id, finderEmail.trim(), isCorrect, sharePhone, shareEmail, notes);
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/{id}/claimant-share-contact")
    public ResponseEntity<?> claimantShareContact(@PathVariable int id,
                                                  @RequestBody Map<String, Object> payload,
                                                  Authentication authentication) {
        String authEmail = AuthUtil.resolveEmail(authentication);
        String claimantEmail = authEmail != null ? authEmail : (String) payload.get("claimantEmail");
        Boolean shareContact = payload.get("shareContact") != null ? (Boolean) payload.get("shareContact") : true;
        Boolean sharePhone = payload.get("sharePhone") != null ? (Boolean) payload.get("sharePhone") : false;
        Boolean shareEmail = payload.get("shareEmail") != null ? (Boolean) payload.get("shareEmail") : false;

        if (claimantEmail == null || claimantEmail.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Claimant email is required"));
        }
        Claim existing = claimService.getClaimById(id, authEmail);
        if (existing != null && !AuthUtil.isAdmin(authentication)
                && !existing.getClaimantEmail().equalsIgnoreCase(claimantEmail.trim())) {
            return ResponseEntity.status(403).body(Map.of("error", "Only the claimant can update contact sharing"));
        }
        try {
            Claim result = claimService.claimantShareContact(id, claimantEmail.trim(), shareContact, sharePhone, shareEmail);
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/{id}/accept-peer")
    public ResponseEntity<?> acceptClaimByFinder(@PathVariable int id,
                                                 @RequestBody Map<String, String> payload,
                                                 Authentication authentication) {
        String authEmail = AuthUtil.resolveEmail(authentication);
        String finderEmail = authEmail != null ? authEmail : payload.get("finderEmail");
        String notes = payload.get("notes");
        if (finderEmail == null || finderEmail.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Finder email is required"));
        }
        Claim existing = claimService.getClaimById(id, authEmail);
        if (existing != null && !AuthUtil.isAdmin(authentication)
                && existing.getItem() != null && existing.getItem().getReporterEmail() != null
                && !existing.getItem().getReporterEmail().equalsIgnoreCase(finderEmail.trim())) {
            return ResponseEntity.status(403).body(Map.of("error", "Only the item finder or an admin can accept this claim"));
        }
        try {
            Claim accepted = claimService.acceptClaimByFinder(id, finderEmail.trim(), notes);
            return ResponseEntity.ok(accepted);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/{id}/confirm-received")
    public ResponseEntity<?> confirmReceivedByOwner(@PathVariable int id,
                                                    @RequestBody Map<String, String> payload,
                                                    Authentication authentication) {
        String authEmail = AuthUtil.resolveEmail(authentication);
        String ownerEmail = authEmail != null ? authEmail : payload.get("ownerEmail");
        if (ownerEmail == null || ownerEmail.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Owner email is required"));
        }
        Claim existing = claimService.getClaimById(id, authEmail);
        if (existing != null && !AuthUtil.isAdmin(authentication)
                && !existing.getClaimantEmail().equalsIgnoreCase(ownerEmail.trim())) {
            return ResponseEntity.status(403).body(Map.of("error", "Only the claimant owner can confirm receipt"));
        }
        try {
            Claim confirmed = claimService.confirmReceivedByOwner(id, ownerEmail.trim());
            return ResponseEntity.ok(confirmed);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }
}
