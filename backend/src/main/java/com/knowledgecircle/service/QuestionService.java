package com.knowledgecircle.service;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledgecircle.dto.AttachmentResponse;
import com.knowledgecircle.dto.FollowResponse;
import com.knowledgecircle.dto.QuestionRequest;
import com.knowledgecircle.dto.QuestionResponse;
import com.knowledgecircle.dto.VoteResponse;
import com.knowledgecircle.entity.Question;
import com.knowledgecircle.entity.QuestionFollow;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.exception.QuestionForbiddenException;
import com.knowledgecircle.exception.QuestionNotFoundException;
import com.knowledgecircle.repository.QuestionFollowRepository;
import com.knowledgecircle.repository.QuestionRepository;
import com.knowledgecircle.repository.VoteRepository;

/**
 * Question logic.
 * The author is always the authenticated user, never a value from the request.
 */
@Service
public class QuestionService {

    private final QuestionRepository questionRepository;
    private final VoteRepository voteRepository;
    private final QuestionFollowRepository followRepository;
    private final VoteService voteService;
    private final AttachmentService attachmentService;

    public QuestionService(QuestionRepository questionRepository,
                           VoteRepository voteRepository,
                           QuestionFollowRepository followRepository,
                           VoteService voteService,
                           AttachmentService attachmentService) {
        this.questionRepository = questionRepository;
        this.voteRepository = voteRepository;
        this.followRepository = followRepository;
        this.voteService = voteService;
        this.attachmentService = attachmentService;
    }

    public QuestionResponse create(QuestionRequest request, User author) {
        Question question = new Question(
                request.title().trim(),
                request.content().trim(),
                author);

        Question saved = questionRepository.save(question);

        return toResponse(saved, author);
    }

    /** Lists questions. Optional search matches title or content. sort is "newest" or "oldest". */
    @Transactional(readOnly = true)
    public List<QuestionResponse> findAll(User user, String search, String sort) {
        Sort order = "oldest".equalsIgnoreCase(sort)
                ? Sort.by(Sort.Direction.ASC, "createdAt")
                : Sort.by(Sort.Direction.DESC, "createdAt");

        String keyword = search == null ? "" : search.trim();
        List<Question> questions = keyword.isEmpty()
                ? questionRepository.findAll(order)
                : questionRepository
                        .findByTitleContainingIgnoreCaseOrContentContainingIgnoreCase(keyword, keyword, order);

        return questions.stream()
                .map(question -> toResponse(question, user))
                .toList();
    }

    @Transactional(readOnly = true)
    public QuestionResponse findById(Long id, User user) {
        Question question = questionRepository.findById(id)
                .orElseThrow(() -> new QuestionNotFoundException(id));
        return toResponse(question, user);
    }

    @Transactional
    public QuestionResponse update(Long id, QuestionRequest request, User user) {
        Question question = findOwned(id, user);

        question.setTitle(request.title().trim());
        question.setContent(request.content().trim());

        // Flush now so @PreUpdate fills updatedAt before the response is built.
        Question saved = questionRepository.saveAndFlush(question);

        return toResponse(saved, user);
    }

    @Transactional
    public void delete(Long id, User user) {
        Question question = findOwned(id, user);
        List<String> attachmentFiles = attachmentService.removeAllForQuestion(id);
        voteRepository.deleteByQuestionId(id);
        followRepository.deleteByQuestionId(id);
        questionRepository.delete(question);
        // Flush first so the database delete is final before the files are removed.
        questionRepository.flush();
        attachmentService.deleteStoredFiles(attachmentFiles);
    }

    /** Follows a question. Following twice does nothing and does not add a row. */
    @Transactional
    public FollowResponse follow(Long questionId, User user) {
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new QuestionNotFoundException(questionId));

        if (!followRepository.existsByUserIdAndQuestionId(user.getId(), questionId)) {
            followRepository.save(new QuestionFollow(user, question));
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
        return followRepository.findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(QuestionFollow::getQuestion)
                .map(question -> toResponse(question, user))
                .toList();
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

    private QuestionResponse toResponse(Question question, User viewer) {
        User author = question.getUser();
        VoteResponse votes = voteService.questionVoteResponse(question.getId(), viewer);
        List<AttachmentResponse> attachments = attachmentService.findByQuestion(question.getId());
        return new QuestionResponse(
                question.getId(),
                question.getTitle(),
                question.getContent(),
                question.getCreatedAt(),
                question.getUpdatedAt(),
                author.getId(),
                author.getName(),
                votes.upvotes(),
                votes.downvotes(),
                votes.userVote(),
                followRepository.existsByUserIdAndQuestionId(viewer.getId(), question.getId()),
                attachments);
    }
}
