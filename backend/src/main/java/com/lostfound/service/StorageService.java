package com.lostfound.service;

import com.lostfound.model.AuditLog;
import com.lostfound.model.Claim;
import com.lostfound.model.Item;
import com.lostfound.model.Match;
import com.lostfound.model.Notification;
import com.lostfound.model.User;
import com.lostfound.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class StorageService {
    private static final BCryptPasswordEncoder PASSWORD_ENCODER = new BCryptPasswordEncoder(10);
    private static final DateTimeFormatter TS_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final UserRepository userRepository;
    private final ItemRepository itemRepository;
    private final ClaimRepository claimRepository;
    private final MatchRepository matchRepository;
    private final NotificationRepository notificationRepository;
    private final AuditLogRepository auditLogRepository;

    // Fallback in-memory stores used ONLY when instantiated directly in isolated unit tests without Spring context
    private final Map<Integer, User> fallbackUsersById = new ConcurrentHashMap<>();
    private final Map<String, User> fallbackUsersByEmail = new ConcurrentHashMap<>();
    private final Map<Integer, Item> fallbackItemsById = new ConcurrentHashMap<>();
    private final Map<Integer, Claim> fallbackClaimsById = new ConcurrentHashMap<>();
    private final Map<Integer, Notification> fallbackNotificationsById = new ConcurrentHashMap<>();
    private final List<Match> fallbackMatches = Collections.synchronizedList(new ArrayList<>());
    private final List<AuditLog> fallbackAuditLogs = Collections.synchronizedList(new ArrayList<>());

    private final AtomicInteger userIdSequence = new AtomicInteger(100);
    private final AtomicInteger itemIdSequence = new AtomicInteger(10);
    private final AtomicInteger claimIdSequence = new AtomicInteger(1);
    private final AtomicInteger notificationIdSequence = new AtomicInteger(1);
    private final AtomicInteger auditIdSequence = new AtomicInteger(1);

    /**
     * Standalone constructor for isolated non-Spring unit tests (e.g., ClaimServiceTest).
     */
    public StorageService() {
        this.userRepository = null;
        this.itemRepository = null;
        this.claimRepository = null;
        this.matchRepository = null;
        this.notificationRepository = null;
        this.auditLogRepository = null;
        initSampleData();
    }

    /**
     * Primary Spring-managed constructor backed by JPA SQL repositories and HikariCP.
     */
    @Autowired
    public StorageService(UserRepository userRepository,
                          ItemRepository itemRepository,
                          ClaimRepository claimRepository,
                          MatchRepository matchRepository,
                          NotificationRepository notificationRepository,
                          AuditLogRepository auditLogRepository) {
        this.userRepository = userRepository;
        this.itemRepository = itemRepository;
        this.claimRepository = claimRepository;
        this.matchRepository = matchRepository;
        this.notificationRepository = notificationRepository;
        this.auditLogRepository = auditLogRepository;
        initPersistence();
    }

    private boolean isJpaEnabled() {
        return userRepository != null;
    }

    private void initPersistence() {
        userIdSequence.set(Math.max(100, userRepository.findMaxId()));
        itemIdSequence.set(Math.max(10, itemRepository.findMaxId()));
        claimIdSequence.set(Math.max(1, claimRepository.findMaxId()));
        notificationIdSequence.set(Math.max(1, notificationRepository.findMaxId()));
        auditIdSequence.set(Math.max(1, auditLogRepository.findMaxId() + 1));

        if (userRepository.findByEmailIgnoreCase("security@university.edu").isEmpty()) {
            addUser(new User(1, "Campus Security Admin", "security@university.edu", hashPassword("admin123"), "ADMIN"));
        }
        if (auditLogRepository.count() == 0) {
            recordAudit("system", "INITIAL_SETUP", "SYSTEM", 0,
                    "SQL database initialized with persistent schema and BCrypt security.");
        }
    }

    private void initSampleData() {
        addUser(new User(1, "Campus Security Admin", "security@university.edu", hashPassword("admin123"), "ADMIN"));
        recordAudit("system", "INITIAL_SETUP", "SYSTEM", 0,
                "System initialized with clean registry. Ready for user reports.");
    }

    public static String hashPassword(String raw) {
        if (raw == null) return "";
        return PASSWORD_ENCODER.encode(raw);
    }

    public boolean verifyPassword(String raw, String storedHash) {
        if (raw == null || storedHash == null || storedHash.isEmpty()) return false;
        return PASSWORD_ENCODER.matches(raw, storedHash);
    }

    // User Operations
    public synchronized boolean addUser(User user) {
        if (user == null || user.getEmail() == null) return false;
        String normalizedEmail = user.getEmail().toLowerCase().trim();
        user.setEmail(normalizedEmail);

        if (isJpaEnabled()) {
            if (userRepository.findByEmailIgnoreCase(normalizedEmail).isPresent()
                    && userRepository.findById(user.getId()).isEmpty()) {
                return false;
            }
            userRepository.save(user);
            return true;
        }

        fallbackUsersById.put(user.getId(), user);
        fallbackUsersByEmail.put(normalizedEmail, user);
        return true;
    }

    public User getUserByEmail(String email) {
        if (email == null) return null;
        String normalized = email.toLowerCase().trim();
        if (isJpaEnabled()) {
            return userRepository.findByEmailIgnoreCase(normalized).orElse(null);
        }
        return fallbackUsersByEmail.get(normalized);
    }

    public User getUserById(int id) {
        if (isJpaEnabled()) {
            return userRepository.findById(id).orElse(null);
        }
        return fallbackUsersById.get(id);
    }

    public int getNextUserId() {
        return userIdSequence.incrementAndGet();
    }

    // Item Operations
    public synchronized boolean addItem(Item item) {
        if (item == null) return false;
        if (item.getId() <= 0) {
            item.setId(getNextItemId());
        }
        if (isJpaEnabled()) {
            itemRepository.save(item);
            return true;
        }
        fallbackItemsById.put(item.getId(), item);
        return true;
    }

    public Item getItemById(int id) {
        if (isJpaEnabled()) {
            return itemRepository.findById(id).orElse(null);
        }
        return fallbackItemsById.get(id);
    }

    public List<Item> getAllItems() {
        if (isJpaEnabled()) {
            return new ArrayList<>(itemRepository.findAll());
        }
        return new ArrayList<>(fallbackItemsById.values());
    }

    public synchronized boolean deleteItem(int id) {
        if (isJpaEnabled()) {
            if (!itemRepository.existsById(id)) return false;
            itemRepository.deleteById(id);
            return true;
        }
        return fallbackItemsById.remove(id) != null;
    }

    public int getNextItemId() {
        return itemIdSequence.incrementAndGet();
    }

    // Match Operations
    public List<Match> getMatches() {
        if (isJpaEnabled()) {
            List<Match> list = matchRepository.findAll();
            for (Match m : list) {
                if (m.getLostItem() == null) m.setLostItem(getItemById(m.getLostItemId()));
                if (m.getFoundItem() == null) m.setFoundItem(getItemById(m.getFoundItemId()));
            }
            return list;
        }
        return new ArrayList<>(fallbackMatches);
    }

    @Transactional
    public synchronized void setMatches(List<Match> newMatches) {
        if (isJpaEnabled()) {
            matchRepository.deleteAllInBatch();
            matchRepository.flush();
            if (newMatches != null && !newMatches.isEmpty()) {
                Set<String> seenPairs = new HashSet<>();
                List<Match> unique = new ArrayList<>();
                for (Match m : newMatches) {
                    String key = m.getLostItemId() + ":" + m.getFoundItemId();
                    if (seenPairs.add(key)) {
                        unique.add(m);
                    }
                }
                matchRepository.saveAll(unique);
            }
            return;
        }
        fallbackMatches.clear();
        if (newMatches != null) {
            fallbackMatches.addAll(newMatches);
        }
    }

    public synchronized void addMatch(Match match) {
        if (match == null) return;
        if (isJpaEnabled()) {
            matchRepository.save(match);
            return;
        }
        fallbackMatches.add(match);
    }

    // Claim Operations
    public synchronized boolean addClaim(Claim claim) {
        if (claim == null) return false;
        if (claim.getId() <= 0) {
            claim.setId(getNextClaimId());
        }
        if (isJpaEnabled()) {
            claimRepository.save(claim);
            return true;
        }
        fallbackClaimsById.put(claim.getId(), claim);
        return true;
    }

    public Claim getClaimById(int id) {
        if (isJpaEnabled()) {
            return claimRepository.findById(id).orElse(null);
        }
        return fallbackClaimsById.get(id);
    }

    public List<Claim> getAllClaims() {
        if (isJpaEnabled()) {
            return new ArrayList<>(claimRepository.findByOrderByIdDesc());
        }
        List<Claim> list = new ArrayList<>(fallbackClaimsById.values());
        list.sort((a, b) -> Integer.compare(b.getId(), a.getId()));
        return list;
    }

    public List<Claim> getClaimsByEmail(String email) {
        if (email == null) return Collections.emptyList();
        String target = email.toLowerCase().trim();
        if (isJpaEnabled()) {
            return new ArrayList<>(claimRepository.findByClaimantEmailIgnoreCaseOrderByIdDesc(target));
        }
        List<Claim> userClaims = new ArrayList<>();
        for (Claim c : fallbackClaimsById.values()) {
            if (c.getClaimantEmail() != null && c.getClaimantEmail().equalsIgnoreCase(target)) {
                userClaims.add(c);
            }
        }
        userClaims.sort((a, b) -> Integer.compare(b.getId(), a.getId()));
        return userClaims;
    }

    public int getNextClaimId() {
        return claimIdSequence.incrementAndGet();
    }

    // Notification Operations
    public synchronized boolean addNotification(Notification n) {
        if (n == null) return false;
        if (n.getId() <= 0) {
            n.setId(notificationIdSequence.incrementAndGet());
        }
        if (n.getCreatedAt() == null || n.getCreatedAt().isEmpty()) {
            n.setCreatedAt(LocalDateTime.now().format(TS_FORMATTER));
        }
        if (isJpaEnabled()) {
            notificationRepository.save(n);
            return true;
        }
        fallbackNotificationsById.put(n.getId(), n);
        return true;
    }

    public List<Notification> getNotificationsByEmail(String email) {
        if (email == null) return Collections.emptyList();
        String target = email.trim().toLowerCase();
        if (isJpaEnabled()) {
            return new ArrayList<>(notificationRepository.findByRecipientEmailIgnoreCaseOrderByIdDesc(target));
        }
        List<Notification> userNotifs = new ArrayList<>();
        for (Notification n : fallbackNotificationsById.values()) {
            if (n.getRecipientEmail() != null && n.getRecipientEmail().equalsIgnoreCase(target)) {
                userNotifs.add(n);
            }
        }
        userNotifs.sort((a, b) -> Integer.compare(b.getId(), a.getId()));
        return userNotifs;
    }

    public synchronized boolean markNotificationAsRead(int id) {
        if (isJpaEnabled()) {
            Optional<Notification> opt = notificationRepository.findById(id);
            if (opt.isPresent()) {
                Notification n = opt.get();
                n.setRead(true);
                notificationRepository.save(n);
                return true;
            }
            return false;
        }
        Notification n = fallbackNotificationsById.get(id);
        if (n != null) {
            n.setRead(true);
            return true;
        }
        return false;
    }

    @Transactional
    public synchronized void markAllNotificationsAsRead(String email) {
        if (email == null) return;
        String target = email.trim().toLowerCase();
        if (isJpaEnabled()) {
            notificationRepository.markAllReadByEmail(target);
            return;
        }
        for (Notification n : fallbackNotificationsById.values()) {
            if (n.getRecipientEmail() != null && n.getRecipientEmail().equalsIgnoreCase(target)) {
                n.setRead(true);
            }
        }
    }

    @Transactional
    public synchronized void clearNotifications(String email) {
        if (email == null) return;
        String target = email.trim().toLowerCase();
        if (isJpaEnabled()) {
            notificationRepository.deleteByRecipientEmailIgnoreCase(target);
            return;
        }
        fallbackNotificationsById.values().removeIf(
                n -> n.getRecipientEmail() != null && n.getRecipientEmail().equalsIgnoreCase(target));
    }

    public int getNextNotificationId() {
        return notificationIdSequence.incrementAndGet();
    }

    // Audit Log Operations
    public void recordAudit(String actor, String action, String targetType, int targetId, String details) {
        String timestamp = LocalDateTime.now().format(TS_FORMATTER);
        AuditLog log = new AuditLog(
                auditIdSequence.getAndIncrement(),
                actor != null ? actor : "system",
                action,
                targetType,
                targetId,
                details,
                timestamp);
        if (isJpaEnabled()) {
            auditLogRepository.save(log);
            return;
        }
        fallbackAuditLogs.add(log);
    }

    public List<AuditLog> getAuditLogs() {
        if (isJpaEnabled()) {
            return new ArrayList<>(auditLogRepository.findByOrderByIdDesc());
        }
        List<AuditLog> copy = new ArrayList<>(fallbackAuditLogs);
        copy.sort((a, b) -> Integer.compare(b.getId(), a.getId()));
        return copy;
    }
}
