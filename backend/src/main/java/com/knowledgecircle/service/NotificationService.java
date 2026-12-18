package com.knowledgecircle.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledgecircle.dto.NotificationActorResponse;
import com.knowledgecircle.dto.NotificationPageResponse;
import com.knowledgecircle.dto.NotificationQuestionResponse;
import com.knowledgecircle.dto.NotificationResponse;
import com.knowledgecircle.entity.Notification;
import com.knowledgecircle.entity.NotificationType;
import com.knowledgecircle.entity.Question;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.exception.NotificationForbiddenException;
import com.knowledgecircle.exception.NotificationNotFoundException;
import com.knowledgecircle.repository.NotificationRepository;
import com.knowledgecircle.repository.QuestionRepository;
import com.knowledgecircle.repository.UserRepository;

/**
 * Central notification logic.
 * Creating a notification runs inside the transaction of the action that
 * caused it, so a failed action never leaves a notification behind.
 * This is the single place to add push delivery (for example Firebase Cloud
 * Messaging) in a later phase.
 */
@Service
public class NotificationService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final QuestionRepository questionRepository;

    public NotificationService(NotificationRepository notificationRepository,
                               UserRepository userRepository,
                               QuestionRepository questionRepository) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.questionRepository = questionRepository;
    }

    /**
     * Creates one notification. The recipient never gets a notification for
     * their own action. Nothing is saved when the recipient or actor is missing.
     */
    public void notify(NotificationType type,
                       Long recipientId,
                       Long actorId,
                       Long questionId,
                       Long answerId,
                       Long commentId) {
        if (type == null || recipientId == null || actorId == null) {
            return;
        }
        if (recipientId.equals(actorId)) {
            return;
        }

        Notification notification = new Notification();
        notification.setType(type);
        notification.setRecipient(userRepository.getReferenceById(recipientId));
        notification.setActor(userRepository.getReferenceById(actorId));
        notification.setQuestionId(questionId);
        notification.setAnswerId(answerId);
        notification.setCommentId(commentId);
        notification.setRead(false);
        notificationRepository.save(notification);

        // Future phase: send an FCM push here after the transaction commits.
    }

    /** Notifications of one user, newest first, with pagination and a read filter. */
    @Transactional(readOnly = true)
    public NotificationPageResponse list(User recipient, String filter, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = size < 1 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(
                safePage,
                safeSize,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));

        String mode = filter == null ? "" : filter.trim().toLowerCase();
        Page<Notification> result;
        if ("unread".equals(mode)) {
            result = notificationRepository.findUnreadByRecipientId(recipient.getId(), pageable);
        } else if ("read".equals(mode)) {
            result = notificationRepository.findReadByRecipientId(recipient.getId(), pageable);
        } else {
            result = notificationRepository.findByRecipientId(recipient.getId(), pageable);
        }

        List<Notification> notifications = result.getContent();
        Map<Long, Question> questions = loadQuestions(notifications);

        List<NotificationResponse> items = notifications.stream()
                .map(notification -> toResponse(notification, questions))
                .toList();

        return new NotificationPageResponse(
                items,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.hasNext());
    }

    @Transactional(readOnly = true)
    public long unreadCount(User recipient) {
        return notificationRepository.countUnreadByRecipientId(recipient.getId());
    }

    /** Marks one notification as read. Only the recipient may do this. */
    @Transactional
    public NotificationResponse markRead(Long notificationId, User recipient) {
        Notification notification = notificationRepository.findWithActorById(notificationId)
                .orElseThrow(() -> new NotificationNotFoundException(notificationId));

        if (!notification.getRecipient().getId().equals(recipient.getId())) {
            throw new NotificationForbiddenException();
        }

        if (!notification.isRead()) {
            notification.setRead(true);
            notification = notificationRepository.saveAndFlush(notification);
        }

        return toResponse(notification, loadQuestions(List.of(notification)));
    }

    /** Marks every unread notification of the authenticated user as read. */
    @Transactional
    public int markAllRead(User recipient) {
        return notificationRepository.markAllReadByRecipientId(recipient.getId());
    }

    /** Deletes one notification. Only the recipient may do this. */
    @Transactional
    public void delete(Long notificationId, User recipient) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotificationNotFoundException(notificationId));

        if (!notification.getRecipient().getId().equals(recipient.getId())) {
            throw new NotificationForbiddenException();
        }

        notificationRepository.delete(notification);
    }

    /** Removes notifications of a question that is being deleted. */
    public void deleteForQuestion(Long questionId) {
        notificationRepository.deleteByQuestionId(questionId);
    }

    private Map<Long, Question> loadQuestions(List<Notification> notifications) {
        List<Long> questionIds = notifications.stream()
                .map(Notification::getQuestionId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (questionIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, Question> byId = new HashMap<>();
        for (Question question : questionRepository.findAllById(questionIds)) {
            byId.put(question.getId(), question);
        }
        return byId;
    }

    private NotificationResponse toResponse(Notification notification, Map<Long, Question> questions) {
        User actor = notification.getActor();
        Question question = notification.getQuestionId() == null
                ? null
                : questions.get(notification.getQuestionId());

        // On an anonymous question, the author is masked whenever they act on it
        // so no notification can link their real identity to the question.
        boolean hideActor = question != null
                && question.isAnonymous()
                && question.getUser().getId().equals(actor.getId());
        NotificationActorResponse actorResponse = hideActor
                ? new NotificationActorResponse(
                        null, QuestionService.ANONYMOUS_AUTHOR_NAME, null, true)
                : new NotificationActorResponse(
                        actor.getId(), actor.getName(), actor.getProfilePicture(), false);

        return new NotificationResponse(
                notification.getId(),
                notification.getType().name(),
                actorResponse,
                notification.getType().actionPhrase(),
                question == null ? null : new NotificationQuestionResponse(question.getId(), question.getTitle()),
                notification.getAnswerId(),
                notification.getCommentId(),
                notification.isRead(),
                notification.getCreatedAt());
    }
}
