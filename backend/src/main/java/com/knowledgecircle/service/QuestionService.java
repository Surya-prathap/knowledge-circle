package com.knowledgecircle.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.knowledgecircle.dto.AttachmentResponse;
import com.knowledgecircle.dto.FollowResponse;
import com.knowledgecircle.dto.QuestionRequest;
import com.knowledgecircle.dto.QuestionResponse;
import com.knowledgecircle.dto.SearchResultResponse;
import com.knowledgecircle.dto.TagResponse;
import com.knowledgecircle.dto.VoteResponse;
import com.knowledgecircle.entity.Answer;
import com.knowledgecircle.entity.Comment;
import com.knowledgecircle.entity.NotificationType;
import com.knowledgecircle.entity.Question;
import com.knowledgecircle.entity.QuestionFollow;
import com.knowledgecircle.entity.Tag;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.entity.Vote;
import com.knowledgecircle.exception.QuestionForbiddenException;
import com.knowledgecircle.exception.QuestionNotFoundException;
import com.knowledgecircle.repository.AnswerRepository;
import com.knowledgecircle.repository.CommentRepository;
import com.knowledgecircle.repository.QuestionFollowRepository;
import com.knowledgecircle.repository.QuestionRepository;
import com.knowledgecircle.repository.VoteRepository;

/**
 * Question logic.
 * The author is always the authenticated user, never a value from the request.
 */
@Service
public class QuestionService {

    /** Public name shown for every anonymous question. */
    public static final String ANONYMOUS_AUTHOR_NAME = "Anonymous User";

    private final QuestionRepository questionRepository;
    private final AnswerRepository answerRepository;
    private final CommentRepository commentRepository;
    private final VoteRepository voteRepository;
    private final QuestionFollowRepository followRepository;
    private final VoteService voteService;
    private final AttachmentService attachmentService;
    private final QuestionSearchService questionSearchService;
    private final TagService tagService;
    private final NotificationService notificationService;

    public QuestionService(QuestionRepository questionRepository,
                           AnswerRepository answerRepository,
                           CommentRepository commentRepository,
                           VoteRepository voteRepository,
                           QuestionFollowRepository followRepository,
                           VoteService voteService,
                           AttachmentService attachmentService,
                           QuestionSearchService questionSearchService,
                           TagService tagService,
                           NotificationService notificationService) {
        this.questionRepository = questionRepository;
        this.answerRepository = answerRepository;
        this.commentRepository = commentRepository;
        this.voteRepository = voteRepository;
        this.followRepository = followRepository;
        this.voteService = voteService;
        this.attachmentService = attachmentService;
        this.questionSearchService = questionSearchService;
        this.tagService = tagService;
        this.notificationService = notificationService;
    }

    // READ_COMMITTED lets this transaction see new tags committed by TagCreationService.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QuestionResponse create(QuestionRequest request, User author) {
        // Resolve tags first so a bad tag rejects the whole request before any row is written.
        List<Tag> tags = tagService.resolveTags(request.tags());
        Question question = new Question(
                request.title().trim(),
                request.content().trim(),
                author);
        question.setAnonymous(Boolean.TRUE.equals(request.anonymous()));
        question.setTags(new LinkedHashSet<>(tags));

        Question saved = questionRepository.save(question);

