package com.knowledgecircle.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.knowledgecircle.entity.Comment;

/**
 * Database access for comments and replies.
 */
public interface CommentRepository extends JpaRepository<Comment, Long> {

    List<Comment> findByQuestionIdOrderByCreatedAtAsc(Long questionId);

    void deleteByParentId(Long parentId);
}
