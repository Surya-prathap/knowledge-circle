package com.knowledgecircle.service;

import org.springframework.stereotype.Service;

import com.knowledgecircle.dto.QuestionRequest;
import com.knowledgecircle.dto.QuestionResponse;
import com.knowledgecircle.entity.Question;
import com.knowledgecircle.entity.User;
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

        return new QuestionResponse(
                saved.getId(),
                saved.getTitle(),
                saved.getContent(),
                saved.getCreatedAt(),
                saved.getUpdatedAt(),
                author.getId(),
                author.getName());
    }
}
