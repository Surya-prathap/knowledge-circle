package com.knowledgecircle.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.knowledgecircle.entity.Vote;

/**
 * Database access for votes on questions and answers.
 */
public interface VoteRepository extends JpaRepository<Vote, Long> {

    Optional<Vote> findByUserIdAndQuestionId(Long userId, Long questionId);

    Optional<Vote> findByUserIdAndAnswerId(Long userId, Long answerId);

    long countByQuestionIdAndValue(Long questionId, int value);

    long countByAnswerIdAndValue(Long answerId, int value);

    /** Removes all votes for one question. Used when the question is deleted. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Vote v where v.question.id = :questionId")
    void deleteByQuestionId(@Param("questionId") Long questionId);

    /** Removes all votes for one answer. Used when the answer is deleted. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Vote v where v.answer.id = :answerId")
    void deleteByAnswerId(@Param("answerId") Long answerId);
}
