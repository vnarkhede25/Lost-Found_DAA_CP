package com.lostfound.service;

import com.lostfound.daa.LcsDynamicProgramming;
import com.lostfound.model.Claim;
import com.lostfound.model.Item;
import com.lostfound.model.Notification;
import com.lostfound.model.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ClaimService {
    private final StorageService storage;
    private final LostFoundService lostFoundService;

    public ClaimService(StorageService storage, LostFoundService lostFoundService) {
        this.storage = storage;
        this.lostFoundService = lostFoundService;
    }

    @Transactional
    public synchronized Claim submitClaim(Claim claim) {
        if (claim == null || claim.getItemId() <= 0 || claim.getClaimantEmail() == null) {
            throw new IllegalArgumentException("Invalid claim: Item ID and claimant email required");
        }

        Item item = storage.getItemById(claim.getItemId());
        if (item == null) {
            throw new IllegalArgumentException("Item with ID " + claim.getItemId() + " not found");
        }
        if ("RETURNED".equalsIgnoreCase(item.getStatus()) || "CLOSED".equalsIgnoreCase(item.getStatus())) {
            throw new IllegalStateException("Cannot claim an item that has already been returned or closed");
        }

        // A user cannot claim an item that they reported as FOUND
        if ("FOUND".equalsIgnoreCase(item.getType()) && item.getReporterEmail() != null
                && item.getReporterEmail().equalsIgnoreCase(claim.getClaimantEmail())) {
            throw new IllegalStateException("You cannot claim an item that you reported finding.");
        }

        // Check for existing pending claim by the same user for this item to prevent duplicates
        List<Claim> existing = storage.getClaimsByEmail(claim.getClaimantEmail());
        for (Claim c : existing) {
            if (c.getItemId() == claim.getItemId() && "PENDING".equalsIgnoreCase(c.getStatus())) {
                throw new IllegalStateException("You already have a pending claim under review for this item");
            }
        }

        int claimId = storage.getNextClaimId();
        claim.setId(claimId);
        claim.setStatus("PENDING");
        claim.setCreatedAt(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        claim.setItem(item);

        if (claim.getMatchedItemId() != null && claim.getMatchedItemId() > 0) {
            Item matched = storage.getItemById(claim.getMatchedItemId());
            claim.setMatchedItem(matched);
        } else {
            // Auto-detect if claimant already reported a matching LOST item
            for (Item candidate : storage.getAllItems()) {
                if ("LOST".equalsIgnoreCase(candidate.getType()) && candidate.getReporterEmail() != null
                        && candidate.getReporterEmail().equalsIgnoreCase(claim.getClaimantEmail())) {
                    boolean sameName = candidate.getName() != null && item.getName() != null &&
                            (candidate.getName().toLowerCase().contains(item.getName().toLowerCase()) ||
                             item.getName().toLowerCase().contains(candidate.getName().toLowerCase()));
                    if (sameName || lostFoundService.calculateMatchScore(candidate, item) >= 0.45) {
                        claim.setMatchedItemId(candidate.getId());
                        claim.setMatchedItem(candidate);
                        break;
                    }
                }
            }
        }

        // Run automated ownership verification using DAA dynamic programming (LCS & Token Matching)
        computeOwnershipVerification(claim, item);

        storage.addClaim(claim);

        // Update item status to indicate pending ownership verification
        item.setStatus("CLAIM_PENDING");
        storage.addItem(item);
        storage.recordAudit(claim.getClaimantEmail(), "CLAIM_SUBMITTED", "CLAIM", claimId,
                "Submitted claim with proof details for Item #" + item.getId() + " (" + item.getName() + ")" +
                " - Auto Verification: " + claim.getAutoVerificationResult() + " (" + claim.getVerificationScore() + "%)");

        // Notify the person who reported the found item
        if (item.getReporterEmail() != null && !item.getReporterEmail().equalsIgnoreCase(claim.getClaimantEmail())) {
            String claimantDisplayName = claim.getClaimantName() != null && !claim.getClaimantName().isEmpty() 
                    ? claim.getClaimantName() : claim.getClaimantEmail().split("@")[0];
            
            String scoreNote = "";
            if ("HIGH_CONFIDENCE".equalsIgnoreCase(claim.getAutoVerificationResult())) {
                scoreNote = " [✨ High Match: " + claim.getVerificationScore() + "%]";
            } else if ("MODERATE_MATCH".equalsIgnoreCase(claim.getAutoVerificationResult())) {
                scoreNote = " [⚡ Match: " + claim.getVerificationScore() + "%]";
            } else if ("PHYSICAL_VERIFICATION_REQUIRED".equalsIgnoreCase(claim.getAutoVerificationResult())) {
                scoreNote = " [🤝 Physical Check]";
            }

            Notification notif = new Notification(
                    storage.getNextNotificationId(),
                    item.getReporterEmail(),
                    "Claim Verification" + scoreNote + ": Verify ownership",
                    claimantDisplayName + " submitted an ownership claim for your found item '" + item.getName() + "'." +
                    ("HIGH_CONFIDENCE".equalsIgnoreCase(claim.getAutoVerificationResult()) 
                        ? " The answers strongly match your secret verification details (" + claim.getVerificationScore() + "% confidence)." 
                        : " Please review the submitted answers to confirm ownership."),
                    "CLAIM_REQUESTED",
                    LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
            );
            notif.setClaimId(claimId);
            notif.setItemId(item.getId());
            notif.setContactName(claimantDisplayName);
            notif.setContactEmail(claim.getClaimantEmail());
            notif.setContactPhone(claim.getContactPhone());
            notif.setRequiresAction(true);
            notif.setActionType("VERIFY_CLAIM");
            notif.setProofText(claim.getDescriptionProof());
            storage.addNotification(notif);
        }

        return claim;
    }

    private void computeOwnershipVerification(Claim claim, Item item) {
        String mode = item.getVerificationMode();
        String secretDetails = item.getPrivateVerificationDetails();
        String proof = claim.getDescriptionProof();

        if ("PHYSICAL_INSPECTION".equalsIgnoreCase(mode)) {
            claim.setVerificationScore(0);
            claim.setAutoVerificationResult("PHYSICAL_VERIFICATION_REQUIRED");
            claim.setVerificationDetails("Physical Handover Item: Claimant answered location & identifying questions; requires in-person physical inspection at security office or handover.");
            return;
        }

        if (secretDetails != null && !secretDetails.trim().isEmpty() && proof != null && !proof.trim().isEmpty()) {
            double lcsRatio = LcsDynamicProgramming.computeTokenLcsSimilarity(secretDetails, proof);
            List<String> secretTokens = LcsDynamicProgramming.tokenize(secretDetails);
            List<String> proofTokens = LcsDynamicProgramming.tokenize(proof);
            Set<String> proofTokenSet = new HashSet<>(proofTokens);

            int matchedCount = 0;
            for (String st : secretTokens) {
                if (proofTokenSet.contains(st)) {
                    matchedCount++;
                }
            }
            double tokenRecall = secretTokens.isEmpty() ? 0.0 : ((double) matchedCount / (double) secretTokens.size());
            // Weighted confidence: high token recall indicates key secret answers were matched
            double combinedRatio = Math.max(lcsRatio, (tokenRecall * 0.75) + (lcsRatio * 0.25));
            int score = (int) Math.min(99, Math.max(5, Math.round(combinedRatio * 100)));
            claim.setVerificationScore(score);

            if (score >= 65 || tokenRecall >= 0.6) {
                if (score < 75) score = 75;
                claim.setVerificationScore(score);
                claim.setAutoVerificationResult("HIGH_CONFIDENCE");
                claim.setVerificationDetails("High Confidence (" + score + "% Match): Strong keyword correlation with founder's private secret challenge answers.");
            } else if (score >= 30 || tokenRecall >= 0.3) {
                claim.setAutoVerificationResult("MODERATE_MATCH");
                claim.setVerificationDetails("Moderate Match (" + score + "% Match): Partial correlation with secret challenge answers. Founder review advised.");
            } else {
                claim.setAutoVerificationResult("LOW_MATCH");
                claim.setVerificationDetails("Low Match (" + score + "% Match): Answers do not match founder's secret verification details.");
            }
        } else if (proof != null && !proof.trim().isEmpty() && item.getDescription() != null && !item.getDescription().trim().isEmpty()) {
            // Fallback: compare with item description & name or linked report
            double sim = LcsDynamicProgramming.computeTokenLcsSimilarity(item.getDescription(), proof);
            int score = (int) Math.min(90, Math.max(10, Math.round(sim * 100)));
            claim.setVerificationScore(score);
            if (score >= 50) {
                claim.setAutoVerificationResult("MODERATE_MATCH");
                claim.setVerificationDetails("Algorithmic Match (" + score + "%): Correlated with reported item details.");
            } else {
                claim.setAutoVerificationResult("PHYSICAL_VERIFICATION_REQUIRED");
                claim.setVerificationDetails("In-person physical verification recommended at handover.");
            }
        } else {
            claim.setVerificationScore(0);
            claim.setAutoVerificationResult("PHYSICAL_VERIFICATION_REQUIRED");
            claim.setVerificationDetails("In-person physical verification recommended at handover.");
        }

        // Cross-verify with claimant's linked prior lost report if available (Point 6)
        Item matchedLost = claim.getMatchedItem();
        if (matchedLost != null) {
            String lostSecrets = matchedLost.getPrivateVerificationDetails();
            if (lostSecrets != null && !lostSecrets.trim().isEmpty()) {
                String targetToCompare = (secretDetails != null && !secretDetails.trim().isEmpty()) 
                        ? secretDetails : item.getDescription();
                if (targetToCompare != null && !targetToCompare.trim().isEmpty()) {
                    double lostMatchSim = LcsDynamicProgramming.computeTokenLcsSimilarity(lostSecrets, targetToCompare);
                    int lostScore = (int) Math.round(lostMatchSim * 100);
                    if (lostScore > claim.getVerificationScore()) {
                        int finalScore = Math.min(98, Math.max(lostScore, 75));
                        claim.setVerificationScore(finalScore);
                        claim.setAutoVerificationResult("HIGH_CONFIDENCE");
                        claim.setVerificationDetails("High Confidence (" + finalScore + "% Match): Prior lost report private details directly correlate with found item records.");
                    }
                }
            }
        }
    }

    public List<Claim> getUserClaims(String email) {
        List<Claim> list = storage.getClaimsByEmail(email);
        List<Claim> sanitized = new ArrayList<>(list.size());
        for (Claim c : list) {
            populateItemSnapshots(c);
            sanitized.add(sanitizeClaimForViewer(c, email));
        }
        return sanitized;
    }

    public List<Claim> getAllClaims(String statusFilter) {
        return getAllClaims(statusFilter, null);
    }

    public List<Claim> getAllClaims(String statusFilter, String viewerEmail) {
        List<Claim> list = storage.getAllClaims();
        if (statusFilter != null && !statusFilter.isEmpty() && !"ALL".equalsIgnoreCase(statusFilter)) {
            list = list.stream()
                    .filter(c -> statusFilter.equalsIgnoreCase(c.getStatus()))
                    .collect(Collectors.toList());
        }
        List<Claim> sanitized = new ArrayList<>(list.size());
        for (Claim c : list) {
            populateItemSnapshots(c);
            sanitized.add(sanitizeClaimForViewer(c, viewerEmail));
        }
        return sanitized;
    }

    public Claim getClaimById(int id) {
        return getClaimById(id, null);
    }

    public Claim getClaimById(int id, String viewerEmail) {
        Claim claim = storage.getClaimById(id);
        if (claim != null) {
            populateItemSnapshots(claim);
            return sanitizeClaimForViewer(claim, viewerEmail);
        }
        return null;
    }

    private Claim sanitizeClaimForViewer(Claim src, String viewerEmail) {
        Claim copy = new Claim(src.getId(), src.getItemId(), src.getMatchedItemId(), src.getClaimantEmail(),
                src.getClaimantName(), src.getContactPhone(), src.getDescriptionProof(), src.getProofPhotoUrl(), src.getCreatedAt());
        copy.setStatus(src.getStatus());
        copy.setAdminNotes(src.getAdminNotes());
        copy.setAdminEmail(src.getAdminEmail());
        copy.setResolvedAt(src.getResolvedAt());
        copy.setFinderName(src.getFinderName());
        copy.setFinderEmail(src.getFinderEmail());
        copy.setFinderPhone(src.getFinderPhone());
        copy.setFinderVerified(src.isFinderVerified());
        copy.setFinderSharePhone(src.isFinderSharePhone());
        copy.setFinderShareEmail(src.isFinderShareEmail());
        copy.setClaimantSharePhone(src.isClaimantSharePhone());
        copy.setClaimantShareEmail(src.isClaimantShareEmail());
        copy.setVerificationScore(src.getVerificationScore());
        copy.setAutoVerificationResult(src.getAutoVerificationResult());
        copy.setVerificationDetails(src.getVerificationDetails());
        copy.setItem(lostFoundService.sanitizeItemForViewer(src.getItem(), viewerEmail));
        copy.setMatchedItem(lostFoundService.sanitizeItemForViewer(src.getMatchedItem(), viewerEmail));
        return copy;
    }

    @Transactional
    public synchronized Claim reviewClaim(int claimId, String decision, String adminNotes, String adminEmail) {
        Claim claim = storage.getClaimById(claimId);
        if (claim == null) {
            throw new IllegalArgumentException("Claim #" + claimId + " not found");
        }
        if ("RETURNED_HANDED_OVER".equalsIgnoreCase(claim.getStatus())) {
            throw new IllegalStateException("Cannot alter a claim that has already been handed over");
        }

        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        claim.setResolvedAt(now);
        claim.setAdminEmail(adminEmail);
        claim.setAdminNotes(adminNotes != null ? adminNotes.trim() : "Reviewed by admin");

        Item item = storage.getItemById(claim.getItemId());

        if ("APPROVED".equalsIgnoreCase(decision)) {
            claim.setStatus("APPROVED");
            if (item != null) {
                item.setStatus("CLAIM_PENDING"); // Awaiting physical pickup/handover
                storage.addItem(item);
            }
            storage.addClaim(claim);
            storage.recordAudit(adminEmail, "CLAIM_APPROVED", "CLAIM", claimId,
                    "Approved claim #" + claimId + ". Reason: " + claim.getAdminNotes());
        } else if ("REJECTED".equalsIgnoreCase(decision)) {
            claim.setStatus("REJECTED");
            // Check if there are other pending claims for this item
            boolean otherPending = storage.getAllClaims().stream()
                    .anyMatch(c -> c.getId() != claimId && c.getItemId() == claim.getItemId() && "PENDING".equalsIgnoreCase(c.getStatus()));
            if (item != null && !otherPending && !"RETURNED".equalsIgnoreCase(item.getStatus())) {
                item.setStatus("OPEN");
                storage.addItem(item);
            }
            storage.addClaim(claim);
            storage.recordAudit(adminEmail, "CLAIM_REJECTED", "CLAIM", claimId,
                    "Rejected claim #" + claimId + ". Reason: " + claim.getAdminNotes());
        } else {
            throw new IllegalArgumentException("Decision must be either 'APPROVED' or 'REJECTED'");
        }

        populateItemSnapshots(claim);
        return claim;
    }

    @Transactional
    public synchronized Claim confirmHandover(int claimId, String handoverNotes, String adminEmail) {
        Claim claim = storage.getClaimById(claimId);
        if (claim == null) {
            throw new IllegalArgumentException("Claim #" + claimId + " not found");
        }
        if (!"APPROVED".equalsIgnoreCase(claim.getStatus()) && !"PENDING".equalsIgnoreCase(claim.getStatus())) {
            throw new IllegalStateException("Only approved or verified claims can proceed to physical handover");
        }

        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        claim.setStatus("RETURNED_HANDED_OVER");
        claim.setResolvedAt(now);
        claim.setAdminEmail(adminEmail);
        if (handoverNotes != null && !handoverNotes.trim().isEmpty()) {
            claim.setAdminNotes((claim.getAdminNotes() != null ? claim.getAdminNotes() + " | " : "") + handoverNotes);
        }
        storage.addClaim(claim);

        // Close the claimed item
        Item item = storage.getItemById(claim.getItemId());
        if (item != null) {
            item.setStatus("RETURNED");
            storage.addItem(item);
            removeAssociatedLostEntry(claim, item, adminEmail);
        }

        storage.recordAudit(adminEmail, "ITEM_HANDED_OVER", "CLAIM", claimId,
                "Physical handover confirmed for Claim #" + claimId + ". Item marked RETURNED.");

        // Refresh match suggestions so completed returns are excluded
        lostFoundService.findMatches();

        populateItemSnapshots(claim);
        return claim;
    }

    @Transactional
    public synchronized Claim acceptClaimByFinder(int claimId, String finderEmail, String notes) {
        return verifyAndShareByFinder(claimId, finderEmail, true, true, true, notes);
    }

    @Transactional
    public synchronized Claim verifyAndShareByFinder(int claimId, String finderEmail, boolean isCorrect,
                                                     boolean sharePhone, boolean shareEmail, String notes) {
        Claim claim = storage.getClaimById(claimId);
        if (claim == null) {
            throw new IllegalArgumentException("Claim #" + claimId + " not found");
        }
        Item item = storage.getItemById(claim.getItemId());
        if (item == null) {
            throw new IllegalArgumentException("Associated item not found");
        }

        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        claim.setResolvedAt(now);

        if (!isCorrect) {
            claim.setStatus("REJECTED");
            claim.setFinderVerified(false);
            claim.setAdminNotes(notes != null && !notes.trim().isEmpty() ? notes.trim() : "Rejected by finder: Proof does not match.");
            storage.addClaim(claim);

            // Check if there are other pending claims
            boolean otherPending = storage.getAllClaims().stream()
                    .anyMatch(c -> c.getId() != claimId && c.getItemId() == claim.getItemId() && "PENDING".equalsIgnoreCase(c.getStatus()));
            if (!otherPending && !"RETURNED".equalsIgnoreCase(item.getStatus())) {
                item.setStatus("OPEN");
                storage.addItem(item);
            }

            // Notify Claimant of rejection
            Notification claimantNotif = new Notification(
                    storage.getNextNotificationId(),
                    claim.getClaimantEmail(),
                    "Claim Rejected by Finder",
                    "The finder reviewed the proof submitted for '" + item.getName() + "' and indicated that it is not correct.",
                    "CLAIM_REJECTED",
                    now
            );
            claimantNotif.setClaimId(claimId);
            claimantNotif.setItemId(item.getId());
            storage.addNotification(claimantNotif);

            // Notify Finder of completion
            Notification finderNotif = new Notification(
                    storage.getNextNotificationId(),
                    finderEmail,
                    "Claim Marked as Incorrect",
                    "You rejected the claim for '" + item.getName() + "'.",
                    "INFO",
                    now
            );
            finderNotif.setClaimId(claimId);
            finderNotif.setItemId(item.getId());
            storage.addNotification(finderNotif);

            storage.recordAudit(finderEmail, "CLAIM_REJECTED_BY_FINDER", "CLAIM", claimId,
                    "Finder marked claim #" + claimId + " as incorrect.");
            populateItemSnapshots(claim);
            return claim;
        }

        // Finder verified claim is correct!
        User finderUser = storage.getUserByEmail(finderEmail);
        String finderName = finderUser != null && finderUser.getUsername() != null 
                ? finderUser.getUsername() : (item.getReporterName() != null ? item.getReporterName() : finderEmail.split("@")[0]);
        String finderPhone = item.getContactPhone() != null ? item.getContactPhone() : "";

        claim.setStatus("APPROVED");
        claim.setFinderVerified(true);
        claim.setFinderEmail(finderEmail);
        claim.setFinderName(finderName);
        claim.setFinderPhone(finderPhone);
        claim.setFinderSharePhone(sharePhone);
        claim.setFinderShareEmail(shareEmail);
        claim.setAdminNotes(notes != null && !notes.trim().isEmpty() ? notes.trim() : "Verified correct by finder. Contacts ready.");
        storage.addClaim(claim);

        item.setStatus("CLAIM_PENDING");
        storage.addItem(item);

        // 1. Send notification to Claimant prompting for their contact sharing preference
        Notification claimantNotif = new Notification(
                storage.getNextNotificationId(),
                claim.getClaimantEmail(),
                "Claim Verified! Share Your Contact Details?",
                finderName + " confirmed your claim is correct for '" + item.getName() + "'! Do you want to share your contact details to connect and receive your item?",
                "CLAIM_VERIFIED",
                now
        );
        claimantNotif.setClaimId(claimId);
        claimantNotif.setItemId(item.getId());
        claimantNotif.setRequiresAction(true);
        claimantNotif.setActionType("SHARE_CONTACT");
        claimantNotif.setFinderSharePhone(sharePhone);
        claimantNotif.setFinderShareEmail(shareEmail);
        claimantNotif.setContactName(finderName);
        claimantNotif.setContactEmail(shareEmail ? finderEmail : null);
        claimantNotif.setContactPhone(sharePhone ? finderPhone : null);
        storage.addNotification(claimantNotif);

        // 2. Notification to Finder confirming verification
        String sharingSummary = (sharePhone && shareEmail) ? "Phone & Email" : sharePhone ? "Phone" : shareEmail ? "Email" : "None";
        Notification finderNotif = new Notification(
                storage.getNextNotificationId(),
                finderEmail,
                "Claim Verified: Sharing Preferences Saved",
                "You confirmed " + claim.getClaimantName() + "'s claim as correct with contact sharing: " + sharingSummary + ". A notification has been sent to the claimant to share their contacts.",
                "INFO",
                now
        );
        finderNotif.setClaimId(claimId);
        finderNotif.setItemId(item.getId());
        finderNotif.setFinderSharePhone(sharePhone);
        finderNotif.setFinderShareEmail(shareEmail);
        storage.addNotification(finderNotif);

        storage.recordAudit(finderEmail, "CLAIM_VERIFIED_BY_FINDER", "CLAIM", claimId,
                "Finder verified claim #" + claimId + " as correct. Sharing: " + sharingSummary);

        populateItemSnapshots(claim);
        return claim;
    }

    @Transactional
    public synchronized Claim claimantShareContact(int claimId, String claimantEmail,
                                                   boolean shareContact, boolean sharePhone, boolean shareEmail) {
        Claim claim = storage.getClaimById(claimId);
        if (claim == null) {
            throw new IllegalArgumentException("Claim #" + claimId + " not found");
        }
        Item item = storage.getItemById(claim.getItemId());
        if (item == null) {
            throw new IllegalArgumentException("Associated item not found");
        }

        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        claim.setClaimantSharePhone(shareContact && sharePhone);
        claim.setClaimantShareEmail(shareContact && shareEmail);
        storage.addClaim(claim);

        String finderEmail = claim.getFinderEmail() != null ? claim.getFinderEmail() : item.getReporterEmail();
        String finderName = claim.getFinderName() != null ? claim.getFinderName() : (item.getReporterName() != null ? item.getReporterName() : "Finder");
        String finderPhone = claim.getFinderPhone() != null ? claim.getFinderPhone() : (item.getContactPhone() != null ? item.getContactPhone() : "");

        String claimantName = claim.getClaimantName() != null && !claim.getClaimantName().isEmpty() 
                ? claim.getClaimantName() : claimantEmail.split("@")[0];
        String claimantPhone = claim.getContactPhone() != null ? claim.getContactPhone() : "";

        // 1. Notification to Finder with claimant's shared contacts
        Notification finderNotif = new Notification(
                storage.getNextNotificationId(),
                finderEmail,
                "Contact Details Exchanged!",
                claimantName + " shared contact info for '" + item.getName() + "'. You can now reach out and safely return their belongings.",
                "CLAIM_ACCEPTED",
                now
        );
        finderNotif.setClaimId(claimId);
        finderNotif.setItemId(item.getId());
        finderNotif.setContactName(claimantName);
        finderNotif.setContactEmail((shareContact && shareEmail) ? claimantEmail : null);
        finderNotif.setContactPhone((shareContact && sharePhone) ? claimantPhone : null);
        finderNotif.setClaimantSharePhone(shareContact && sharePhone);
        finderNotif.setClaimantShareEmail(shareContact && shareEmail);
        finderNotif.setFinderSharePhone(claim.isFinderSharePhone());
        finderNotif.setFinderShareEmail(claim.isFinderShareEmail());
        storage.addNotification(finderNotif);

        // 2. Notification to Claimant with finder's shared contacts
        Notification claimantNotif = new Notification(
                storage.getNextNotificationId(),
                claimantEmail,
                "Contact Details Exchanged! Arrange Return",
                "You and finder " + finderName + " have exchanged contact details for '" + item.getName() + "'. Reach out to return the item and confirm once received.",
                "CLAIM_ACCEPTED",
                now
        );
        claimantNotif.setClaimId(claimId);
        claimantNotif.setItemId(item.getId());
        claimantNotif.setContactName(finderName);
        claimantNotif.setContactEmail(claim.isFinderShareEmail() ? finderEmail : null);
        claimantNotif.setContactPhone(claim.isFinderSharePhone() ? finderPhone : null);
        claimantNotif.setFinderSharePhone(claim.isFinderSharePhone());
        claimantNotif.setFinderShareEmail(claim.isFinderShareEmail());
        claimantNotif.setClaimantSharePhone(shareContact && sharePhone);
        claimantNotif.setClaimantShareEmail(shareContact && shareEmail);
        storage.addNotification(claimantNotif);

        storage.recordAudit(claimantEmail, "CLAIMANT_SHARED_CONTACT", "CLAIM", claimId,
                "Claimant shared contacts. Phone: " + (shareContact && sharePhone) + ", Email: " + (shareContact && shareEmail));

        populateItemSnapshots(claim);
        return claim;
    }

    @Transactional
    public synchronized Claim confirmReceivedByOwner(int claimId, String ownerEmail) {
        Claim claim = storage.getClaimById(claimId);
        if (claim == null) {
            throw new IllegalArgumentException("Claim #" + claimId + " not found");
        }
        Item item = storage.getItemById(claim.getItemId());
        if (item == null) {
            throw new IllegalArgumentException("Associated item not found");
        }

        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        claim.setStatus("RETURNED_HANDED_OVER");
        claim.setResolvedAt(now);
        storage.addClaim(claim);

        // Mark item as returned
        item.setStatus("RETURNED");
        storage.addItem(item);

        // Automatically remove the lost entry of this item
        removeAssociatedLostEntry(claim, item, ownerEmail);

        String claimantDisplayName = claim.getClaimantName() != null && !claim.getClaimantName().isEmpty() 
                ? claim.getClaimantName() : ownerEmail.split("@")[0];

        // 1. Notify lost owner
        Notification ownerNotif = new Notification(
                storage.getNextNotificationId(),
                ownerEmail,
                "Belongings Recovered & Case Closed!",
                "You confirmed receiving your '" + item.getName() + "'. We are glad your belongings are back with you!",
                "ITEM_RETURNED",
                now
        );
        ownerNotif.setClaimId(claimId);
        ownerNotif.setItemId(item.getId());
        storage.addNotification(ownerNotif);

        // 2. Notify finder
        String finderEmail = claim.getFinderEmail() != null ? claim.getFinderEmail() : item.getReporterEmail();
        if (finderEmail != null && !finderEmail.equalsIgnoreCase(ownerEmail)) {
            Notification finderNotif = new Notification(
                    storage.getNextNotificationId(),
                    finderEmail,
                    "Handover Confirmed: Item Returned!",
                    claimantDisplayName + " confirmed receiving their belongings for '" + item.getName() + "'. Thank you for your honesty and help!",
                    "ITEM_RETURNED",
                    now
            );
            finderNotif.setClaimId(claimId);
            finderNotif.setItemId(item.getId());
            storage.addNotification(finderNotif);
        }

        storage.recordAudit(ownerEmail, "OWNER_CONFIRMED_RECEIVED", "CLAIM", claimId,
                "Owner confirmed receipt of belongings for Claim #" + claimId + ". Item marked RETURNED.");

        lostFoundService.findMatches();
        populateItemSnapshots(claim);
        return claim;
    }

    /**
     * Automatically removes the lost report entry of an item once it is confirmed returned.
     */
    private void removeAssociatedLostEntry(Claim claim, Item returnedItem, String actorEmail) {
        Set<Integer> lostItemIdsToRemove = new LinkedHashSet<>();

        // 1. If the item itself was a LOST report, remove it
        if ("LOST".equalsIgnoreCase(returnedItem.getType())) {
            lostItemIdsToRemove.add(returnedItem.getId());
        }

        // 2. If claim explicitly links to a matched lost item, remove it
        if (claim.getMatchedItemId() != null && claim.getMatchedItemId() > 0) {
            Item matched = storage.getItemById(claim.getMatchedItemId());
            if (matched != null && "LOST".equalsIgnoreCase(matched.getType())) {
                lostItemIdsToRemove.add(matched.getId());
            }
        }

        // 3. Find any active LOST item reported by the claimant that corresponds to this item
        String claimantEmail = claim.getClaimantEmail();
        for (Item candidate : storage.getAllItems()) {
            if ("LOST".equalsIgnoreCase(candidate.getType()) && candidate.getReporterEmail() != null) {
                boolean matchesEmail = candidate.getReporterEmail().equalsIgnoreCase(claimantEmail) 
                        || (actorEmail != null && candidate.getReporterEmail().equalsIgnoreCase(actorEmail));
                if (matchesEmail) {
                    boolean similarName = candidate.getName() != null && returnedItem.getName() != null
                            && (candidate.getName().toLowerCase().contains(returnedItem.getName().toLowerCase())
                            || returnedItem.getName().toLowerCase().contains(candidate.getName().toLowerCase()));
                    if (similarName || lostFoundService.calculateMatchScore(candidate, returnedItem) >= 0.45) {
                        lostItemIdsToRemove.add(candidate.getId());
                    }
                }
            }
        }

        // Execute automatic deletion of the lost entries from the registry and indexes
        for (Integer lostId : lostItemIdsToRemove) {
            Item toRemove = storage.getItemById(lostId);
            String name = toRemove != null ? toRemove.getName() : "Item #" + lostId;
            lostFoundService.deleteItem(lostId);
            storage.recordAudit(actorEmail != null ? actorEmail : "system", "LOST_ENTRY_AUTO_REMOVED", "ITEM", lostId,
                    "Automatically removed lost report entry '" + name + "' (#" + lostId + ") following item return.");
        }

        // Refresh match suggestions so returned items no longer match
        lostFoundService.findMatches();
    }

    private void populateItemSnapshots(Claim c) {
        if (c.getItem() == null && c.getItemId() > 0) {
            c.setItem(storage.getItemById(c.getItemId()));
        }
        if (c.getMatchedItem() == null && c.getMatchedItemId() != null && c.getMatchedItemId() > 0) {
            c.setMatchedItem(storage.getItemById(c.getMatchedItemId()));
        }
    }
}
