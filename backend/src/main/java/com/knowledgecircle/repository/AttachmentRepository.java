package com.knowledgecircle.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.knowledgecircle.entity.Attachment;

/**
 * Database access for question attachments.
 */
public interface AttachmentRepository extends JpaRepository<Attachment, Long> {

    List<Attachment> findByQuestionIdOrderByCreatedAtAscIdAsc(Long questionId);

    /** Attachments of several questions with their question loaded, ordered like the single-question query. */
    @Query("select a from Attachment a join fetch a.question where a.question.id in :questionIds "
            + "order by a.createdAt asc, a.id asc")
    List<Attachment> findByQuestionIdsWithQuestion(@Param("questionIds") List<Long> questionIds);

    Optional<Attachment> findByIdAndQuestionId(Long id, Long questionId);

    void deleteByQuestionId(Long questionId);
}
