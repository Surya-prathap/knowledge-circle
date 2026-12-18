package com.knowledgecircle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.repository.UserRepository;
import com.knowledgecircle.security.JwtService;

/**
 * End-to-end checks for smart search, related questions and the combined search endpoint.
 * Uses the real HTTP endpoints, the real MySQL database and a temporary storage folder.
 * Every row created by a test is removed afterwards.
 */
@SpringBootTest
@AutoConfigureMockMvc
class QuestionSearchIntegrationTest {

    private static final Path STORAGE_DIR;

    static {
        try {
            STORAGE_DIR = Files.createTempDirectory("kc-search-test-");
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        registry.add("app.attachments.storage-dir", () -> STORAGE_DIR.toString());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private final List<Long> questionIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (Long questionId : questionIds) {
            deleteCommentsFromDatabase(questionId);
            jdbc.update("delete v from votes v join answers a on v.answer_id = a.id where a.question_id = ?", questionId);
            jdbc.update("delete from votes where question_id = ?", questionId);
            jdbc.update("delete from question_follows where question_id = ?", questionId);
            jdbc.update("delete from answers where question_id = ?", questionId);
            jdbc.update("delete from attachments where question_id = ?", questionId);
            jdbc.update("delete from notifications where question_id = ?", questionId);
            jdbc.update("delete from questions where id = ?", questionId);
        }
        for (Long userId : userIds) {
            jdbc.update("delete from notifications where recipient_id = ? or actor_id = ?", userId, userId);
            jdbc.update("delete from votes where user_id = ?", userId);
            jdbc.update("delete from question_follows where user_id = ?", userId);
            jdbc.update("delete from comments where user_id = ?", userId);
            jdbc.update("delete from answers where user_id = ?", userId);
            jdbc.update("delete from users where id = ?", userId);
        }
        questionIds.clear();
        userIds.clear();
    }

    @Test
    void searchEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/questions").param("search", "test"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/questions/search").param("q", "test"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/questions/{id}/related", 1L))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void searchesIgnoringCaseSeparatorsSpacesAndSupportsPartialWords() throws Exception {
        User user = createUser("searcher");
        String token = uniqueToken();
        long matchId = createQuestion(user, "Data-Base_Connection " + token, "guide");
        createQuestion(user, "Cooking recipes", "pasta and sauce");

        // Case, extra spaces and separators are ignored.
        JsonNode caseAndSeparator = getJson(get("/api/questions")
                .param("search", "  DATA-BASE   connection " + token.toUpperCase(Locale.ROOT) + "  "), user);
        assertEquals(List.of(matchId), questionIds(caseAndSeparator));

        // A partial keyword matches the start of a longer word.
        JsonNode partial = getJson(get("/api/questions").param("search", token.substring(0, 8)), user);
        assertEquals(List.of(matchId), questionIds(partial));
    }

    @Test
    void ranksExactTitleAbovePhraseAndContentMatches() throws Exception {
        User user = createUser("searcher");
        String token = uniqueToken();
        long exactId = createQuestion(user, token, "unrelated");
        long phraseId = createQuestion(user, "Guide to " + token, "unrelated");
        long contentId = createQuestion(user, "Unrelated topic", "details about " + token);

        JsonNode results = getJson(get("/api/questions").param("search", token), user);

        assertEquals(List.of(exactId, phraseId, contentId), questionIds(results));
    }

    @Test
    void usesNewestAndOldestAsTieBreakers() throws Exception {
        User user = createUser("searcher");
        String token = uniqueToken();
        long oldId = createQuestion(user, token + " alpha", "same");
        long newId = createQuestion(user, token + " alpha", "same");
        setCreatedAt(oldId, LocalDateTime.of(2026, 1, 1, 10, 0));
        setCreatedAt(newId, LocalDateTime.of(2026, 1, 2, 10, 0));

        JsonNode newest = getJson(get("/api/questions").param("search", token).param("sort", "newest"), user);
        assertEquals(List.of(newId, oldId), questionIds(newest));

        JsonNode oldest = getJson(get("/api/questions").param("search", token).param("sort", "oldest"), user);
        assertEquals(List.of(oldId, newId), questionIds(oldest));
    }

