package com.knowledgecircle.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledgecircle.dto.CommentRequest;
import com.knowledgecircle.dto.CommentResponse;
import com.knowledgecircle.entity.Answer;
import com.knowledgecircle.entity.Comment;
import com.knowledgecircle.entity.NotificationType;
import com.knowledgecircle.entity.Question;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.exception.CommentForbiddenException;
import com.knowledgecircle.exception.CommentNotFoundException;
import com.knowledgecircle.exception.CommentReplyNotAllowedException;
import com.knowledgecircle.exception.QuestionNotFoundException;
import com.knowledgecircle.repository.AnswerRepository;
import com.knowledgecircle.repository.CommentRepository;
import com.knowledgecircle.repository.QuestionRepository;

/**
 * Comment and reply logic.
 * The author is always the authenticated user, never a value from the request.
 */
@Service
public class CommentService {

    private final CommentRepository commentRepository;
    private final QuestionRepository questionRepository;
    private final AnswerRepository answerRepository;
    private final NotificationService notificationService;

    public CommentService(CommentRepository commentRepository,
                          QuestionRepository questionRepository,
                          AnswerRepository answerRepository,
                          NotificationService notificationService) {
        this.commentRepository = commentRepository;
        this.questionRepository = questionRepository;
        this.answerRepository = answerRepository;
        this.notificationService = notificationService;
    }

    @Transactional
    public CommentResponse create(Long questionId, CommentRequest request, User author) {
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new QuestionNotFoundException(questionId));

        Comment parent = null;
        if (request.parentId() != null) {
            parent = commentRepository.findById(request.parentId())
                    .orElseThrow(() -> new CommentNotFoundException(request.parentId()));

            if (!parent.getQuestion().getId().equals(questionId)) {
                throw new CommentNotFoundException(request.parentId());
            }

            if (parent.getParent() != null) {
                throw new CommentReplyNotAllowedException();
            }
        }

        Comment comment = new Comment(request.content().trim(), author, question, parent);
        Comment saved = commentRepository.save(comment);

        if (parent != null) {
            // A reply notifies the author of the parent comment.
            notificationService.notify(
                    NotificationType.REPLY_TO_COMMENT,
                    parent.getUser().getId(),
                    author.getId(),
                    questionId,
                    null,
                    saved.getId());
        } else {
            // Comments belong to a question. Notify each user who answered it, once per comment.
            Map<Long, Long> answerIdByAuthor = new LinkedHashMap<>();
            for (Answer answer : answerRepository.findByQuestionIdOrderByCreatedAtAsc(questionId)) {
                answerIdByAuthor.putIfAbsent(answer.getUser().getId(), answer.getId());
            }
            for (Map.Entry<Long, Long> entry : answerIdByAuthor.entrySet()) {
                notificationService.notify(
                        NotificationType.COMMENT_ON_ANSWER,
                        entry.getKey(),
                        author.getId(),
                        questionId,
                        entry.getValue(),
                        saved.getId());
            }
        }

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<CommentResponse> findByQuestion(Long questionId) {
        if (!questionRepository.existsById(questionId)) {
            throw new QuestionNotFoundException(questionId);
        }

        return commentRepository.findByQuestionIdOrderByCreatedAtAsc(questionId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public CommentResponse update(Long commentId, CommentRequest request, User user) {
        Comment comment = findOwned(commentId, user);

        comment.setContent(request.content().trim());

        // Flush now so @PreUpdate fills updatedAt before the response is built.
        Comment saved = commentRepository.saveAndFlush(comment);

        return toResponse(saved);
    }

    @Transactional
    public void delete(Long commentId, User user) {
        Comment comment = findOwned(commentId, user);
        // Replies belong to the parent comment, so remove them first.
        commentRepository.deleteByParentId(commentId);
        commentRepository.delete(comment);
    }

    /** Loads the comment, or fails with 404 (missing) or 403 (not the author). */
    private Comment findOwned(Long commentId, User user) {
        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new CommentNotFoundException(commentId));

        if (!comment.getUser().getId().equals(user.getId())) {
            throw new CommentForbiddenException();
        }

        return comment;
    }

    private CommentResponse toResponse(Comment comment) {
        User author = comment.getUser();
        Comment parent = comment.getParent();
        return new CommentResponse(
                comment.getId(),
                comment.getContent(),
                comment.getCreatedAt(),
                comment.getUpdatedAt(),
                parent == null ? null : parent.getId(),
                author.getId(),
                author.getName());
    }
}
