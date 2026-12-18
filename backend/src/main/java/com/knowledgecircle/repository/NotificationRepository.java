package com.knowledgecircle.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.knowledgecircle.entity.Notification;

/**
 * Database access for notifications.
 * Queries load the actor in the same query to avoid one extra query per row.
 */
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    @EntityGraph(attributePaths = "actor")
    Page<Notification> findByRecipientId(Long recipientId, Pageable pageable);

    @EntityGraph(attributePaths = "actor")
    @Query("select n from Notification n where n.recipient.id = :recipientId and n.read = false")
    Page<Notification> findUnreadByRecipientId(@Param("recipientId") Long recipientId, Pageable pageable);

    @EntityGraph(attributePaths = "actor")
    @Query("select n from Notification n where n.recipient.id = :recipientId and n.read = true")
    Page<Notification> findReadByRecipientId(@Param("recipientId") Long recipientId, Pageable pageable);

    @EntityGraph(attributePaths = "actor")
    Optional<Notification> findByIdAndRecipientId(Long id, Long recipientId);

    @Query("select n from Notification n join fetch n.actor where n.id = :id")
    Optional<Notification> findWithActorById(@Param("id") Long id);

    @Query("select count(n) from Notification n where n.recipient.id = :recipientId and n.read = false")
    long countUnreadByRecipientId(@Param("recipientId") Long recipientId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Notification n set n.read = true "
            + "where n.recipient.id = :recipientId and n.read = false")
    int markAllReadByRecipientId(@Param("recipientId") Long recipientId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Notification n where n.questionId = :questionId")
    void deleteByQuestionId(@Param("questionId") Long questionId);
}
