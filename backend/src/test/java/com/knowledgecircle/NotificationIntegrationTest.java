package com.knowledgecircle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.repository.UserRepository;
import com.knowledgecircle.security.JwtService;

/**
 * End-to-end checks for notification generation, APIs and ownership rules.
 */
@SpringBootTest
@AutoConfigureMockMvc
class NotificationIntegrationTest {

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
    void answerNotifiesQuestionOwnerWithActorsActualNameAndQuestionTitle() throws Exception {
        User alice = createUser("Alice Owner");
        User bob = createUser("Bob Answerer");
        long questionId = createQuestion(alice, "What is Spring Boot?", "Explain it.");

        answer(questionId, bob, "It is a Spring project.");

        JsonNode page = notifications(alice, "all", 0, 20);
        assertEquals(1, page.get("totalElements").asInt());
        JsonNode item = page.get("items").get(0);
        assertEquals("ANSWER_RECEIVED", item.get("type").asText());
        assertEquals(bob.getId().longValue(), item.get("actor").get("id").asLong());
        assertEquals("Bob Answerer", item.get("actor").get("username").asText());
        assertTrue(item.get("actor").has("profilePicture"));
        assertEquals("answered your question", item.get("message").asText());
        assertEquals(questionId, item.get("question").get("id").asLong());
        assertEquals("What is Spring Boot?", item.get("question").get("title").asText());
        assertFalse(item.get("isRead").asBoolean());
        assertEquals(1, unreadCount(alice));

        // The answerer gets no notification for their own action.
        assertEquals(0, notifications(bob, "all", 0, 20).get("totalElements").asInt());

        // The question owner answering their own question gets no notification.
        answer(questionId, alice, "My own answer.");
        assertEquals(1, notifications(alice, "all", 0, 20).get("totalElements").asInt());
    }

    @Test
    void commentNotifiesAnswerAuthorOnQuestion() throws Exception {
        User owner = createUser("Question Owner");
        User answerer = createUser("Answer Author");
        User commenter = createUser("Priya Commenter");
        long questionId = createQuestion(owner, "Explain Java Collections.", "Need details.");
        answer(questionId, answerer, "Collections are containers.");

        comment(questionId, commenter, "Can you add an example?", null);

        JsonNode page = notifications(answerer, "all", 0, 20);
        assertEquals(1, page.get("totalElements").asInt());
        JsonNode item = page.get("items").get(0);
        assertEquals("COMMENT_ON_ANSWER", item.get("type").asText());
        assertEquals("Priya Commenter", item.get("actor").get("username").asText());
        assertEquals("commented on your answer", item.get("message").asText());
        assertEquals(questionId, item.get("question").get("id").asLong());
        assertFalse(item.get("commentId").isNull());

        // The commenter gets nothing for their own action, and the question owner is not an answer author here.
        assertEquals(0, notifications(commenter, "all", 0, 20).get("totalElements").asInt());
        assertEquals(1, notifications(owner, "all", 0, 20).get("totalElements").asInt()); // only the answer notification

        // A second top-level comment creates one more notification, not a duplicate per answer.
        answer(questionId, answerer, "A second answer by the same author.");
        comment(questionId, commenter, "Another comment.", null);
        assertEquals(2, countType(answerer, "COMMENT_ON_ANSWER"));

        // The answer author commenting on their own answer gets no comment notification.
        comment(questionId, answerer, "My own comment.", null);
        assertEquals(2, countType(answerer, "COMMENT_ON_ANSWER"));
    }

