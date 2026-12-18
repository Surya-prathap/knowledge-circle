package com.knowledgecircle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.repository.UserRepository;
import com.knowledgecircle.security.JwtService;

/**
 * End-to-end checks for the tags system through the real HTTP endpoints and MySQL database.
 * Every question, user, tag link and tag created by a test is removed afterwards.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TagIntegrationTest {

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
    private final Set<String> tagNames = new LinkedHashSet<>();

    @AfterEach
    void cleanUp() {
        for (Long questionId : questionIds) {
            jdbc.update("delete from question_tags where question_id = ?", questionId);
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
            jdbc.update("delete from answers where user_id = ?", userId);
            jdbc.update("delete from users where id = ?", userId);
        }
        for (String normalized : tagNames) {
            jdbc.update("delete from tags where normalized_name = ?", normalized);
        }
        questionIds.clear();
        userIds.clear();
        tagNames.clear();
    }

    @Test
    void createWithMultipleTagsReusesTagsAndPreventsCaseInsensitiveDuplicates() throws Exception {
        User owner = createUser("owner");
        String token = uniqueToken();
        String javaTag = "Java" + token;
        String collectionsTag = "Collections" + token;
        String threadsTag = "Multithreading" + token;

        JsonNode created = createQuestion(owner, "HashMap question", "details",
                List.of(javaTag, collectionsTag, threadsTag, " java" + token));
        long questionId = created.get("id").asLong();

        // Duplicate "Java" and " java" became one tag. Tags are returned sorted by name.
        assertEquals(List.of(collectionsTag, javaTag, threadsTag), tagNames(created.get("tags")));
        assertEquals(1, count("select count(*) from tags where normalized_name = ?", key(javaTag)));

        // A second question with a different case reuses the same tag row.
        String otherCase = "JAVA" + token.toUpperCase(Locale.ROOT);
        JsonNode second = createQuestion(owner, "Second question", "details", List.of(otherCase));
        JsonNode reused = second.get("tags").get(0);
        assertEquals(javaTag, reused.get("name").asText());
        assertEquals(created.get("tags").get(1).get("id").asLong(), reused.get("id").asLong());
        assertEquals(1, count("select count(*) from tags where normalized_name = ?", key(javaTag)));

        // The tag search endpoint finds the tag and reports its question count.
        JsonNode search = getJson(get("/api/tags/search").param("q", javaTag), owner);
        assertEquals(javaTag, search.get(0).get("name").asText());
        assertEquals(2, search.get(0).get("questionCount").asLong());
        assertEquals(questionId, created.get("id").asLong());
    }

    @Test
    void rejectsInvalidTagNamesAndTooManyTags() throws Exception {
        User owner = createUser("owner");

        mockMvc.perform(post("/api/questions")
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(questionBody("Too many", "content",
                                List.of("One", "Two", "Three", "Four", "Five", "Six"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/questions")
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(questionBody("Bad chars", "content", List.of("bad,tag!"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/questions")
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(questionBody("Too long", "content",
                                List.of("a".repeat(31)))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void editAddsAndRemovesTagsWithoutAffectingOtherQuestionsAndBlocksNonOwners() throws Exception {
        User owner = createUser("owner");
        User other = createUser("other");
        String token = uniqueToken();
        String tagA = "Alpha" + token;
        String tagB = "Beta" + token;
        String tagC = "Gamma" + token;

        long firstId = createQuestion(owner, "First", "content", List.of(tagA, tagB)).get("id").asLong();
        long secondId = createQuestion(owner, "Second", "content", List.of(tagB)).get("id").asLong();

        JsonNode updated = updateQuestion(owner, firstId, "First edited", "content", List.of(tagB, tagC));
        assertEquals(List.of(tagB, tagC), tagNames(updated.get("tags")));

        JsonNode second = getJson(get("/api/questions/{id}", secondId), owner);
        assertEquals(List.of(tagB), tagNames(second.get("tags")));

        // A non-owner gets 403 and tags stay as they were.
        mockMvc.perform(put("/api/questions/{id}", firstId)
                        .header("Authorization", bearer(other))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(questionBody("Hacked", "content", List.of(tagA))))
                .andExpect(status().isForbidden());
        JsonNode unchanged = getJson(get("/api/questions/{id}", firstId), owner);
        assertEquals(List.of(tagB, tagC), tagNames(unchanged.get("tags")));
    }

    @Test
    void deleteKeepsSharedTagsForOtherQuestions() throws Exception {
        User owner = createUser("owner");
        User viewer = createUser("viewer");
        String token = uniqueToken();
        String shared = "Shared" + token;

        long firstId = createQuestion(owner, "First", "content", List.of(shared)).get("id").asLong();
        long secondId = createQuestion(owner, "Second", "content", List.of(shared)).get("id").asLong();

        mockMvc.perform(delete("/api/questions/{id}", firstId)
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isNoContent());

        JsonNode remaining = getJson(get("/api/questions/{id}", secondId), viewer);
        assertEquals(List.of(shared), tagNames(remaining.get("tags")));
        assertEquals(1, count("select count(*) from tags where normalized_name = ?", key(shared)));
        assertEquals(1, count("select count(*) from question_tags where tag_id in "
                + "(select id from tags where normalized_name = ?)", key(shared)));

        JsonNode tags = getJson(get("/api/tags/search").param("q", token), viewer);
        assertEquals(shared, tags.get(0).get("name").asText());
        assertEquals(1, tags.get(0).get("questionCount").asLong());
    }

    @Test
    void questionsWithoutTagsStillWorkAndUpdateWithoutTagsKeepsThem() throws Exception {
        User owner = createUser("owner");
        String token = uniqueToken();

        JsonNode noTags = createQuestion(owner, "No tags " + token, "content", null);
        long noTagsId = noTags.get("id").asLong();
        assertEquals(0, noTags.get("tags").size());

        JsonNode listed = getJson(get("/api/questions").param("scope", "mine"), owner);
        assertTrue(questionIds(listed).contains(noTagsId));

        long taggedId = createQuestion(owner, "With tags " + token, "content",
                List.of("Keep" + token)).get("id").asLong();

        // PUT without a tags field leaves the current tags in place.
        String body = objectMapper.writeValueAsString(new QuestionBody("With tags edited", "content"));
        MvcResult result = mockMvc.perform(put("/api/questions/{id}", taggedId)
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode updated = objectMapper.readTree(result.getResponse().getContentAsString());
        assertEquals(List.of("Keep" + token), tagNames(updated.get("tags")));
    }

    @Test
    void tagFilteringWorksWithScopesSearchSortAndPopularTags() throws Exception {
        User alice = createUser("alice");
        User bob = createUser("bob");
        String token = uniqueToken();
        String token2 = uniqueToken();
        String tagA = "ScopeA" + token;
        String tagB = "ScopeB" + token;

        long aliceOld = createQuestion(alice, "Old " + token2, "content", List.of(tagA)).get("id").asLong();
        long aliceNew = createQuestion(alice, "New " + token2, "content", List.of(tagA, tagB)).get("id").asLong();
        long bobA = createQuestion(bob, "Bob " + token2, "content", List.of(tagA)).get("id").asLong();
        long bobB = createQuestion(bob, "Bob B" + token2, "content", List.of(tagB)).get("id").asLong();
        setCreatedAt(aliceOld, LocalDateTime.of(2026, 2, 1, 10, 0));
        setCreatedAt(aliceNew, LocalDateTime.of(2026, 2, 2, 10, 0));
        setCreatedAt(bobA, LocalDateTime.of(2026, 2, 3, 10, 0));
        setCreatedAt(bobB, LocalDateTime.of(2026, 2, 4, 10, 0));

        // All Questions (scope=others) with tag A shows only Bob's tagged question.
        JsonNode others = getJson(get("/api/questions")
                .param("scope", "others").param("tags", tagA), alice);
        List<Long> othersIds = questionIds(others);
        assertTrue(othersIds.contains(bobA));
        assertFalse(othersIds.contains(aliceOld));
        assertFalse(othersIds.contains(aliceNew));
        assertFalse(othersIds.contains(bobB));
        assertEquals(List.of(tagA), tagNames(others.get(0).get("tags")));

        // My Questions with tag A shows both of Alice's questions.
        JsonNode mineA = getJson(get("/api/questions")
                .param("scope", "mine").param("tags", tagA), alice);
        List<Long> mineAIds = questionIds(mineA);
        assertEquals(2, mineAIds.size());
        assertTrue(mineAIds.contains(aliceOld));
        assertTrue(mineAIds.contains(aliceNew));

        // Multiple tags need every tag.
        JsonNode mineBoth = getJson(get("/api/questions")
                .param("scope", "mine").param("tags", tagA + "," + tagB), alice);
        assertEquals(List.of(aliceNew), questionIds(mineBoth));

        // Keyword search, tag filter and sort work together. Search finds the tag name too.
        JsonNode searchOldest = getJson(get("/api/questions/search")
                .param("q", token2).param("scope", "mine")
                .param("tags", tagA).param("sort", "oldest"), alice);
        assertEquals(List.of(aliceOld, aliceNew), searchResultIds(searchOldest));
        JsonNode searchNewest = getJson(get("/api/questions/search")
                .param("q", token2).param("scope", "mine")
                .param("tags", tagA).param("sort", "newest"), alice);
        assertEquals(List.of(aliceNew, aliceOld), searchResultIds(searchNewest));

        // Searching for the tag name finds questions even when the words are not in the text.
        JsonNode byTagName = getJson(get("/api/questions/search")
                .param("q", tagA).param("scope", "others"), alice);
        assertTrue(searchResultIds(byTagName).contains(bobA));
        assertFalse(searchResultIds(byTagName).contains(aliceOld));

        // Followed questions support the same tag filter.
        followQuestion(bobA, alice);
        followQuestion(bobB, alice);
        JsonNode followedA = getJson(get("/api/questions/following").param("tags", tagA), alice);
        assertEquals(List.of(bobA), questionIds(followedA));
        JsonNode followedBoth = getJson(get("/api/questions/following")
                .param("tags", tagA + "," + tagB), alice);
        assertEquals(0, followedBoth.size());

        // Tag questions endpoint combines the path tag with scope and an extra tag filter.
        long tagAId = findTagId(alice, tagA);
        JsonNode byTagEndpoint = getJson(get("/api/tags/{id}/questions", tagAId)
                .param("scope", "mine").param("tags", tagB), alice);
        assertEquals(List.of(aliceNew), questionIds(byTagEndpoint));
        assertEquals(List.of(aliceNew, aliceOld), questionIds(getJson(
                get("/api/tags/{id}/questions", tagAId)
                        .param("scope", "mine").param("sort", "newest"), alice)));

        // Popular tags include the tags with their counts and are ordered by use.
        JsonNode popular = getJson(get("/api/tags/popular").param("limit", "50"), alice);
        Map<String, Long> counts = new LinkedHashMap<>();
        List<String> order = new ArrayList<>();
        for (JsonNode item : popular) {
            String name = item.get("name").asText();
            if (name.equals(tagA) || name.equals(tagB)) {
                counts.put(name, item.get("questionCount").asLong());
                order.add(name);
            }
        }
        assertEquals(3L, counts.get(tagA));
        assertEquals(2L, counts.get(tagB));
        assertEquals(List.of(tagA, tagB), order);

        mockMvc.perform(get("/api/tags/{id}/questions", Long.MAX_VALUE)
                        .header("Authorization", bearer(alice)))
                .andExpect(status().isNotFound());
    }

    @Test
    void tagEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/tags")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/tags/search").param("q", "java")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/tags/popular")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/tags/{id}/questions", 1L)).andExpect(status().isUnauthorized());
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
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private static String key(String raw) {
        return raw.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private void rememberTags(List<String> tags) {
        if (tags == null) {
            return;
        }
        for (String tag : tags) {
            if (tag != null && !tag.isBlank()) {
                tagNames.add(key(tag));
            }
        }
    }

    private JsonNode createQuestion(User owner, String title, String content, List<String> tags)
            throws Exception {
        rememberTags(tags);
        String body = tags == null
                ? objectMapper.writeValueAsString(new QuestionBody(title, content))
                : questionBody(title, content, tags);
        MvcResult result = mockMvc.perform(post("/api/questions")
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        questionIds.add(node.get("id").asLong());
        return node;
    }

    private JsonNode updateQuestion(User owner, long id, String title, String content, List<String> tags)
            throws Exception {
        rememberTags(tags);
        MvcResult result = mockMvc.perform(put("/api/questions/{id}", id)
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(questionBody(title, content, tags)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String questionBody(String title, String content, List<String> tags) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("content", content);
        body.put("tags", tags);
        return objectMapper.writeValueAsString(body);
    }

    private JsonNode getJson(MockHttpServletRequestBuilder request, User user) throws Exception {
        MvcResult result = mockMvc.perform(request.header("Authorization", bearer(user)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private long findTagId(User user, String name) throws Exception {
        JsonNode tags = getJson(get("/api/tags/search").param("q", name), user);
        for (JsonNode tag : tags) {
            if (key(tag.get("name").asText()).equals(key(name))) {
                return tag.get("id").asLong();
            }
        }
        throw new IllegalStateException("Tag not found in search: " + name);
    }

    private List<String> tagNames(JsonNode tags) {
        List<String> names = new ArrayList<>();
        for (JsonNode tag : tags) {
            names.add(tag.get("name").asText());
        }
        return names;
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

    private void followQuestion(long questionId, User follower) throws Exception {
        mockMvc.perform(post("/api/questions/{id}/follow", questionId)
                        .header("Authorization", bearer(follower)))
                .andExpect(status().isOk());
    }

    private long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }

    private record QuestionBody(String title, String content) {
    }
}
