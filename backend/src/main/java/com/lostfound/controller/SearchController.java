package com.lostfound.controller;

import com.lostfound.model.Item;
import com.lostfound.security.AuthUtil;
import com.lostfound.service.LostFoundService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/search")
public class SearchController {
    private final LostFoundService service;

    public SearchController(LostFoundService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<Item>> search(@RequestParam String q,
                                             @RequestParam(required = false) String viewerEmail,
                                             Authentication authentication) {
        String verifiedViewer = AuthUtil.resolveEmail(authentication);
        return ResponseEntity.ok(service.sanitizeItemsForViewer(service.searchItems(q), verifiedViewer));
    }

    @GetMapping("/suggestions")
    public ResponseEntity<List<String>> getSuggestions(@RequestParam String q) {
        return ResponseEntity.ok(service.getAutocompleteSuggestions(q));
    }
}
