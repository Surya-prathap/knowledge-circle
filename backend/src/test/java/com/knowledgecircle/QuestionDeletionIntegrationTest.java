package com.knowledgecircle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.repository.UserRepository;
import com.knowledgecircle.security.JwtService;

/**
 * End-to-end checks for deleting a question through the real HTTP endpoints,
 * the real MySQL database and a temporary attachment storage folder.
 * Every row and file created by a test is removed afterwards.
 */
@SpringBootTest
@AutoConfigureMockMvc
class QuestionDeletionIntegrationTest {

    private static final Path STORAGE_DIR;

    static {
        try {
            STORAGE_DIR = Files.createTempDirectory("kc-delete-test-");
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
    void deletesQuestionWithoutAnswersOrComments() throws Exception {
        User owner = createUser("owner");
        long questionId = createQuestion(owner, "Plain question");

        mockMvc.perform(delete("/api/questions/{id}", questionId).header("Authorization", bearer(owner)))
                .andExpect(status().isNoContent());

        assertEquals(0, count("select count(*) from questions where id = ?", questionId));
        mockMvc.perform(get("/api/questions/{id}", questionId).header("Authorization", bearer(owner)))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletesQuestionWithMultipleAnswers() throws Exception {
        User owner = createUser("owner");
        User other = createUser("other");
        long questionId = createQuestion(owner, "With answers");
        long first = createAnswer(questionId, other, "First answer");
        long second = createAnswer(questionId, other, "Second answer");

        deleteQuestion(questionId, owner);

        assertEquals(0, count("select count(*) from answers where question_id = ?", questionId));
        assertEquals(0, count("select count(*) from answers where id in (?, ?)", first, second));
    }

    @Test
    void deletesQuestionWithMultipleComments() throws Exception {
        User owner = createUser("owner");
        User other = createUser("other");
        long questionId = createQuestion(owner, "With comments");
        createComment(questionId, other, "First comment", null);
        createComment(questionId, owner, "Second comment", null);

        deleteQuestion(questionId, owner);

        assertEquals(0, count("select count(*) from comments where question_id = ?", questionId));
    }

    @Test
    void deletesQuestionWithNestedRepliesAtAnyDepth() throws Exception {
        User owner = createUser("owner");
        User other = createUser("other");
        long questionId = createQuestion(owner, "With replies");
        long commentId = createComment(questionId, other, "Top comment", null);
        long replyId = createComment(questionId, owner, "Reply", commentId);
        // A reply to a reply is blocked by the API, but the delete must still handle it.
        long nestedReplyId = insertComment(questionId, other, "Nested reply", replyId);

        deleteQuestion(questionId, owner);

        assertEquals(0, count("select count(*) from comments where question_id = ?", questionId));
        assertEquals(0, count("select count(*) from comments where id in (?, ?, ?)", commentId, replyId, nestedReplyId));
    }

    @Test
    void deletesQuestionWithQuestionVotes() throws Exception {
        User owner = createUser("owner");
        User voter = createUser("voter");
        long questionId = createQuestion(owner, "With votes");
        voteQuestion(questionId, voter, 1);

        deleteQuestion(questionId, owner);

        assertEquals(0, count("select count(*) from votes where question_id = ?", questionId));
    }

    @Test
    void deletesQuestionWithAnswerVotes() throws Exception {
        User owner = createUser("owner");
        User other = createUser("other");
        User voter = createUser("voter");
        long questionId = createQuestion(owner, "With answer votes");
        long answerId = createAnswer(questionId, other, "An answer");
        voteAnswer(answerId, voter, 1);

        deleteQuestion(questionId, owner);

        assertEquals(0, count("select count(*) from votes where answer_id = ?", answerId));
        assertEquals(0, count("select count(*) from answers where question_id = ?", questionId));
    }

    @Test
    void deletesQuestionWithFollowers() throws Exception {
        User owner = createUser("owner");
        User follower = createUser("follower");
        long questionId = createQuestion(owner, "With followers");
        followQuestion(questionId, follower);

        deleteQuestion(questionId, owner);

        assertEquals(0, count("select count(*) from question_follows where question_id = ?", questionId));
    }

    @Test
    void deletesQuestionWithMultipleImageAttachmentsAndFiles() throws Exception {
        User owner = createUser("owner");
        long questionId = createQuestion(owner, "With images");
        long firstId = upload(questionId, owner, "first.png", "image/png", png());
        long secondId = upload(questionId, owner, "second.jpg", "image/jpeg", jpeg());

        List<String> storedNames = storedNames(questionId);
        assertEquals(2, storedNames.size());
        for (String name : storedNames) {
            assertTrue(Files.exists(STORAGE_DIR.resolve(name)));
        }

        deleteQuestion(questionId, owner);

        assertEquals(0, count("select count(*) from attachments where question_id = ?", questionId));
        assertEquals(0, count("select count(*) from attachments where id in (?, ?)", firstId, secondId));
        for (String name : storedNames) {
            assertFalse(Files.exists(STORAGE_DIR.resolve(name)));
        }
    }

    @Test
    void deletesQuestionWithPdfAttachmentAndFile() throws Exception {
        User owner = createUser("owner");
        long questionId = createQuestion(owner, "With pdf");
        upload(questionId, owner, "document.pdf", "application/pdf", pdf());

        List<String> storedNames = storedNames(questionId);
        assertEquals(1, storedNames.size());
        Path storedFile = STORAGE_DIR.resolve(storedNames.get(0));
        assertTrue(Files.exists(storedFile));

        deleteQuestion(questionId, owner);

        assertEquals(0, count("select count(*) from attachments where question_id = ?", questionId));
        assertFalse(Files.exists(storedFile));
    }

    @Test
    void deletesQuestionWithAllAssociatedRecordsTogether() throws Exception {
        User owner = createUser("owner");
        User other = createUser("other");
        User voter = createUser("voter");
        long questionId = createQuestion(owner, "Everything");
        long answerId = createAnswer(questionId, other, "Answer");
        long commentId = createComment(questionId, other, "Comment", null);
        createComment(questionId, owner, "Reply", commentId);
        voteQuestion(questionId, voter, -1);
        voteAnswer(answerId, voter, 1);
        followQuestion(questionId, voter);
        upload(questionId, owner, "picture.png", "image/png", png());
        upload(questionId, owner, "file.pdf", "application/pdf", pdf());
        List<String> storedNames = storedNames(questionId);
        assertEquals(2, storedNames.size());

        deleteQuestion(questionId, owner);

        assertEquals(0, count("select count(*) from questions where id = ?", questionId));
        assertEquals(0, count("select count(*) from answers where question_id = ?", questionId));
        assertEquals(0, count("select count(*) from comments where question_id = ?", questionId));
        assertEquals(0, count("select count(*) from votes where question_id = ?", questionId));
        assertEquals(0, count("select count(*) from votes where answer_id = ?", answerId));
        assertEquals(0, count("select count(*) from question_follows where question_id = ?", questionId));
        assertEquals(0, count("select count(*) from attachments where question_id = ?", questionId));
        for (String name : storedNames) {
            assertFalse(Files.exists(STORAGE_DIR.resolve(name)));
        }
    }

    @Test
    void anotherUserCannotDeleteTheQuestion() throws Exception {
        User owner = createUser("owner");
        User other = createUser("other");
        long questionId = createQuestion(owner, "Protected");
        long answerId = createAnswer(questionId, other, "Answer");
        long commentId = createComment(questionId, other, "Comment", null);
        createComment(questionId, owner, "Reply", commentId);
        followQuestion(questionId, other);
        voteQuestion(questionId, other, 1);
        upload(questionId, owner, "keep.png", "image/png", png());
        List<String> storedNames = storedNames(questionId);

        mockMvc.perform(delete("/api/questions/{id}", questionId).header("Authorization", bearer(other)))
                .andExpect(status().isForbidden());

        assertEquals(1, count("select count(*) from questions where id = ?", questionId));
        assertEquals(1, count("select count(*) from answers where id = ?", answerId));
        assertEquals(2, count("select count(*) from comments where question_id = ?", questionId));
        assertEquals(1, count("select count(*) from votes where question_id = ?", questionId));
        assertEquals(1, count("select count(*) from question_follows where question_id = ?", questionId));
        assertEquals(1, count("select count(*) from attachments where question_id = ?", questionId));
        for (String name : storedNames) {
            assertTrue(Files.exists(STORAGE_DIR.resolve(name)));
        }
    }

    @Test
    void deletingNonexistentQuestionReturnsNotFound() throws Exception {
        User user = createUser("user");

        mockMvc.perform(delete("/api/questions/{id}", Long.MAX_VALUE).header("Authorization", bearer(user)))
                .andExpect(status().isNotFound());
    }

    @Test
    void unrelatedQuestionAndItsDataRemainUntouched() throws Exception {
        User owner = createUser("owner");
        User other = createUser("other");
        long keepId = createQuestion(owner, "Keep me");
        long keepAnswerId = createAnswer(keepId, other, "Keep this answer");
        long keepCommentId = createComment(keepId, other, "Keep this comment", null);
        createComment(keepId, owner, "Keep this reply", keepCommentId);
        voteQuestion(keepId, other, 1);
        voteAnswer(keepAnswerId, owner, 1);
        followQuestion(keepId, other);
        long keepAttachmentId = upload(keepId, owner, "keep.png", "image/png", png());
        String keepStoredName = storedNames(keepId).get(0);

        long deleteId = createQuestion(other, "Delete me");
        createAnswer(deleteId, owner, "Delete this answer");
        createComment(deleteId, owner, "Delete this comment", null);
        upload(deleteId, other, "remove.png", "image/png", png());
        List<String> removedNames = storedNames(deleteId);

        deleteQuestion(deleteId, other);

        // The deleted question and its data are gone.
        assertEquals(0, count("select count(*) from questions where id = ?", deleteId));
        for (String name : removedNames) {
            assertFalse(Files.exists(STORAGE_DIR.resolve(name)));
        }

        // The other question keeps all of its data.
        assertEquals(1, count("select count(*) from questions where id = ?", keepId));
        assertEquals(1, count("select count(*) from answers where question_id = ?", keepId));
        assertEquals(2, count("select count(*) from comments where question_id = ?", keepId));
        assertEquals(1, count("select count(*) from votes where question_id = ?", keepId));
        assertEquals(1, count("select count(*) from votes where answer_id = ?", keepAnswerId));
        assertEquals(1, count("select count(*) from question_follows where question_id = ?", keepId));
        assertEquals(1, count("select count(*) from attachments where question_id = ?", keepId));
        assertTrue(Files.exists(STORAGE_DIR.resolve(keepStoredName)));

        // Existing read endpoints still return the kept data.
        mockMvc.perform(get("/api/questions").header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + keepId + ")]").exists());
        mockMvc.perform(get("/api/questions/{id}/answers", keepId).header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(keepAnswerId));
        mockMvc.perform(get("/api/questions/{id}/comments", keepId).header("Authorization", bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get("/api/questions/{id}/attachments/{attachmentId}", keepId, keepAttachmentId)
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isOk());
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

    private long createQuestion(User owner, String title) throws Exception {
        String body = objectMapper.writeValueAsString(new QuestionBody(title, "Question content"));
        MvcResult result = mockMvc.perform(post("/api/questions")
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        long id = readId(result, null);
        questionIds.add(id);
        return id;
    }

    private long createAnswer(long questionId, User author, String content) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/questions/{id}/answers", questionId)
                        .header("Authorization", bearer(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("content", content)))
                .andExpect(status().isCreated())
                .andReturn();
        return readId(result, null);
    }

    private long createComment(long questionId, User author, String content, Long parentId) throws Exception {
        String body = parentId == null
                ? json("content", content)
                : objectMapper.writeValueAsString(new CommentBody(content, parentId));
        MvcResult result = mockMvc.perform(post("/api/questions/{id}/comments", questionId)
                        .header("Authorization", bearer(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readId(result, null);
    }

    private long insertComment(long questionId, User author, String content, Long parentId) {
        jdbc.update("insert into comments (content, created_at, updated_at, user_id, question_id, parent_id) "
                        + "values (?, now(), now(), ?, ?, ?)",
                content, author.getId(), questionId, parentId);
        Long id = jdbc.queryForObject("select max(id) from comments where question_id = ?", Long.class, questionId);
        assertNotNull(id);
        return id;
    }

    private void voteQuestion(long questionId, User voter, int value) throws Exception {
        mockMvc.perform(put("/api/questions/{id}/vote", questionId)
                        .header("Authorization", bearer(voter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("value", value)))
                .andExpect(status().isOk());
    }

    private void voteAnswer(long answerId, User voter, int value) throws Exception {
        mockMvc.perform(put("/api/answers/{id}/vote", answerId)
                        .header("Authorization", bearer(voter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("value", value)))
                .andExpect(status().isOk());
    }

    private void followQuestion(long questionId, User follower) throws Exception {
        mockMvc.perform(post("/api/questions/{id}/follow", questionId)
                        .header("Authorization", bearer(follower)))
                .andExpect(status().isOk());
    }

    private long upload(long questionId, User owner, String filename, String contentType, byte[] bytes)
            throws Exception {
        MockMultipartFile file = new MockMultipartFile("files", filename, contentType, bytes);
        MvcResult result = mockMvc.perform(multipart("/api/questions/{id}/attachments", questionId)
                        .file(file)
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get(0).get("id").asLong();
    }

    private void deleteQuestion(long questionId, User user) throws Exception {
        mockMvc.perform(delete("/api/questions/{id}", questionId).header("Authorization", bearer(user)))
                .andExpect(status().isNoContent());
    }

    private List<String> storedNames(long questionId) {
        return jdbc.queryForList(
                "select stored_name from attachments where question_id = ? order by id", String.class, questionId);
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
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

    private long readId(MvcResult result, String field) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return field == null ? node.get("id").asLong() : node.get(field).asLong();
    }

    private String json(String field, Object value) throws Exception {
        return objectMapper.writeValueAsString(java.util.Map.of(field, value));
    }

    private static byte[] jpeg() {
        return new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 'J', 'F', 'I', 'F'};
    }

    private static byte[] png() {
        return new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D};
    }

    private static byte[] pdf() {
        return "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n".getBytes(StandardCharsets.UTF_8);
    }

    private record QuestionBody(String title, String content) {
    }

    private record CommentBody(String content, Long parentId) {
    }
}
