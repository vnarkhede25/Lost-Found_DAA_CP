package com.lostfound.model;

import jakarta.persistence.*;

@Entity
@Table(
    name = "claims",
    indexes = {
        @Index(name = "idx_claims_item_id", columnList = "item_id"),
        @Index(name = "idx_claims_claimant_email", columnList = "claimant_email"),
        @Index(name = "idx_claims_status", columnList = "status")
    }
)
public class Claim {
    @Id
    @Column(nullable = false)
    private int id;

    @Column(name = "item_id", nullable = false)
    private int itemId;

    @Column(name = "matched_item_id")
    private Integer matchedItemId; // Optional related report (e.g. lost report linking to found item)

    @Column(name = "claimant_email", nullable = false, length = 190)
    private String claimantEmail;

    @Column(name = "claimant_name", length = 120)
    private String claimantName;

    @Column(name = "contact_phone", length = 40)
    private String contactPhone;

    @Column(name = "description_proof", columnDefinition = "TEXT")
    private String descriptionProof; // Secret identifying marks, serial numbers, wallpapers, contents

    @Column(name = "proof_photo_url", columnDefinition = "TEXT")
    private String proofPhotoUrl;

    @Column(nullable = false, length = 40)
    private String status; // PENDING, APPROVED, REJECTED, RETURNED_HANDED_OVER

    @Column(name = "admin_notes", columnDefinition = "TEXT")
    private String adminNotes; // Stated reason for approval or rejection

    @Column(name = "admin_email", length = 190)
    private String adminEmail;

    @Column(name = "created_at", length = 64)
    private String createdAt;

    @Column(name = "resolved_at", length = 64)
    private String resolvedAt;

    // Contact details shared upon approval
    @Column(name = "finder_name", length = 120)
    private String finderName;

    @Column(name = "finder_email", length = 190)
    private String finderEmail;

    @Column(name = "finder_phone", length = 40)
    private String finderPhone;

    @Column(name = "finder_verified", nullable = false)
    private boolean finderVerified = false;

    @Column(name = "finder_share_phone", nullable = false)
    private boolean finderSharePhone = false;

    @Column(name = "finder_share_email", nullable = false)
    private boolean finderShareEmail = false;

    @Column(name = "claimant_share_phone", nullable = false)
    private boolean claimantSharePhone = false;

    @Column(name = "claimant_share_email", nullable = false)
    private boolean claimantShareEmail = false;

    // Automated Ownership Verification (DAA LCS & Token Matching)
    @Column(name = "verification_score", nullable = false)
    private int verificationScore = 0; // 0 to 100 confidence %

    @Column(name = "auto_verification_result", length = 64)
    private String autoVerificationResult; // "HIGH_CONFIDENCE", "MODERATE_MATCH", "LOW_MATCH", "PHYSICAL_VERIFICATION_REQUIRED"

    @Column(name = "verification_details", columnDefinition = "TEXT")
    private String verificationDetails; // Explanatory breakdown of algorithm matching

    // Attached item snapshots for UI convenience
    @Transient
    private Item item;

    @Transient
    private Item matchedItem;

    public Claim() {
        this.status = "PENDING";
    }

    public Claim(int id, int itemId, Integer matchedItemId, String claimantEmail, String claimantName,
                 String contactPhone, String descriptionProof, String proofPhotoUrl, String createdAt) {
        this.id = id;
        this.itemId = itemId;
        this.matchedItemId = matchedItemId;
        this.claimantEmail = claimantEmail;
        this.claimantName = claimantName;
        this.contactPhone = contactPhone;
        this.descriptionProof = descriptionProof;
        this.proofPhotoUrl = proofPhotoUrl;
        this.status = "PENDING";
        this.createdAt = createdAt;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getItemId() { return itemId; }
    public void setItemId(int itemId) { this.itemId = itemId; }

    public Integer getMatchedItemId() { return matchedItemId; }
    public void setMatchedItemId(Integer matchedItemId) { this.matchedItemId = matchedItemId; }

    public String getClaimantEmail() { return claimantEmail; }
    public void setClaimantEmail(String claimantEmail) { this.claimantEmail = claimantEmail; }

    public String getClaimantName() { return claimantName; }
    public void setClaimantName(String claimantName) { this.claimantName = claimantName; }

    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }

    public String getDescriptionProof() { return descriptionProof; }
    public void setDescriptionProof(String descriptionProof) { this.descriptionProof = descriptionProof; }

    public String getProofPhotoUrl() { return proofPhotoUrl; }
    public void setProofPhotoUrl(String proofPhotoUrl) { this.proofPhotoUrl = proofPhotoUrl; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getAdminNotes() { return adminNotes; }
    public void setAdminNotes(String adminNotes) { this.adminNotes = adminNotes; }

    public String getAdminEmail() { return adminEmail; }
    public void setAdminEmail(String adminEmail) { this.adminEmail = adminEmail; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(String resolvedAt) { this.resolvedAt = resolvedAt; }

    public Item getItem() { return item; }
    public void setItem(Item item) { this.item = item; }

    public Item getMatchedItem() { return matchedItem; }
    public void setMatchedItem(Item matchedItem) { this.matchedItem = matchedItem; }

    public String getFinderName() { return finderName; }
    public void setFinderName(String finderName) { this.finderName = finderName; }

    public String getFinderEmail() { return finderEmail; }
    public void setFinderEmail(String finderEmail) { this.finderEmail = finderEmail; }

    public String getFinderPhone() { return finderPhone; }
    public void setFinderPhone(String finderPhone) { this.finderPhone = finderPhone; }

    public boolean isFinderVerified() { return finderVerified; }
    public void setFinderVerified(boolean finderVerified) { this.finderVerified = finderVerified; }

    public boolean isFinderSharePhone() { return finderSharePhone; }
    public void setFinderSharePhone(boolean finderSharePhone) { this.finderSharePhone = finderSharePhone; }

    public boolean isFinderShareEmail() { return finderShareEmail; }
    public void setFinderShareEmail(boolean finderShareEmail) { this.finderShareEmail = finderShareEmail; }

    public boolean isClaimantSharePhone() { return claimantSharePhone; }
    public void setClaimantSharePhone(boolean claimantSharePhone) { this.claimantSharePhone = claimantSharePhone; }

    public boolean isClaimantShareEmail() { return claimantShareEmail; }
    public void setClaimantShareEmail(boolean claimantShareEmail) { this.claimantShareEmail = claimantShareEmail; }

    public int getVerificationScore() { return verificationScore; }
    public void setVerificationScore(int verificationScore) { this.verificationScore = verificationScore; }

    public String getAutoVerificationResult() { return autoVerificationResult; }
    public void setAutoVerificationResult(String autoVerificationResult) { this.autoVerificationResult = autoVerificationResult; }

    public String getVerificationDetails() { return verificationDetails; }
    public void setVerificationDetails(String verificationDetails) { this.verificationDetails = verificationDetails; }
}
