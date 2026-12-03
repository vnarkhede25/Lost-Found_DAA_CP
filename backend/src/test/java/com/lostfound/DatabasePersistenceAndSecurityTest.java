package com.lostfound;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lostfound.model.Item;
import com.lostfound.model.User;
import com.lostfound.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class DatabasePersistenceAndSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private ClaimRepository claimRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    private String registerAndGetToken(String username, String email, String password) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "username", username,
                "email", email,
                "password", password
        ));
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("STUDENT"))
                .andExpect(jsonPath("$.user.password").doesNotExist())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "email", email,
                "password", password
        ));
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    @Test
    public void testBCryptStorageAndUniqueEmailConstraint() throws Exception {
        String email = "alice.db@university.edu";
        String token = registerAndGetToken("Alice DB", email, "SecurePass123!");
        assertNotNull(token);

        User saved = userRepository.findByEmailIgnoreCase(email).orElse(null);
        assertNotNull(saved, "Registered user must be persisted in SQL database");
        assertTrue(saved.getPassword().startsWith("$2"), "Password must be BCrypt-hashed");
        assertNotEquals("SecurePass123!", saved.getPassword());

        // Duplicate email (case-insensitive) must be rejected
        String dupBody = objectMapper.writeValueAsString(Map.of(
                "username", "Alice Clone",
                "email", "ALICE.DB@university.edu",
                "password", "AnotherPass123!"
        ));
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(dupBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Email already registered"));
    }

    @Test
    public void testRbacAndJwtSecurityHeaders() throws Exception {
        String studentToken = registerAndGetToken("Bob Student", "bob.sec@university.edu", "BobPass123!");
        String adminToken = loginAndGetToken("security@university.edu", "admin123");

        // Unauthenticated protected endpoints -> 401
        mockMvc.perform(get("/api/admin/overview"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        mockMvc.perform(post("/api/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"LOST\",\"name\":\"Test\",\"category\":\"Keys\",\"location\":\"Lab\"}"))
                .andExpect(status().isUnauthorized());

        // Invalid forged token -> 401
        mockMvc.perform(get("/api/admin/overview")
                        .header("Authorization", "Bearer invalid.forged.token"))
                .andExpect(status().isUnauthorized());

        // Student role blocked from admin endpoints -> 403
        mockMvc.perform(get("/api/admin/overview")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // Admin role succeeds -> 200
        mockMvc.perform(get("/api/admin/overview")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReports").isNumber());
    }

    @Test
    public void testPrivateVerificationDetailsAntiSpoofing() throws Exception {
        String finderEmail = "finder.sec@university.edu";
        String finderToken = registerAndGetToken("Finder Sec", finderEmail, "Finder123!");
        String snooperToken = registerAndGetToken("Snooper Sec", "snooper.sec@university.edu", "Snooper123!");
        String adminToken = loginAndGetToken("security@university.edu", "admin123");

        Item found = new Item();
        found.setType("FOUND");
        found.setName("MacBook Pro Sleeve");
        found.setCategory("Electronics");
        found.setDescription("Gray laptop sleeve found in hall");
        found.setLocation("Main Hall");
        found.setDate("2026-12-01");
        found.setVerificationMode("SECRET_CHALLENGE");
        found.setPrivateVerificationDetails("Sticker 99X inside front pocket");

        MvcResult createdRes = mockMvc.perform(post("/api/items")
                        .header("Authorization", "Bearer " + finderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(found)))
                .andExpect(status().isOk())
                .andReturn();
        int itemId = objectMapper.readTree(createdRes.getResponse().getContentAsString()).get("id").asInt();

        // Spoofing viewerEmail without token MUST NOT reveal privateVerificationDetails
        mockMvc.perform(get("/api/items/" + itemId).param("viewerEmail", finderEmail))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.privateVerificationDetails").isEmpty());

        mockMvc.perform(get("/api/items/" + itemId).param("viewerEmail", "security@university.edu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.privateVerificationDetails").isEmpty());

        // Another authenticated user spoofing viewerEmail MUST NOT reveal privateVerificationDetails
        mockMvc.perform(get("/api/items/" + itemId).param("viewerEmail", finderEmail)
                        .header("Authorization", "Bearer " + snooperToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.privateVerificationDetails").isEmpty());

        // Actual owner & Admin DO see privateVerificationDetails
        mockMvc.perform(get("/api/items/" + itemId)
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.privateVerificationDetails").value("Sticker 99X inside front pocket"));

        mockMvc.perform(get("/api/items/" + itemId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.privateVerificationDetails").value("Sticker 99X inside front pocket"));
    }

    @Test
    public void testEndToEndDatabasePersistenceAndAuthorization() throws Exception {
        String finderToken = registerAndGetToken("Finder Pers", "finder.pers@university.edu", "Pass1234!");
        String ownerToken = registerAndGetToken("Owner Pers", "owner.pers@university.edu", "Pass1234!");
        String adminToken = loginAndGetToken("security@university.edu", "admin123");

        // Owner reports LOST watch
        Item lost = new Item();
        lost.setType("LOST");
        lost.setName("Silver Casio Watch");
        lost.setCategory("Accessories");
        lost.setDescription("Silver digital watch lost near library");
        lost.setLocation("Central Library");
        lost.setDate("2026-12-01");
        MvcResult lostRes = mockMvc.perform(post("/api/items")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(lost)))
                .andExpect(status().isOk())
                .andReturn();
        int lostId = objectMapper.readTree(lostRes.getResponse().getContentAsString()).get("id").asInt();

        // Finder reports FOUND watch
        Item found = new Item();
        found.setType("FOUND");
        found.setName("Silver Casio Watch");
        found.setCategory("Accessories");
        found.setDescription("Silver digital watch found on desk");
        found.setLocation("Central Library");
        found.setDate("2026-12-02");
        found.setVerificationMode("SECRET_CHALLENGE");
        found.setPrivateVerificationDetails("Engraved initials R.K. on clasp");
        MvcResult foundRes = mockMvc.perform(post("/api/items")
                        .header("Authorization", "Bearer " + finderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(found)))
                .andExpect(status().isOk())
                .andReturn();
        int foundId = objectMapper.readTree(foundRes.getResponse().getContentAsString()).get("id").asInt();

        assertTrue(itemRepository.findById(lostId).isPresent());
        assertTrue(itemRepository.findById(foundId).isPresent());

        // Owner cannot delete finder's item -> 403
        mockMvc.perform(delete("/api/items/" + foundId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isForbidden());

        // Owner submits claim on found watch
        String claimBody = objectMapper.writeValueAsString(Map.of(
                "itemId", foundId,
                "matchedItemId", lostId,
                "claimantName", "Owner Pers",
                "descriptionProof", "Engraved initials R.K. on clasp"
        ));
        MvcResult claimRes = mockMvc.perform(post("/api/claims")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(claimBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.autoVerificationResult").value("HIGH_CONFIDENCE"))
                .andReturn();
        int claimId = objectMapper.readTree(claimRes.getResponse().getContentAsString()).get("id").asInt();

        assertTrue(claimRepository.findById(claimId).isPresent());
        assertEquals("CLAIM_PENDING", itemRepository.findById(foundId).orElseThrow().getStatus());
        assertFalse(notificationRepository.findByRecipientEmailIgnoreCaseOrderByIdDesc("finder.pers@university.edu").isEmpty());

        // Admin approves & completes handover
        mockMvc.perform(post("/api/claims/" + claimId + "/review")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"adminNotes\":\"Proof matches engraving\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(post("/api/claims/" + claimId + "/handover")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"handoverNotes\":\"Returned in security office\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETURNED_HANDED_OVER"));

        assertEquals("RETURNED", itemRepository.findById(foundId).orElseThrow().getStatus());
        assertTrue(itemRepository.findById(lostId).isEmpty(), "Matched LOST report should be removed from SQL DB upon return");
        assertTrue(auditLogRepository.count() > 0);
    }
}
