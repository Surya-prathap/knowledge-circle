package com.knowledgecircle.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.knowledgecircle.entity.Comment;

/**
 * Database access for comments and replies.
 */
public interface CommentRepository extends JpaRepository<Comment, Long> {

    List<Comment> findByQuestionIdOrderByCreatedAtAsc(Long questionId);

    void deleteByParentId(Long parentId);

    /** Removes the comments with the given ids. Used when a question is deleted. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Comment c where c.id in :ids")
    void deleteByIds(@Param("ids") List<Long> ids);
}
