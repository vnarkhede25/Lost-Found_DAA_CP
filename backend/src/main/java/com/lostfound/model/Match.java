package com.lostfound.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

@Entity
@Table(
    name = "matches",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_matches_lost_found", columnNames = {"lost_item_id", "found_item_id"})
    }
)
public class Match {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @JsonIgnore
    private Long id;

    @Column(name = "lost_item_id", nullable = false)
    private int lostItemId;

    @Column(name = "found_item_id", nullable = false)
    private int foundItemId;

    @Column(nullable = false)
    private double score;           // 0.0 to 1.0 (or percentage 0 to 100%)

    @Column(name = "match_reason", length = 512)
    private String matchReason;     // e.g. "95% title match + matching Electronics category + 2 days apart"

    @Column(name = "date_created", length = 64)
    private String dateCreated;

    @Column(length = 32)
    private String status;          // "POTENTIAL", "CONFIRMED", "REJECTED"

    @Transient
    private Item lostItem;

    @Transient
    private Item foundItem;

    public Match() {}

    public Match(int lostItemId, int foundItemId, double score, String dateCreated) {
        this.lostItemId = lostItemId;
        this.foundItemId = foundItemId;
        this.score = score;
        this.dateCreated = dateCreated;
        this.status = "POTENTIAL";
    }

    public int getLostItemId() { return lostItemId; }
    public void setLostItemId(int lostItemId) { this.lostItemId = lostItemId; }

    public int getFoundItemId() { return foundItemId; }
    public void setFoundItemId(int foundItemId) { this.foundItemId = foundItemId; }

    public double getScore() { return score; }
    public void setScore(double score) { this.score = score; }

    public String getMatchReason() { return matchReason; }
    public void setMatchReason(String matchReason) { this.matchReason = matchReason; }

    public String getDateCreated() { return dateCreated; }
    public void setDateCreated(String dateCreated) { this.dateCreated = dateCreated; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Item getLostItem() { return lostItem; }
    public void setLostItem(Item lostItem) { this.lostItem = lostItem; }

    public Item getFoundItem() { return foundItem; }
    public void setFoundItem(Item foundItem) { this.foundItem = foundItem; }
}
