package com.lostfound.controller;

import com.lostfound.model.Match;
import com.lostfound.security.AuthUtil;
import com.lostfound.service.LostFoundService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/matches")
public class MatchController {
    private final LostFoundService service;

    public MatchController(LostFoundService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<Match>> getAllMatches(@RequestParam(required = false) String viewerEmail,
                                                     Authentication authentication) {
        String verifiedViewer = AuthUtil.resolveEmail(authentication);
        return ResponseEntity.ok(service.sanitizeMatchesForViewer(service.findMatches(), verifiedViewer));
    }

    @GetMapping("/user/{email}")
    public ResponseEntity<?> getUserMatches(@PathVariable String email, Authentication authentication) {
        String verifiedViewer = AuthUtil.resolveEmail(authentication);
        if (!AuthUtil.isAdmin(authentication) && (verifiedViewer == null || !verifiedViewer.equalsIgnoreCase(email))) {
            return ResponseEntity.status(403).body(Map.of("error", "Access denied"));
        }
        return ResponseEntity.ok(service.sanitizeMatchesForViewer(service.getMatchesForUser(email), verifiedViewer));
    }

    @PostMapping("/claim")
    public ResponseEntity<?> claimMatch(@RequestBody Map<String, Integer> payload) {
        Integer lostId = payload.get("lostItemId");
        Integer foundId = payload.get("foundItemId");

        if (lostId == null || foundId == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Both lostItemId and foundItemId required"));
        }

        service.updateItemStatus(lostId, "RESOLVED");
        service.updateItemStatus(foundId, "RESOLVED");

        return ResponseEntity.ok(Map.of(
            "success", true,
            "message", "Match claimed and both items marked as RESOLVED",
            "lostItemId", lostId,
            "foundItemId", foundId
        ));
    }
}
