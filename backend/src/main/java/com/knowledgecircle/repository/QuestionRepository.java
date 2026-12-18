package com.knowledgecircle.repository;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.knowledgecircle.entity.Question;

/**
 * Database access for questions.
 * Spring Data JPA writes the queries from the method names.
 */
public interface QuestionRepository extends JpaRepository<Question, Long> {

    List<Question> findByUserId(Long userId);

    List<Question> findAllByOrderByCreatedAtDesc();

    /** Finds every question and loads its author in the same query. */
    @Query("select q from Question q join fetch q.user")
    List<Question> findAllWithAuthor();

    /** Finds questions whose title or content contains the keyword, ignoring case. */
    List<Question> findByTitleContainingIgnoreCaseOrContentContainingIgnoreCase(
            String title,
            String content,
            Sort sort);
}
