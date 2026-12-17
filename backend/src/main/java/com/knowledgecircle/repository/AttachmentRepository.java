package com.knowledgecircle.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.knowledgecircle.entity.Attachment;

/**
 * Database access for question attachments.
 */
public interface AttachmentRepository extends JpaRepository<Attachment, Long> {

    List<Attachment> findByQuestionIdOrderByCreatedAtAscIdAsc(Long questionId);

    Optional<Attachment> findByIdAndQuestionId(Long id, Long questionId);

    void deleteByQuestionId(Long questionId);
}