    @Test
    void emptySearchPreservesDateSorting() throws Exception {
        User user = createUser("searcher");
        long oldId = createQuestion(user, "First " + uniqueToken(), "same");
        long newId = createQuestion(user, "Second " + uniqueToken(), "same");
        setCreatedAt(oldId, LocalDateTime.of(2026, 1, 1, 10, 0));
        setCreatedAt(newId, LocalDateTime.of(2026, 1, 2, 10, 0));

        JsonNode newest = getJson(get("/api/questions").param("sort", "newest"), user);
        List<Long> newestIds = questionIds(newest);
        assertTrue(newestIds.indexOf(newId) < newestIds.indexOf(oldId));

        JsonNode oldest = getJson(get("/api/questions").param("sort", "oldest"), user);
        List<Long> oldestIds = questionIds(oldest);
        assertTrue(oldestIds.indexOf(oldId) < oldestIds.indexOf(newId));
    }

    @Test
    void searchDoesNotReturnUnrelatedQuestions() throws Exception {
        User user = createUser("searcher");
        createQuestion(user, "Cooking recipes", "pasta and sauce");

        JsonNode results = getJson(get("/api/questions").param("search", uniqueToken()), user);

        assertEquals(0, results.size());
    }

    @Test
    void searchPreservesVotesFollowStatusAndAttachments() throws Exception {
        User owner = createUser("owner");
        User viewer = createUser("viewer");
        String token = uniqueToken();
        long questionId = createQuestion(owner, "Attachment " + token, "details");
        upload(questionId, owner, "note.png", "image/png", png());
        voteQuestion(questionId, viewer, 1);
        followQuestion(questionId, viewer);

        JsonNode results = getJson(get("/api/questions").param("search", token), viewer);

        assertEquals(1, results.size());
        JsonNode item = results.get(0);
        assertEquals(questionId, item.get("id").asLong());
        assertEquals(1, item.get("upvotes").asLong());
        assertEquals(0, item.get("downvotes").asLong());
        assertEquals(1, item.get("userVote").asInt());
        assertTrue(item.get("following").asBoolean());
        assertEquals(1, item.get("attachments").size());
        assertEquals("note.png", item.get("attachments").get(0).get("originalFilename").asText());
        assertEquals(owner.getName(), item.get("authorName").asText());
    }

    @Test
    void listScopeSeparatesOwnQuestionsFromOtherUsers() throws Exception {
        User alice = createUser("alice");
        User bob = createUser("bob");
        long aliceQuestion = createQuestion(alice, "Alice " + uniqueToken(), "content");
        long bobQuestion = createQuestion(bob, "Bob " + uniqueToken(), "content");

        // Alice's All Questions excludes her own question and includes Bob's.
        JsonNode aliceAll = getJson(get("/api/questions").param("scope", "others"), alice);
        List<Long> aliceAllIds = questionIds(aliceAll);
        assertTrue(aliceAllIds.contains(bobQuestion));
        assertFalse(aliceAllIds.contains(aliceQuestion));

        // Alice's My Questions contains only her own question.
        JsonNode aliceMine = getJson(get("/api/questions").param("scope", "mine"), alice);
        assertEquals(List.of(aliceQuestion), questionIds(aliceMine));

        // Bob sees Alice's question in All Questions and only his own in My Questions.
        JsonNode bobAll = getJson(get("/api/questions").param("scope", "others"), bob);
        List<Long> bobAllIds = questionIds(bobAll);
        assertTrue(bobAllIds.contains(aliceQuestion));
        assertFalse(bobAllIds.contains(bobQuestion));

        JsonNode bobMine = getJson(get("/api/questions").param("scope", "mine"), bob);
        assertEquals(List.of(bobQuestion), questionIds(bobMine));
    }

