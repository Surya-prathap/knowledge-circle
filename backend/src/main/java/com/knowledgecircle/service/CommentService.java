package com.knowledgecircle.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledgecircle.dto.CommentRequest;
import com.knowledgecircle.dto.CommentResponse;
import com.knowledgecircle.entity.Comment;
import com.knowledgecircle.entity.Question;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.exception.CommentForbiddenException;
import com.knowledgecircle.exception.CommentNotFoundException;
import com.knowledgecircle.exception.CommentReplyNotAllowedException;
import com.knowledgecircle.exception.QuestionNotFoundException;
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

    public CommentService(CommentRepository commentRepository, QuestionRepository questionRepository) {
        this.commentRepository = commentRepository;
        this.questionRepository = questionRepository;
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
