package com.knowledgecircle.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledgecircle.dto.QuestionRequest;
import com.knowledgecircle.dto.QuestionResponse;
import com.knowledgecircle.entity.Question;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.exception.QuestionForbiddenException;
import com.knowledgecircle.exception.QuestionNotFoundException;
import com.knowledgecircle.repository.QuestionRepository;

/**
 * Question logic.
 * The author is always the authenticated user, never a value from the request.
 */
@Service
public class QuestionService {

    private final QuestionRepository questionRepository;

    public QuestionService(QuestionRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    public QuestionResponse create(QuestionRequest request, User author) {
        Question question = new Question(
                request.title().trim(),
                request.content().trim(),
                author);

        Question saved = questionRepository.save(question);

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<QuestionResponse> findAll() {
        return questionRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public QuestionResponse findById(Long id) {
        Question question = questionRepository.findById(id)
                .orElseThrow(() -> new QuestionNotFoundException(id));
        return toResponse(question);
    }

    @Transactional
    public QuestionResponse update(Long id, QuestionRequest request, User user) {
        Question question = findOwned(id, user);

        question.setTitle(request.title().trim());
        question.setContent(request.content().trim());

        // Flush now so @PreUpdate fills updatedAt before the response is built.
        Question saved = questionRepository.saveAndFlush(question);

        return toResponse(saved);
    }

    @Transactional
    public void delete(Long id, User user) {
        Question question = findOwned(id, user);
        questionRepository.delete(question);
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

    private QuestionResponse toResponse(Question question) {
        User author = question.getUser();
        return new QuestionResponse(
                question.getId(),
                question.getTitle(),
                question.getContent(),
                question.getCreatedAt(),
                question.getUpdatedAt(),
                author.getId(),
                author.getName());
    }
}