    @Test
    void searchScopeSeparatesOwnQuestionsFromOtherUsers() throws Exception {
        User alice = createUser("alice");
        User bob = createUser("bob");
        String token = uniqueToken();
        long aliceQuestion = createQuestion(alice, "Alice " + token, "same");
        long bobQuestion = createQuestion(bob, "Bob " + token, "same");

        JsonNode aliceAll = getJson(get("/api/questions/search")
                .param("q", token).param("scope", "others"), alice);
        List<Long> aliceAllIds = searchResultIds(aliceAll);
        assertTrue(aliceAllIds.contains(bobQuestion));
        assertFalse(aliceAllIds.contains(aliceQuestion));

        JsonNode aliceMine = getJson(get("/api/questions/search")
                .param("q", token).param("scope", "mine"), alice);
        assertEquals(List.of(aliceQuestion), searchResultIds(aliceMine));
        assertEquals(0, aliceMine.get(0).get("related").size());

        JsonNode bobMine = getJson(get("/api/questions/search")
                .param("q", token).param("scope", "mine"), bob);
        assertEquals(List.of(bobQuestion), searchResultIds(bobMine));
    }

    @Test
    void relatedEndpointRanksByTitleThenContentAndExcludesSelfAndUnrelated() throws Exception {
        User user = createUser("owner");
        String token = uniqueToken();
        String first = token + "a";
        String second = token + "b";
        String third = token + "c";

        long sourceId = createQuestion(user, first + " " + second + " " + third + " timeout", "pool exhausted");
        long titleRelatedId = createQuestion(user, first + " " + second + " " + third + " guide", "other words");
        long contentRelatedId = createQuestion(user, "Unrelated title", first + " " + second + " " + third);
        long unrelatedId = createQuestion(user, "Cooking recipes", "pasta and sauce");

        JsonNode related = getJson(get("/api/questions/{id}/related", sourceId), user);
        List<Long> relatedIds = questionIds(related);

        assertEquals(List.of(titleRelatedId, contentRelatedId), relatedIds);
        assertFalse(relatedIds.contains(sourceId));
        assertFalse(relatedIds.contains(unrelatedId));

        JsonNode limited = getJson(get("/api/questions/{id}/related", sourceId).param("limit", "1"), user);
        assertEquals(List.of(titleRelatedId), questionIds(limited));
    }

    @Test
    void relatedEndpointReturnsTopFiveByDefault() throws Exception {
        User user = createUser("owner");
        String token = uniqueToken();
        long sourceId = createQuestion(user, token, "details");
        List<Long> candidateIds = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            long id = createQuestion(user, token + " topic" + i, "other words");
            setCreatedAt(id, LocalDateTime.of(2026, 1, i, 10, 0));
            candidateIds.add(id);
        }

        JsonNode related = getJson(get("/api/questions/{id}/related", sourceId), user);
        assertEquals(List.of(
                candidateIds.get(5), candidateIds.get(4), candidateIds.get(3),
                candidateIds.get(2), candidateIds.get(1)), questionIds(related));