        return toResponse(saved, author);
    }

    /**
     * Lists questions. An empty search keeps date sorting. A search is ranked by relevance,
     * then by the chosen date order. sort is "newest" or "oldest".
     */
    @Transactional(readOnly = true)
    public List<QuestionResponse> findAll(User user, String search, String sort) {
        return findAll(user, search, sort, "all");
    }

    /** Lists questions filtered by scope: "mine", "others", or all when empty. */
    @Transactional(readOnly = true)
    public List<QuestionResponse> findAll(User user, String search, String sort, String scope) {
        return findAll(user, search, sort, scope, List.of());
    }

    /** Lists questions filtered by scope and tag keys (questions must have every tag). */
    @Transactional(readOnly = true)
    public List<QuestionResponse> findAll(User user, String search, String sort, String scope,
                                          List<String> tagKeys) {
        return toResponses(
                questionSearchService.search(search, sort, user.getId(), scope, tagKeys), user);
    }

    /** Questions that have one tag, with the same search, sort, scope and tag options. */
    @Transactional(readOnly = true)
    public List<QuestionResponse> findByTag(Long tagId, User user, String search, String sort,
                                            String scope, List<String> tagKeys) {
        String tagKey = tagService.requireTag(tagId).getNormalizedName();
        List<String> keys = new ArrayList<>();
        keys.add(tagKey);
        for (String key : tagKeys) {
            if (!key.equals(tagKey)) {
                keys.add(key);
            }
        }
        return findAll(user, search, sort, scope, keys);
    }

    /** Questions related to one question, best match first. 404 when the question is missing. */
    @Transactional(readOnly = true)
    public List<QuestionResponse> findRelated(Long id, int limit, User user) {
        return toResponses(questionSearchService.findRelated(id, limit), user);
    }

    /** Smart search results, each with related questions. */
    @Transactional(readOnly = true)
    public List<SearchResultResponse> searchWithRelated(User user, String query, Integer limit, String sort) {
        return searchWithRelated(user, query, limit, sort, "all");
    }

    /** Smart search results filtered by scope: "mine", "others", or all when empty. */
    @Transactional(readOnly = true)
    public List<SearchResultResponse> searchWithRelated(User user, String query, Integer limit,
                                                        String sort, String scope) {
        return searchWithRelated(user, query, limit, sort, scope, List.of());
    }

    /** Smart search results filtered by scope and tag keys. */
    @Transactional(readOnly = true)
    public List<SearchResultResponse> searchWithRelated(User user, String query, Integer limit,
                                                        String sort, String scope,
                                                        List<String> tagKeys) {
        List<QuestionSearchService.SearchHit> hits =
                questionSearchService.searchWithRelated(
                        query, limit, sort, user.getId(), scope, tagKeys);
        if (hits.isEmpty()) {
            return List.of();
        }

        // Convert every question once so votes, follows and attachments need a fixed number of queries.
        Map<Long, Question> unique = new LinkedHashMap<>();
        for (QuestionSearchService.SearchHit hit : hits) {
            unique.putIfAbsent(hit.question().getId(), hit.question());
            for (Question related : hit.related()) {
                unique.putIfAbsent(related.getId(), related);
            }
        }

        Map<Long, QuestionResponse> responseById = new HashMap<>();
        for (QuestionResponse response : toResponses(new ArrayList<>(unique.values()), user)) {
            responseById.put(response.id(), response);
        }

        return hits.stream()
                .map(hit -> new SearchResultResponse(
                        responseById.get(hit.question().getId()),
                        hit.related().stream()
                                .map(related -> responseById.get(related.getId()))
                                .toList()))
                .toList();
    }

    @Transactional(readOnly = true)
    public QuestionResponse findById(Long id, User user) {
        Question question = questionRepository.findById(id)
                .orElseThrow(() -> new QuestionNotFoundException(id));
        return toResponse(question, user);
    }

    // READ_COMMITTED lets this transaction see new tags committed by TagCreationService.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QuestionResponse update(Long id, QuestionRequest request, User user) {
        Question question = findOwned(id, user);

        question.setTitle(request.title().trim());
        question.setContent(request.content().trim());
        // Editing always keeps the current anonymous status, so an anonymous
        // question can never be linked back to its author by an update.

        // A missing tags field keeps the current tags. An empty list removes them all.
        if (request.tags() != null) {
            List<Tag> tags = tagService.resolveTags(request.tags());
            question.setTags(new LinkedHashSet<>(tags));
        }

        // Flush now so @PreUpdate fills updatedAt before the response is built.
        Question saved = questionRepository.saveAndFlush(question);

        return toResponse(saved, user);
    }

    /**
     * Deletes a question and all rows that point to it, in an order that never
     * breaks a foreign key. The stored attachment files are removed only after
     * the database transaction commits.
     */
    @Transactional
    public void delete(Long id, User user) {
        // 404 when missing, 403 when not the owner. Nothing is changed on failure.
        findOwned(id, user);

        // 1. Votes on the answers of this question.
        List<Long> answerIds = answerRepository.findByQuestionIdOrderByCreatedAtAsc(id)
                .stream()
                .map(Answer::getId)
                .toList();
        if (!answerIds.isEmpty()) {
            voteRepository.deleteByAnswerIds(answerIds);
        }

        // 2. Votes on the question itself.
        voteRepository.deleteByQuestionId(id);

        // 3. Followers of the question.
        followRepository.deleteByQuestionId(id);

        // 4. Comments and their nested replies, deepest first.
        deleteComments(id);

        // 5. Answers.
        answerRepository.deleteByQuestionId(id);

        // 6. Attachment records. File names are kept for deletion after commit.
        List<String> attachmentFiles = attachmentService.removeAllForQuestion(id);

        // 7. Question-tag links. The shared tags stay available for other questions.
        questionRepository.deleteTagLinksByQuestionId(id);

        // 8. Notifications that point to this question.
        notificationService.deleteForQuestion(id);

        // 9. The question.
        questionRepository.deleteById(id);
        questionRepository.flush();

        deleteStoredFilesAfterCommit(attachmentFiles);
    }

    /**
     * Deletes all comments of a question. Replies are deleted before their parent
     * comments. The loop repeats so any depth of nested replies is handled.
     */
    private void deleteComments(Long questionId) {
        // Capture id -> parent id before the first bulk delete clears the persistence context.
        Map<Long, Long> parentById = new LinkedHashMap<>();
        for (Comment comment : commentRepository.findByQuestionIdOrderByCreatedAtAsc(questionId)) {
            parentById.put(comment.getId(), comment.getParent() == null ? null : comment.getParent().getId());
        }

        List<Long> remaining = new ArrayList<>(parentById.keySet());
        while (!remaining.isEmpty()) {
            Set<Long> parentIds = new HashSet<>();
            for (Long commentId : remaining) {
                Long parentId = parentById.get(commentId);
                if (parentId != null) {
                    parentIds.add(parentId);
                }
            }

            // A comment without children among the remaining rows is safe to delete.
            List<Long> leaves = remaining.stream()
                    .filter(commentId -> !parentIds.contains(commentId))
                    .toList();
            if (leaves.isEmpty()) {
                // Defensive fallback for an unexpected cycle: delete everything left.
                leaves = new ArrayList<>(remaining);
            }

            commentRepository.deleteByIds(leaves);
            Set<Long> leafIds = new HashSet<>(leaves);
            remaining.removeIf(leafIds::contains);
        }
    }

    /** Removes files only when the transaction commits. A rollback keeps every file. */
    private void deleteStoredFilesAfterCommit(List<String> storedNames) {
        if (storedNames.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    attachmentService.deleteStoredFiles(storedNames);
                }
            });
        } else {
            attachmentService.deleteStoredFiles(storedNames);
        }
    }

    /** Follows a question. Following twice does nothing and does not add a row. */
    @Transactional
    public FollowResponse follow(Long questionId, User user) {
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new QuestionNotFoundException(questionId));

        if (!followRepository.existsByUserIdAndQuestionId(user.getId(), questionId)) {
            followRepository.save(new QuestionFollow(user, question));
            notificationService.notify(
                    NotificationType.QUESTION_FOLLOWED,
                    question.getUser().getId(),
                    user.getId(),
                    questionId,
                    null,
                    null);
        }

        return new FollowResponse(true);
    }

    /** Unfollows a question. Unfollowing a question that is not followed does nothing. */
    @Transactional
    public FollowResponse unfollow(Long questionId, User user) {
        if (!questionRepository.existsById(questionId)) {
            throw new QuestionNotFoundException(questionId);
        }

        followRepository.findByUserIdAndQuestionId(user.getId(), questionId)
                .ifPresent(followRepository::delete);

        return new FollowResponse(false);
    }

    /** Questions followed by the user, most recently followed first. */
    @Transactional(readOnly = true)
    public List<QuestionResponse> findFollowed(User user) {
        return findFollowed(user, List.of());
    }

    /** Followed questions that have every selected tag. */
    @Transactional(readOnly = true)
    public List<QuestionResponse> findFollowed(User user, List<String> tagKeys) {
        Set<String> required = new HashSet<>();
        if (tagKeys != null) {
            for (String key : tagKeys) {
                String normalized = TagService.keyOf(key);
                if (!normalized.isEmpty()) {
                    required.add(normalized);
                }
            }
        }
        List<Question> questions = followRepository.findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(QuestionFollow::getQuestion)
                .filter(question -> {
                    if (required.isEmpty()) {
                        return true;
                    }
                    Set<String> own = new HashSet<>();
                    for (Tag tag : question.getTags()) {
                        own.add(tag.getNormalizedName());
                    }
                    return own.containsAll(required);
                })
                .toList();
        return toResponses(questions, user);
    }

    /** Loads the question, or fails with 404 (missing) or 403 (not the author). */
    private Question findOwned(Long id, User user) {
        Question question = questionRepository.findById(id)
                .orElseThrow(() -> new QuestionNotFoundException(id));

        if (!question.getUser().getId().equals(user.getId())) {
            throw new QuestionForbiddenException();
        }

        return question;
    }

    /**
     * Builds responses for several questions with a fixed number of queries:
     * one for votes, one for attachments and one for follow status.
     */
    private List<QuestionResponse> toResponses(List<Question> questions, User viewer) {
        if (questions.isEmpty()) {
            return List.of();
        }

        List<Long> questionIds = questions.stream()
                .map(Question::getId)
                .toList();

        Map<Long, long[]> voteCounts = new HashMap<>();
        Map<Long, Integer> userVotes = new HashMap<>();
        for (Vote vote : voteRepository.findByQuestionIdInWithUser(questionIds)) {
            Long questionId = vote.getQuestion().getId();
            long[] counts = voteCounts.computeIfAbsent(questionId, key -> new long[2]);
            if (vote.getValue() == 1) {
                counts[0]++;
            } else if (vote.getValue() == -1) {
                counts[1]++;
            }
            if (vote.getUser().getId().equals(viewer.getId())) {
                userVotes.put(questionId, vote.getValue());
            }
        }

        Map<Long, List<AttachmentResponse>> attachments = attachmentService.findByQuestions(questionIds);
        Set<Long> followed = new HashSet<>(
                followRepository.findFollowedQuestionIds(viewer.getId(), questionIds));

        return questions.stream()
                .map(question -> {
                    User author = question.getUser();
                    boolean anonymous = question.isAnonymous();
                    boolean ownedByViewer = author.getId().equals(viewer.getId());
                    long[] counts = voteCounts.getOrDefault(question.getId(), new long[2]);
                    return new QuestionResponse(
                            question.getId(),
                            question.getTitle(),
                            question.getContent(),
                            question.getCreatedAt(),
                            question.getUpdatedAt(),
                            anonymous ? null : author.getId(),
                            anonymous ? ANONYMOUS_AUTHOR_NAME : author.getName(),
                            anonymous,
                            ownedByViewer,
                            counts[0],
                            counts[1],
                            userVotes.getOrDefault(question.getId(), 0),
                            followed.contains(question.getId()),
                            attachments.getOrDefault(question.getId(), List.of()),
                            toTagResponses(question.getTags()));
                })
                .toList();
    }

    private QuestionResponse toResponse(Question question, User viewer) {
        User author = question.getUser();
        boolean anonymous = question.isAnonymous();
        VoteResponse votes = voteService.questionVoteResponse(question.getId(), viewer);
        List<AttachmentResponse> attachments = attachmentService.findByQuestion(question.getId());
        return new QuestionResponse(
                question.getId(),
                question.getTitle(),
                question.getContent(),
                question.getCreatedAt(),
                question.getUpdatedAt(),
                anonymous ? null : author.getId(),
                anonymous ? ANONYMOUS_AUTHOR_NAME : author.getName(),
                anonymous,
                author.getId().equals(viewer.getId()),
                votes.upvotes(),
                votes.downvotes(),
                votes.userVote(),
                followRepository.existsByUserIdAndQuestionId(viewer.getId(), question.getId()),
                attachments,
                toTagResponses(question.getTags()));
    }

    /** Tags sorted by name so every response shows them in the same order. */
    private static List<TagResponse> toTagResponses(Set<Tag> tags) {
        if (tags == null || tags.isEmpty()) {
            return List.of();
        }
        return tags.stream()
                .sorted(Comparator.comparing(Tag::getName, String.CASE_INSENSITIVE_ORDER))
                .map(tag -> new TagResponse(tag.getId(), tag.getName()))
                .toList();
    }
}
