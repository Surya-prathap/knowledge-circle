package com.knowledgecircle.repository;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.knowledgecircle.entity.Question;

/**
 * Database access for questions.
 * Spring Data JPA writes the queries from the method names.
 */
public interface QuestionRepository extends JpaRepository<Question, Long> {

    List<Question> findByUserId(Long userId);

    List<Question> findAllByOrderByCreatedAtDesc();

    /** Finds every question and loads its author and tags in the same query. */
    @Query("select distinct q from Question q join fetch q.user left join fetch q.tags")
    List<Question> findAllWithAuthor();

    /** Removes the tag links of one question. The tags themselves stay in the tags table. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "delete from question_tags where question_id = :questionId", nativeQuery = true)
    void deleteTagLinksByQuestionId(@Param("questionId") Long questionId);

    /** Finds questions whose title or content contains the keyword, ignoring case. */
    List<Question> findByTitleContainingIgnoreCaseOrContentContainingIgnoreCase(
            String title,
            String content,
            Sort sort);
}
