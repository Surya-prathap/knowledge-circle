package com.knowledgecircle.repository;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import com.knowledgecircle.entity.Question;

/**
 * Database access for questions.
 * Spring Data JPA writes the queries from the method names.
 */
public interface QuestionRepository extends JpaRepository<Question, Long> {

    List<Question> findByUserId(Long userId);

    List<Question> findAllByOrderByCreatedAtDesc();

    /** Finds questions whose title or content contains the keyword, ignoring case. */
    List<Question> findByTitleContainingIgnoreCaseOrContentContainingIgnoreCase(
            String title,
            String content,
            Sort sort);
}
