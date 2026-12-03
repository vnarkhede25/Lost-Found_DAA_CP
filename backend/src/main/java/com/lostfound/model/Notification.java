package com.lostfound.model;

import jakarta.persistence.*;

@Entity
@Table(
    name = "notifications",
    indexes = {
        @Index(name = "idx_notifications_recipient", columnList = "recipient_email")
    }
)
public class Notification {
    @Id
    @Column(nullable = false)
    private int id;

    @Column(name = "recipient_email", nullable = false, length = 190)
    private String recipientEmail;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(name = "notif_type", length = 40)
    private String type; // MATCH_FOUND, CLAIM_REQUESTED, CLAIM_ACCEPTED, ITEM_RETURNED, INFO

    @Column(name = "created_at", length = 64)
    private String createdAt;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "claim_id")
    private Integer claimId;

    @Column(name = "item_id")
    private Integer itemId;

    @Column(name = "matched_item_id")
    private Integer matchedItemId;

    @Column(name = "contact_name", length = 120)
    private String contactName;

    @Column(name = "contact_email", length = 190)
    private String contactEmail;

    @Column(name = "contact_phone", length = 40)
    private String contactPhone;

    @Column(name = "action_url", length = 255)
    private String actionUrl;

    // Interactive verification & contact sharing fields
    @Column(name = "requires_action", nullable = false)
    private boolean requiresAction = false;

    @Column(name = "action_type", length = 40)
    private String actionType; // "VERIFY_CLAIM", "SHARE_CONTACT", "VIEW_MATCH"

    @Column(name = "proof_text", columnDefinition = "TEXT")
    private String proofText;

    @Column(name = "finder_share_phone", nullable = false)
    private boolean finderSharePhone = false;

    @Column(name = "finder_share_email", nullable = false)
    private boolean finderShareEmail = false;

    @Column(name = "claimant_share_phone", nullable = false)
    private boolean claimantSharePhone = false;

    @Column(name = "claimant_share_email", nullable = false)
    private boolean claimantShareEmail = false;

    public Notification() {
        this.read = false;
    }

    public Notification(int id, String recipientEmail, String title, String message, String type, String createdAt) {
        this.id = id;
        this.recipientEmail = recipientEmail;
        this.title = title;
        this.message = message;
        this.type = type;
        this.createdAt = createdAt;
        this.read = false;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getRecipientEmail() { return recipientEmail; }
    public void setRecipientEmail(String recipientEmail) { this.recipientEmail = recipientEmail; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public boolean isRead() { return read; }
    public void setRead(boolean read) { this.read = read; }

    public Integer getClaimId() { return claimId; }
    public void setClaimId(Integer claimId) { this.claimId = claimId; }

    public Integer getItemId() { return itemId; }
    public void setItemId(Integer itemId) { this.itemId = itemId; }

    public Integer getMatchedItemId() { return matchedItemId; }
    public void setMatchedItemId(Integer matchedItemId) { this.matchedItemId = matchedItemId; }

    public String getContactName() { return contactName; }
    public void setContactName(String contactName) { this.contactName = contactName; }

    public String getContactEmail() { return contactEmail; }
    public void setContactEmail(String contactEmail) { this.contactEmail = contactEmail; }

    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }

    public String getActionUrl() { return actionUrl; }
    public void setActionUrl(String actionUrl) { this.actionUrl = actionUrl; }

    public boolean isRequiresAction() { return requiresAction; }
    public void setRequiresAction(boolean requiresAction) { this.requiresAction = requiresAction; }

    public String getActionType() { return actionType; }
    public void setActionType(String actionType) { this.actionType = actionType; }

    public String getProofText() { return proofText; }
    public void setProofText(String proofText) { this.proofText = proofText; }

    public boolean isFinderSharePhone() { return finderSharePhone; }
    public void setFinderSharePhone(boolean finderSharePhone) { this.finderSharePhone = finderSharePhone; }

    public boolean isFinderShareEmail() { return finderShareEmail; }
    public void setFinderShareEmail(boolean finderShareEmail) { this.finderShareEmail = finderShareEmail; }

    public boolean isClaimantSharePhone() { return claimantSharePhone; }
    public void setClaimantSharePhone(boolean claimantSharePhone) { this.claimantSharePhone = claimantSharePhone; }

    public boolean isClaimantShareEmail() { return claimantShareEmail; }
    public void setClaimantShareEmail(boolean claimantShareEmail) { this.claimantShareEmail = claimantShareEmail; }
}
