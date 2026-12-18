package com.knowledgecircle.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.knowledgecircle.entity.Answer;

/**
 * Database access for answers.
 * Spring Data JPA writes the queries from the method names.
 */
public interface AnswerRepository extends JpaRepository<Answer, Long> {

    List<Answer> findByQuestionIdOrderByCreatedAtAsc(Long questionId);

    /** Removes all answers of one question. Used when the question is deleted. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Answer a where a.question.id = :questionId")
    void deleteByQuestionId(@Param("questionId") Long questionId);

    /** Clears the accepted flag on every answer of a question. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Answer a set a.accepted = false where a.question.id = :questionId")
    void clearAccepted(@Param("questionId") Long questionId);

    /** Sets the accepted flag on one answer. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Answer a set a.accepted = true where a.id = :answerId")
    void markAccepted(@Param("answerId") Long answerId);

    /** Clears the accepted flag on one answer. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Answer a set a.accepted = false where a.id = :answerId")
    void unmarkAccepted(@Param("answerId") Long answerId);
}