        JsonNode limited = getJson(get("/api/questions/{id}/related", sourceId).param("limit", "2"), user);
        assertEquals(List.of(candidateIds.get(5), candidateIds.get(4)), questionIds(limited));
    }

    @Test
    void relatedEndpointReturnsNotFoundForMissingQuestion() throws Exception {
        User user = createUser("owner");

        mockMvc.perform(get("/api/questions/{id}/related", Long.MAX_VALUE)
                        .header("Authorization", bearer(user)))
                .andExpect(status().isNotFound());
    }

    @Test
    void searchWithRelatedEndpointUsesSortAsTieBreaker() throws Exception {
        User user = createUser("owner");
        String token = uniqueToken();
        long oldId = createQuestion(user, token + " alpha", "same");
        long newId = createQuestion(user, token + " alpha", "same");
        setCreatedAt(oldId, LocalDateTime.of(2026, 1, 1, 10, 0));
        setCreatedAt(newId, LocalDateTime.of(2026, 1, 2, 10, 0));

        JsonNode newest = getJson(get("/api/questions/search")
                .param("q", token).param("sort", "newest"), user);
        assertEquals(List.of(newId, oldId), searchResultIds(newest));

        JsonNode oldest = getJson(get("/api/questions/search")
                .param("q", token).param("sort", "oldest"), user);
        assertEquals(List.of(oldId, newId), searchResultIds(oldest));
    }

    @Test
    void searchWithRelatedEndpointReturnsResultsWithRelatedQuestions() throws Exception {
        User user = createUser("owner");
        String token = uniqueToken();
        long sourceId = createQuestion(user, token + " database", "details");
        long relatedId = createQuestion(user, token + " database guide", "other words");
        createQuestion(user, "Cooking recipes", "pasta and sauce");

        JsonNode results = getJson(get("/api/questions/search").param("q", token), user);
        assertEquals(2, results.size());

        Map<Long, List<Long>> relatedByQuestion = new HashMap<>();
        for (JsonNode item : results) {
            long questionId = item.get("question").get("id").asLong();
            relatedByQuestion.put(questionId, questionIds(item.get("related")));
        }

        assertTrue(relatedByQuestion.containsKey(sourceId));
        assertTrue(relatedByQuestion.containsKey(relatedId));
        assertTrue(relatedByQuestion.get(sourceId).contains(relatedId));
        assertFalse(relatedByQuestion.get(sourceId).contains(sourceId));
        assertTrue(relatedByQuestion.get(relatedId).contains(sourceId));
        assertFalse(relatedByQuestion.get(relatedId).contains(relatedId));

        JsonNode limited = getJson(get("/api/questions/search").param("q", token).param("limit", "1"), user);
        assertEquals(1, limited.size());
    }

    // -------------------- helpers --------------------

    private User createUser(String prefix) {
        String email = prefix + "." + UUID.randomUUID() + "@test.local";
        User user = userRepository.save(new User(prefix, email, passwordEncoder.encode("Password1!")));
        userIds.add(user.getId());
        return user;
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.generateToken(user.getEmail());
    }

    private static String uniqueToken() {
        return "zq" + UUID.randomUUID().toString().replace("-", "");
    }

    private long createQuestion(User owner, String title, String content) throws Exception {
        String body = objectMapper.writeValueAsString(new QuestionBody(title, content));
        MvcResult result = mockMvc.perform(post("/api/questions")
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        long id = readId(result);
        questionIds.add(id);
        return id;
    }

    private JsonNode getJson(MockHttpServletRequestBuilder request, User user) throws Exception {
        MvcResult result = mockMvc.perform(request.header("Authorization", bearer(user)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private List<Long> questionIds(JsonNode array) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode item : array) {
            ids.add(item.get("id").asLong());
        }
        return ids;
    }

    private List<Long> searchResultIds(JsonNode array) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode item : array) {
            ids.add(item.get("question").get("id").asLong());
        }
        return ids;
    }

    private void setCreatedAt(long questionId, LocalDateTime time) {
        Timestamp timestamp = Timestamp.valueOf(time);
        jdbc.update("update questions set created_at = ?, updated_at = ? where id = ?",
                timestamp, timestamp, questionId);
    }

    private void voteQuestion(long questionId, User voter, int value) throws Exception {
        mockMvc.perform(put("/api/questions/{id}/vote", questionId)
                        .header("Authorization", bearer(voter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", value))))
                .andExpect(status().isOk());
    }

    private void followQuestion(long questionId, User follower) throws Exception {
        mockMvc.perform(post("/api/questions/{id}/follow", questionId)
                        .header("Authorization", bearer(follower)))
                .andExpect(status().isOk());
    }

    private void upload(long questionId, User owner, String filename, String contentType, byte[] bytes)
            throws Exception {
        MockMultipartFile file = new MockMultipartFile("files", filename, contentType, bytes);
        mockMvc.perform(multipart("/api/questions/{id}/attachments", questionId)
                        .file(file)
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isCreated());
    }

    private long readId(MvcResult result) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get("id").asLong();
    }

    private void deleteCommentsFromDatabase(Long questionId) {
        while (true) {
            List<Long> leaves = jdbc.queryForList(
                    "select c.id from comments c where c.question_id = ? "
                            + "and not exists (select 1 from comments child where child.parent_id = c.id)",
                    Long.class, questionId);
            if (leaves.isEmpty()) {
                return;
            }
            for (Long id : leaves) {
                jdbc.update("delete from comments where id = ?", id);
            }
        }
    }

    private static byte[] png() {
        return new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D};
    }

    private record QuestionBody(String title, String content) {
    }
}
