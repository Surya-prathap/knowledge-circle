package com.knowledgecircle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.repository.UserRepository;
import com.knowledgecircle.security.JwtService;

/**
 * End-to-end checks for anonymous questions: creation, display, privacy,
 * ownership, editing, deletion, interaction features and notifications.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AnonymousQuestionIntegrationTest {

    private static final String ANONYMOUS_NAME = "Anonymous User";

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
            jdbc.update("delete from notifications where question_id = ?", questionId);
            jdbc.update("delete from comments where question_id = ? and parent_id is not null", questionId);
            jdbc.update("delete from comments where question_id = ?", questionId);
            jdbc.update("delete v from votes v join answers a on v.answer_id = a.id where a.question_id = ?", questionId);
            jdbc.update("delete from votes where question_id = ?", questionId);
            jdbc.update("delete from question_follows where question_id = ?", questionId);
            jdbc.update("delete from answers where question_id = ?", questionId);
            jdbc.update("delete from attachments where question_id = ?", questionId);
            jdbc.update("delete from question_tags where question_id = ?", questionId);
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
    void normalQuestionCreationKeepsAuthorVisible() throws Exception {
        User alice = createUser("Alice Author");
        Map<String, Object> body = new HashMap<>();
        body.put("title", "Normal question");
        body.put("content", "Normal content");

        MvcResult result = mockMvc.perform(post("/api/questions")
                        .header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode created = objectMapper.readTree(result.getResponse().getContentAsString());
        long id = created.get("id").asLong();
        questionIds.add(id);

        assertFalse(created.get("anonymous").asBoolean());
        assertTrue(created.get("ownedByViewer").asBoolean());
        assertEquals(alice.getId().longValue(), created.get("authorId").asLong());
        assertEquals("Alice Author", created.get("authorName").asText());

        JsonNode detail = getJson(get("/api/questions/{id}", id), alice);
        assertEquals(alice.getId().longValue(), detail.get("authorId").asLong());
        assertEquals("Alice Author", detail.get("authorName").asText());
    }

    @Test
    void anonymousQuestionCreationHidesAuthorInAllPublicResponses() throws Exception {
        User alice = createUser("Alice Secret");
        User bob = createUser("Bob Viewer");
        long id = createQuestion(alice, "Anonymous question", "Anonymous content", true, List.of("privacy"));

        // The database still keeps the real owner.
        assertEquals(alice.getId(), jdbc.queryForObject(
                "select user_id from questions where id = ?", Long.class, id));
        assertEquals(Boolean.TRUE, jdbc.queryForObject(
                "select is_anonymous from questions where id = ?", Boolean.class, id));

        // The author sees their own anonymous question with owner access.
        JsonNode ownDetail = getJson(get("/api/questions/{id}", id), alice);
        assertAnonymousResponse(ownDetail, alice, true);

        // Another user sees the anonymous public view only.
        JsonNode otherDetail = getJson(get("/api/questions/{id}", id), bob);
        assertAnonymousResponse(otherDetail, alice, false);
        assertFalse(otherDetail.toString().contains("Alice Secret"));

        // The list hides the author for both users.
        JsonNode bobList = getJson(get("/api/questions"), bob);
        JsonNode inList = findById(bobList, id);
        assertNotNull(inList);
        assertAnonymousResponse(inList, alice, false);

        // Search results hide the author.
        JsonNode search = getJson(get("/api/questions/search").param("q", "Anonymous question"), bob);
        JsonNode firstResult = search.get(0).get("question");
        assertEquals(id, firstResult.get("id").asLong());
        assertAnonymousResponse(firstResult, alice, false);
        assertFalse(search.toString().contains("Alice Secret"));

        // Followed questions hide the author.
        mockMvc.perform(post("/api/questions/{id}/follow", id).header("Authorization", bearer(bob)))
                .andExpect(status().isOk());
        JsonNode followed = getJson(get("/api/questions/following"), bob);
        assertAnonymousResponse(findById(followed, id), alice, false);
    }

    @Test
    void editingAnonymousQuestionKeepsAnonymityAndOwnershipRules() throws Exception {
        User alice = createUser("Alice Editor");
        User bob = createUser("Bob Intruder");
        long id = createQuestion(alice, "Original anonymous", "Original content", true, List.of());

        // Another user cannot edit it.
        mockMvc.perform(put("/api/questions/{id}", id)
                        .header("Authorization", bearer(bob))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("title", "Hacked", "content", "Hacked"))))
                .andExpect(status().isForbidden());

        // The author can edit it, even when the request tries to turn anonymity off.
        MvcResult result = mockMvc.perform(put("/api/questions/{id}", id)
                        .header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Edited anonymous",
                                "content", "Edited content",
                                "anonymous", false))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode updated = objectMapper.readTree(result.getResponse().getContentAsString());
        assertEquals("Edited anonymous", updated.get("title").asText());
        assertTrue(updated.get("anonymous").asBoolean());
        assertTrue(updated.get("authorId").isNull());
        assertEquals(ANONYMOUS_NAME, updated.get("authorName").asText());
        assertTrue(updated.get("ownedByViewer").asBoolean());

        // Another user still gets the anonymous view after the edit.
        JsonNode bobView = getJson(get("/api/questions/{id}", id), bob);
        assertAnonymousResponse(bobView, alice, false);
    }

    @Test
    void deletingAnonymousQuestionRequiresRealOwnership() throws Exception {
        User alice = createUser("Alice Deleter");
        User bob = createUser("Bob Intruder");
        long id = createQuestion(alice, "Delete anonymous", "Content", true, List.of());

        mockMvc.perform(delete("/api/questions/{id}", id).header("Authorization", bearer(bob)))
                .andExpect(status().isForbidden());
        assertEquals(1, count("select count(*) from questions where id = ?", id));

        mockMvc.perform(delete("/api/questions/{id}", id).header("Authorization", bearer(alice)))
                .andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from questions where id = ?", id));
        mockMvc.perform(get("/api/questions/{id}", id).header("Authorization", bearer(alice)))
                .andExpect(status().isNotFound());
    }

    @Test
    void anonymousQuestionWorksWithAnswersCommentsVotesTagsAndAcceptance() throws Exception {
        User alice = createUser("Alice Owner");
        User bob = createUser("Bob Helper");
        long id = createQuestion(alice, "How to use tags?", "Need anonymous help", true, List.of("Java", "Privacy"));

        // Tags are stored and returned.
        mockMvc.perform(get("/api/questions").param("tags", "Java").header("Authorization", bearer(bob)))
                .andExpect(status().isOk());
        JsonNode tagged = getJson(get("/api/questions").param("tags", "Java,Privacy"), bob);
        JsonNode item = findById(tagged, id);
        assertNotNull(item);
        assertAnonymousResponse(item, alice, false);
        assertEquals(2, item.get("tags").size());

        // An answer by another user is allowed.
        MvcResult answerResult = mockMvc.perform(post("/api/questions/{id}/answers", id)
                        .header("Authorization", bearer(bob))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "Use the tag picker."))))
                .andExpect(status().isCreated())
                .andReturn();
        long answerId = objectMapper.readTree(answerResult.getResponse().getContentAsString()).get("id").asLong();

        // Comments work on the anonymous question.
        mockMvc.perform(post("/api/questions/{id}/comments", id)
                        .header("Authorization", bearer(bob))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "Hope this helps."))))
                .andExpect(status().isCreated());

        // Voting works for other users and is blocked for the real owner.
        mockMvc.perform(put("/api/questions/{id}/vote", id)
                        .header("Authorization", bearer(bob))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", 1))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/questions/{id}/vote", id)
                        .header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", 1))))
                .andExpect(status().isForbidden());

        // The real owner can accept an answer, even though the response hides their id.
        mockMvc.perform(put("/api/questions/{id}/answers/{answerId}/accept", id, answerId)
                        .header("Authorization", bearer(alice)))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/questions/{id}/answers/{answerId}/accept", id, answerId)
                        .header("Authorization", bearer(bob)))
                .andExpect(status().isForbidden());

        // The question still hides the author after interactions.
        JsonNode detail = getJson(get("/api/questions/{id}", id), bob);
        assertAnonymousResponse(detail, alice, false);
        assertEquals(1, detail.get("upvotes").asLong());
    }

    @Test
    void notificationsDoNotRevealTheAnonymousQuestionAuthor() throws Exception {
        User alice = createUser("Alice Hidden");
        User bob = createUser("Bob Answerer");
        long id = createQuestion(alice, "Anonymous notification test", "Content", true, null);

        // Bob answers the anonymous question. Alice gets a notification with Bob as actor.
        MvcResult answerResult = mockMvc.perform(post("/api/questions/{id}/answers", id)
                        .header("Authorization", bearer(bob))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "Here is my answer."))))
                .andExpect(status().isCreated())
                .andReturn();
        long answerId = objectMapper.readTree(answerResult.getResponse().getContentAsString()).get("id").asLong();

        JsonNode aliceNotifications = notifications(alice);
        assertEquals(1, aliceNotifications.get("totalElements").asInt());
        JsonNode answerNotification = aliceNotifications.get("items").get(0);
        assertEquals("ANSWER_RECEIVED", answerNotification.get("type").asText());
        assertEquals(bob.getId().longValue(), answerNotification.get("actor").get("id").asLong());
        assertEquals("Bob Answerer", answerNotification.get("actor").get("username").asText());
        assertFalse(answerNotification.get("actor").get("anonymous").asBoolean());
        assertFalse(aliceNotifications.toString().contains("Alice Hidden"));

        // Alice comments on Bob's answer. Bob's notification must not reveal Alice.
        mockMvc.perform(post("/api/questions/{id}/comments", id)
                        .header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "Thanks Bob!"))))
                .andExpect(status().isCreated());

        JsonNode bobNotifications = notifications(bob);
        assertEquals(1, bobNotifications.get("totalElements").asInt());
        JsonNode commentNotification = bobNotifications.get("items").get(0);
        assertEquals("COMMENT_ON_ANSWER", commentNotification.get("type").asText());
        assertTrue(commentNotification.get("actor").get("anonymous").asBoolean());
        assertTrue(commentNotification.get("actor").get("id").isNull());
        assertTrue(commentNotification.get("actor").get("profilePicture").isNull());
        assertEquals(ANONYMOUS_NAME, commentNotification.get("actor").get("username").asText());
        assertFalse(bobNotifications.toString().contains("Alice Hidden"));
        assertFalse(bobNotifications.toString().contains(alice.getId().toString()));

        // Marking the notification read still hides the actor.
        long notificationId = commentNotification.get("id").asLong();
        MvcResult readResult = mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .patch("/api/notifications/{id}/read", notificationId)
                                .header("Authorization", bearer(bob)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode readNotification = objectMapper.readTree(readResult.getResponse().getContentAsString());
        assertTrue(readNotification.get("actor").get("anonymous").asBoolean());
        assertFalse(readNotification.toString().contains("Alice Hidden"));
    }

    @Test
    void notificationForNormalQuestionStillShowsActor() throws Exception {
        User alice = createUser("Alice Normal");
        User bob = createUser("Bob Normal");
        long id = createQuestion(alice, "Normal notification test", "Content", false, null);

        mockMvc.perform(post("/api/questions/{id}/answers", id)
                        .header("Authorization", bearer(bob))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("content", "Answer."))))
                .andExpect(status().isCreated());

        JsonNode item = notifications(alice).get("items").get(0);
        assertEquals("Bob Normal", item.get("actor").get("username").asText());
        assertFalse(item.get("actor").get("anonymous").asBoolean());
        assertEquals(bob.getId().longValue(), item.get("actor").get("id").asLong());
    }

    // -------------------- helpers --------------------

    private void assertAnonymousResponse(JsonNode item, User realAuthor, boolean ownedByViewer) {
        assertNotNull(item);
        assertTrue(item.get("anonymous").asBoolean());
        assertEquals(ANONYMOUS_NAME, item.get("authorName").asText());
        assertTrue(item.get("authorId").isNull());
        assertEquals(ownedByViewer, item.get("ownedByViewer").asBoolean());
        assertFalse(item.toString().contains(realAuthor.getName()));
    }

    private JsonNode findById(JsonNode array, long id) {
        for (JsonNode item : array) {
            if (item.get("id").asLong() == id) {
                return item;
            }
        }
        return null;
    }

    private User createUser(String name) {
        String email = name.toLowerCase().replace(' ', '.') + "." + UUID.randomUUID() + "@test.local";
        User user = userRepository.save(new User(name, email, passwordEncoder.encode("Password1!")));
        userIds.add(user.getId());
        return user;
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.generateToken(user.getEmail());
    }

    private long createQuestion(User owner, String title, String content, boolean anonymous, List<String> tags)
            throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("title", title);
        body.put("content", content);
        body.put("anonymous", anonymous);
        if (tags != null) {
            body.put("tags", tags);
        }
        MvcResult result = mockMvc.perform(post("/api/questions")
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        long id = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        questionIds.add(id);
        return id;
    }

    private JsonNode getJson(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, User user)
            throws Exception {
        MvcResult result = mockMvc.perform(request.header("Authorization", bearer(user)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode notifications(User user) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/notifications")
                        .param("filter", "all")
                        .param("page", "0")
                        .param("size", "20")
                        .header("Authorization", bearer(user)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
