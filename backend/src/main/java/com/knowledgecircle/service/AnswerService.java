package com.knowledgecircle.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledgecircle.dto.AnswerRequest;
import com.knowledgecircle.dto.AnswerResponse;
import com.knowledgecircle.entity.Answer;
import com.knowledgecircle.entity.Question;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.exception.AnswerForbiddenException;
import com.knowledgecircle.exception.AnswerNotFoundException;
import com.knowledgecircle.exception.QuestionForbiddenException;
import com.knowledgecircle.exception.QuestionNotFoundException;
import com.knowledgecircle.repository.AnswerRepository;
import com.knowledgecircle.repository.QuestionRepository;

/**
 * Answer logic.
 * The author is always the authenticated user, never a value from the request.
 */
@Service
public class AnswerService {

    private final AnswerRepository answerRepository;
    private final QuestionRepository questionRepository;

    public AnswerService(AnswerRepository answerRepository, QuestionRepository questionRepository) {
        this.answerRepository = answerRepository;
        this.questionRepository = questionRepository;
    }

    @Transactional
    public AnswerResponse create(Long questionId, AnswerRequest request, User author) {
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new QuestionNotFoundException(questionId));

        Answer answer = new Answer(request.content().trim(), author, question);
        Answer saved = answerRepository.save(answer);

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<AnswerResponse> findByQuestion(Long questionId) {
        if (!questionRepository.existsById(questionId)) {
            throw new QuestionNotFoundException(questionId);
        }

        return answerRepository.findByQuestionIdOrderByCreatedAtAsc(questionId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AnswerResponse update(Long answerId, AnswerRequest request, User user) {
        Answer answer = findOwned(answerId, user);

        answer.setContent(request.content().trim());

        // Flush now so @PreUpdate fills updatedAt before the response is built.
        Answer saved = answerRepository.saveAndFlush(answer);

        return toResponse(saved);
    }

    @Transactional
    public void delete(Long answerId, User user) {
        Answer answer = findOwned(answerId, user);
        answerRepository.delete(answer);
    }

    /**
     * Accepts one answer for a question. Only the question owner can do this.
     * Any answer accepted before is cleared, so a question has at most one accepted answer.
     */
    @Transactional
    public AnswerResponse accept(Long questionId, Long answerId, User user) {
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new QuestionNotFoundException(questionId));

        if (!question.getUser().getId().equals(user.getId())) {
            throw new QuestionForbiddenException();
        }

        Answer answer = answerRepository.findById(answerId)
                .orElseThrow(() -> new AnswerNotFoundException(answerId));

        if (!answer.getQuestion().getId().equals(questionId)) {
            throw new AnswerNotFoundException(answerId);
        }

        // Bulk updates keep updatedAt unchanged: accepting is not an edit.
        answerRepository.clearAccepted(questionId);
        answerRepository.markAccepted(answerId);

        Answer accepted = answerRepository.findById(answerId)
                .orElseThrow(() -> new AnswerNotFoundException(answerId));
        return toResponse(accepted);
    }

    /** Removes the accepted status from an answer. Only the question owner can do this. */
    @Transactional
    public AnswerResponse unaccept(Long questionId, Long answerId, User user) {
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new QuestionNotFoundException(questionId));

        if (!question.getUser().getId().equals(user.getId())) {
            throw new QuestionForbiddenException();
        }

        Answer answer = answerRepository.findById(answerId)
                .orElseThrow(() -> new AnswerNotFoundException(answerId));

        if (!answer.getQuestion().getId().equals(questionId)) {
            throw new AnswerNotFoundException(answerId);
        }

        answerRepository.unmarkAccepted(answerId);

        Answer updated = answerRepository.findById(answerId)
                .orElseThrow(() -> new AnswerNotFoundException(answerId));
        return toResponse(updated);
    }

    /** Loads the answer, or fails with 404 (missing) or 403 (not the author). */
    private Answer findOwned(Long answerId, User user) {
        Answer answer = answerRepository.findById(answerId)
                .orElseThrow(() -> new AnswerNotFoundException(answerId));

        if (!answer.getUser().getId().equals(user.getId())) {
            throw new AnswerForbiddenException();
        }

        return answer;
    }

    private AnswerResponse toResponse(Answer answer) {
        User author = answer.getUser();
        return new AnswerResponse(
                answer.getId(),
                answer.getContent(),
                answer.getCreatedAt(),
                answer.getUpdatedAt(),
                answer.isAccepted(),
                author.getId(),
                author.getName());
    }
}