    @Test
    void replyNotifiesParentCommentAuthor() throws Exception {
        User owner = createUser("Owner");
        User commenter = createUser("Comment Author");
        User replier = createUser("Arjun Replier");
        long questionId = createQuestion(owner, "How does Hibernate work?", "Explain.");
        long parentId = comment(questionId, commenter, "First comment", null);

        comment(questionId, replier, "Here is an example.", parentId);

        JsonNode page = notifications(commenter, "all", 0, 20);
        assertEquals(1, page.get("totalElements").asInt());
        JsonNode item = page.get("items").get(0);
        assertEquals("REPLY_TO_COMMENT", item.get("type").asText());
        assertEquals(replier.getId().longValue(), item.get("actor").get("id").asLong());
        assertEquals("replied to your comment", item.get("message").asText());
        assertEquals(questionId, item.get("question").get("id").asLong());
        assertEquals(0, notifications(replier, "all", 0, 20).get("totalElements").asInt());

        // Replying to your own comment creates no notification.
        comment(questionId, commenter, "Replying to myself.", parentId);
        assertEquals(1, countType(commenter, "REPLY_TO_COMMENT"));
    }

    @Test
    void upvoteNotifiesOnlyForNewUpvoteAndNotOnRepeatOrRemoval() throws Exception {
        User owner = createUser("Owner");
        User answerer = createUser("Rahul Author");
        User voter = createUser("Voter");
        long questionId = createQuestion(owner, "What is JVM?", "Explain JVM.");
        long answerId = answer(questionId, answerer, "JVM runs bytecode.");

        vote(answerId, voter, 1);
        JsonNode page = notifications(answerer, "all", 0, 20);
        assertEquals(1, page.get("totalElements").asInt());
        JsonNode item = page.get("items").get(0);
        assertEquals("ANSWER_UPVOTED", item.get("type").asText());
        assertEquals("Voter", item.get("actor").get("username").asText());
        assertEquals("upvoted your answer", item.get("message").asText());
        assertEquals(answerId, item.get("answerId").asLong());
        assertEquals(questionId, item.get("question").get("id").asLong());

        // Repeating the same upvote creates no new notification.
        vote(answerId, voter, 1);
        assertEquals(1, notifications(answerer, "all", 0, 20).get("totalElements").asInt());

        // Removing the vote creates no notification.
        mockMvc.perform(delete("/api/answers/{id}/vote", answerId)
                        .header("Authorization", bearer(voter)))
                .andExpect(status().isOk());
        assertEquals(1, notifications(answerer, "all", 0, 20).get("totalElements").asInt());

        // A vote change to a downvote creates one downvote notification.
        vote(answerId, voter, -1);
        JsonNode downvotePage = notifications(answerer, "all", 0, 20);
        assertEquals(2, downvotePage.get("totalElements").asInt());
        JsonNode downvoteItem = downvotePage.get("items").get(0);
        assertEquals("ANSWER_DOWNVOTED", downvoteItem.get("type").asText());
        assertEquals("downvoted your answer", downvoteItem.get("message").asText());
        assertEquals(answerId, downvoteItem.get("answerId").asLong());

        // Repeating the same downvote creates no new notification.
        vote(answerId, voter, -1);
        assertEquals(2, notifications(answerer, "all", 0, 20).get("totalElements").asInt());

        // Changing back to an upvote creates one upvote notification.
        vote(answerId, voter, 1);
        assertEquals(2, countType(answerer, "ANSWER_UPVOTED"));
        assertEquals(1, countType(answerer, "ANSWER_DOWNVOTED"));

        // A failed operation (voting on own answer) creates no notification.
        // It is blocked before any notification code runs.
        mockMvc.perform(put("/api/answers/{id}/vote", answerId)
                        .header("Authorization", bearer(answerer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":-1}"))
                .andExpect(status().isForbidden());
        assertEquals(3, notifications(answerer, "all", 0, 20).get("totalElements").asInt());
    }

    @Test
    void questionVotesNotifyOwnerAndSelfVotesAreBlocked() throws Exception {
        User owner = createUser("Question Owner");
        User voter = createUser("Voter User");
        long questionId = createQuestion(owner, "What is REST?", "Explain REST.");

        mockMvc.perform(put("/api/questions/{id}/vote", questionId)
                        .header("Authorization", bearer(voter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":1}"))
                .andExpect(status().isOk());

        JsonNode upvotePage = notifications(owner, "all", 0, 20);
        assertEquals(1, upvotePage.get("totalElements").asInt());
        JsonNode upvote = upvotePage.get("items").get(0);
        assertEquals("QUESTION_UPVOTED", upvote.get("type").asText());
        assertEquals("Voter User", upvote.get("actor").get("username").asText());
        assertEquals("upvoted your question", upvote.get("message").asText());
        assertEquals(questionId, upvote.get("question").get("id").asLong());

        // Repeating the upvote creates no duplicate.
        mockMvc.perform(put("/api/questions/{id}/vote", questionId)
                        .header("Authorization", bearer(voter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":1}"))
                .andExpect(status().isOk());
        assertEquals(1, notifications(owner, "all", 0, 20).get("totalElements").asInt());

        // Changing to a downvote creates one downvote notification.
        mockMvc.perform(put("/api/questions/{id}/vote", questionId)
                        .header("Authorization", bearer(voter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":-1}"))
                .andExpect(status().isOk());
        assertEquals(2, notifications(owner, "all", 0, 20).get("totalElements").asInt());
        assertEquals(1, countType(owner, "QUESTION_DOWNVOTED"));

        // Removing the vote creates no notification.
        mockMvc.perform(delete("/api/questions/{id}/vote", questionId)
                        .header("Authorization", bearer(voter)))
                .andExpect(status().isOk());
        assertEquals(2, notifications(owner, "all", 0, 20).get("totalElements").asInt());

        // Voting on your own question is blocked and creates no notification.
        mockMvc.perform(put("/api/questions/{id}/vote", questionId)
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":1}"))
                .andExpect(status().isForbidden());
        assertEquals(2, notifications(owner, "all", 0, 20).get("totalElements").asInt());
    }

    @Test
    void followNotifiesQuestionOwnerOnlyOnNewFollow() throws Exception {
        User owner = createUser("Owner");
        User follower = createUser("Priya Follower");
        long questionId = createQuestion(owner, "What is Spring Security?", "Explain.");

        mockMvc.perform(post("/api/questions/{id}/follow", questionId)
                        .header("Authorization", bearer(follower)))
                .andExpect(status().isOk());

        JsonNode page = notifications(owner, "all", 0, 20);
        assertEquals(1, page.get("totalElements").asInt());
        JsonNode item = page.get("items").get(0);
        assertEquals("QUESTION_FOLLOWED", item.get("type").asText());
        assertEquals("Priya Follower", item.get("actor").get("username").asText());
        assertEquals("started following your question", item.get("message").asText());
        assertEquals(questionId, item.get("question").get("id").asLong());

        // Following twice does not add a duplicate notification.
        mockMvc.perform(post("/api/questions/{id}/follow", questionId)
                        .header("Authorization", bearer(follower)))
                .andExpect(status().isOk());
        assertEquals(1, notifications(owner, "all", 0, 20).get("totalElements").asInt());

        // Unfollowing creates no notification.
        mockMvc.perform(delete("/api/questions/{id}/follow", questionId)
                        .header("Authorization", bearer(follower)))
                .andExpect(status().isOk());
        assertEquals(1, notifications(owner, "all", 0, 20).get("totalElements").asInt());

        // The owner following their own question creates no notification.
        mockMvc.perform(post("/api/questions/{id}/follow", questionId)
                        .header("Authorization", bearer(owner)))
                .andExpect(status().isOk());
        assertEquals(1, notifications(owner, "all", 0, 20).get("totalElements").asInt());
    }

    @Test
    void answerOnFollowedQuestionNotifiesFollowersExceptAnswererAndOwnerNotTwice() throws Exception {
        User owner = createUser("Owner");
        User followerOne = createUser("Follower One");
        User followerTwo = createUser("Follower Two");
        User answerer = createUser("Arjun Answerer");
        long questionId = createQuestion(owner, "How does Hibernate work?", "Explain.");
        follow(questionId, followerOne);
        follow(questionId, followerTwo);
        follow(questionId, answerer);
        follow(questionId, owner); // owner follows own question too

        answer(questionId, answerer, "Hibernate maps objects to tables.");

        // The owner gets one ANSWER_RECEIVED and no ANSWER_ON_FOLLOWED_QUESTION for the same answer.
        // The three follow actions also notify the owner with QUESTION_FOLLOWED.
        JsonNode ownerPage = notifications(owner, "all", 0, 20);
        int answerReceived = 0;
        int followedAnswer = 0;
        for (JsonNode notification : ownerPage.get("items")) {
            String type = notification.get("type").asText();
            if (type.equals("ANSWER_RECEIVED")) answerReceived++;
            if (type.equals("ANSWER_ON_FOLLOWED_QUESTION")) followedAnswer++;
        }
        assertEquals(1, answerReceived);
        assertEquals(0, followedAnswer);

        // The two other followers get the followed-question notification.
        for (User follower : List.of(followerOne, followerTwo)) {
            JsonNode page = notifications(follower, "all", 0, 20);
            assertEquals(1, page.get("totalElements").asInt());
            JsonNode item = page.get("items").get(0);
            assertEquals("ANSWER_ON_FOLLOWED_QUESTION", item.get("type").asText());
            assertEquals("Arjun Answerer", item.get("actor").get("username").asText());
            assertEquals("answered a question you're following", item.get("message").asText());
            assertEquals(questionId, item.get("question").get("id").asLong());
        }

        // The answerer gets no notification for their own answer.
        assertEquals(0, notifications(answerer, "all", 0, 20).get("totalElements").asInt());
    }

    @Test
    void notificationOwnershipAndAuthenticationAreEnforced() throws Exception {
        User alice = createUser("Alice");
        User bob = createUser("Bob");
        long questionId = createQuestion(alice, "Owned question?", "content");
        answer(questionId, bob, "answer");
        long notificationId = notifications(alice, "all", 0, 20).get("items").get(0).get("id").asLong();

        // Bob cannot see Alice's notification.
        assertEquals(0, notifications(bob, "all", 0, 20).get("totalElements").asInt());
        assertEquals(0, unreadCount(bob));

        // Bob cannot mark or delete Alice's notification.
        mockMvc.perform(patch("/api/notifications/{id}/read", notificationId)
                        .header("Authorization", bearer(bob)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/notifications/{id}", notificationId)
                        .header("Authorization", bearer(bob)))
                .andExpect(status().isForbidden());

        // Unknown notification gives 404.
        mockMvc.perform(patch("/api/notifications/{id}/read", Long.MAX_VALUE)
                        .header("Authorization", bearer(alice)))
                .andExpect(status().isNotFound());

        // Unauthenticated requests are blocked.
        mockMvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/notifications/unread-count")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/notifications/read-all")).andExpect(status().isUnauthorized());

        // Alice's notification is still unread.
        assertEquals(1, unreadCount(alice));
    }

    @Test
    void markReadFiltersPaginationReadAllAndDeleteWork() throws Exception {
        User alice = createUser("Alice");
        User bob = createUser("Bob");
        long firstQuestion = createQuestion(alice, "First question", "content");
        long secondQuestion = createQuestion(alice, "Second question", "content");
        answer(firstQuestion, bob, "First answer");
        answer(secondQuestion, bob, "Second answer");

        JsonNode all = notifications(alice, "all", 0, 20);
        assertEquals(2, all.get("totalElements").asInt());
        assertEquals(2, unreadCount(alice));

        // Newest notification is first.
        JsonNode newest = all.get("items").get(0);
        assertEquals(secondQuestion, newest.get("question").get("id").asLong());
        long newestId = newest.get("id").asLong();

        // Pagination returns one item per page and hasMore.
        JsonNode firstPage = notifications(alice, "all", 0, 1);
        assertEquals(1, firstPage.get("items").size());
        assertTrue(firstPage.get("hasMore").asBoolean());
        JsonNode secondPage = notifications(alice, "all", 1, 1);
        assertEquals(1, secondPage.get("items").size());
        assertFalse(secondPage.get("hasMore").asBoolean());
        assertEquals(2, secondPage.get("totalElements").asInt());

        // Mark one as read.
        MvcResult readResult = mockMvc.perform(patch("/api/notifications/{id}/read", newestId)
                        .header("Authorization", bearer(alice)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode readItem = objectMapper.readTree(readResult.getResponse().getContentAsString());
        assertTrue(readItem.get("isRead").asBoolean());
        assertEquals(1, unreadCount(alice));

        // Filters show the correct groups.
        assertEquals(1, notifications(alice, "unread", 0, 20).get("totalElements").asInt());
        assertEquals(1, notifications(alice, "read", 0, 20).get("totalElements").asInt());
        assertEquals(newestId, notifications(alice, "read", 0, 20).get("items").get(0).get("id").asLong());

        // Mark all as read affects only Alice's notifications.
        mockMvc.perform(patch("/api/notifications/read-all")
                        .header("Authorization", bearer(alice)))
                .andExpect(status().isOk());
        assertEquals(0, unreadCount(alice));
        assertEquals(0, notifications(alice, "unread", 0, 20).get("totalElements").asInt());
        assertEquals(2, notifications(alice, "read", 0, 20).get("totalElements").asInt());

        // Alice can delete her own notification.
        mockMvc.perform(delete("/api/notifications/{id}", newestId)
                        .header("Authorization", bearer(alice)))
                .andExpect(status().isNoContent());
        assertEquals(1, notifications(alice, "all", 0, 20).get("totalElements").asInt());
    }

    @Test
    void corsPreflightAllowsPatchForTheFrontendOrigin() throws Exception {
        mockMvc.perform(options("/api/notifications/1/read")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "PATCH"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Methods", org.hamcrest.Matchers.containsString("PATCH")));
    }

    @Test
    void invalidAnswerDoesNotCreateNotification() throws Exception {
        User alice = createUser("Alice");
        User bob = createUser("Bob");
        long questionId = createQuestion(alice, "Valid question", "content");

        mockMvc.perform(post("/api/questions/{id}/answers", questionId)
                        .header("Authorization", bearer(bob))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"   \"}"))
                .andExpect(status().isBadRequest());

        assertEquals(0, notifications(alice, "all", 0, 20).get("totalElements").asInt());
    }

    // -------------------- helpers --------------------

    private User createUser(String name) {
        String email = "user." + UUID.randomUUID() + "@test.local";
        User user = userRepository.save(new User(name, email, passwordEncoder.encode("Password1!")));
        userIds.add(user.getId());
        return user;
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.generateToken(user.getEmail());
    }

    private long createQuestion(User owner, String title, String content) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/questions")
                        .header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new QuestionBody(title, content))))
                .andExpect(status().isCreated())
                .andReturn();
        long id = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        questionIds.add(id);
        return id;
    }

