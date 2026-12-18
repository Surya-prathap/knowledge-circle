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

    /** Questions followed by a user, with the question and its author loaded in the same query. */
    @Query("select distinct f from QuestionFollow f join fetch f.question q join fetch q.user "
            + "left join fetch q.tags where f.user.id = :userId order by f.createdAt desc")
    List<QuestionFollow> findByUserIdOrderByCreatedAtDesc(@Param("userId") Long userId);

    /** Ids of followed questions among the given question ids. */
    @Query("select f.question.id from QuestionFollow f "
            + "where f.user.id = :userId and f.question.id in :questionIds")
    List<Long> findFollowedQuestionIds(@Param("userId") Long userId,
                                       @Param("questionIds") List<Long> questionIds);

    /** Ids of users who follow a question. */
    @Query("select f.user.id from QuestionFollow f where f.question.id = :questionId")
    List<Long> findFollowerIdsByQuestionId(@Param("questionId") Long questionId);

    /** Removes all follows for one question. Used when the question is deleted. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from QuestionFollow f where f.question.id = :questionId")
    void deleteByQuestionId(@Param("questionId") Long questionId);
}
