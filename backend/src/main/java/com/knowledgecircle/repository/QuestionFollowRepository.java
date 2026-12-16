package com.knowledgecircle.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.knowledgecircle.entity.QuestionFollow;

/**
 * Database access for question follows.
 */
public interface QuestionFollowRepository extends JpaRepository<QuestionFollow, Long> {

    boolean existsByUserIdAndQuestionId(Long userId, Long questionId);

    Optional<QuestionFollow> findByUserIdAndQuestionId(Long userId, Long questionId);

    List<QuestionFollow> findByUserIdOrderByCreatedAtDesc(Long userId);

    /** Removes all follows for one question. Used when the question is deleted. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from QuestionFollow f where f.question.id = :questionId")
    void deleteByQuestionId(@Param("questionId") Long questionId);
}