    private long answer(long questionId, User author, String content) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/questions/{id}/answers", questionId)
                        .header("Authorization", bearer(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ContentBody(content))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private long comment(long questionId, User author, String content, Long parentId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/questions/{id}/comments", questionId)
                        .header("Authorization", bearer(author))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CommentBody(content, parentId))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private void vote(long answerId, User voter, int value) throws Exception {
        mockMvc.perform(put("/api/answers/{id}/vote", answerId)
                        .header("Authorization", bearer(voter))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VoteBody(value))))
                .andExpect(status().isOk());
    }

    private void follow(long questionId, User follower) throws Exception {
        mockMvc.perform(post("/api/questions/{id}/follow", questionId)
                        .header("Authorization", bearer(follower)))
                .andExpect(status().isOk());
    }

    private int countType(User user, String type) throws Exception {
        int count = 0;
        for (JsonNode item : notifications(user, "all", 0, 50).get("items")) {
            if (type.equals(item.get("type").asText())) count++;
        }
        return count;
    }

    private JsonNode notifications(User user, String filter, int page, int size) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/notifications")
                        .param("filter", filter)
                        .param("page", String.valueOf(page))
                        .param("size", String.valueOf(size))
                        .header("Authorization", bearer(user)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private long unreadCount(User user) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/notifications/unread-count")
                        .header("Authorization", bearer(user)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("count").asLong();
    }

    private record QuestionBody(String title, String content) {
    }

    private record ContentBody(String content) {
    }

    private record CommentBody(String content, Long parentId) {
    }

    private record VoteBody(int value) {
    }
}
