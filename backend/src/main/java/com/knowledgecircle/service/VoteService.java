package com.knowledgecircle.service;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.knowledgecircle.dto.VoteResponse;
import com.knowledgecircle.entity.Answer;
import com.knowledgecircle.entity.NotificationType;
import com.knowledgecircle.entity.Question;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.entity.Vote;
import com.knowledgecircle.exception.AnswerNotFoundException;
import com.knowledgecircle.exception.InvalidVoteException;
import com.knowledgecircle.exception.QuestionNotFoundException;
import com.knowledgecircle.exception.VoteForbiddenException;
import com.knowledgecircle.repository.AnswerRepository;
import com.knowledgecircle.repository.QuestionRepository;
import com.knowledgecircle.repository.VoteRepository;

/**
 * Vote logic for questions and answers.
 * One user has at most one vote per item. A new vote replaces the old one.
 */
@Service
public class VoteService {

    private final VoteRepository voteRepository;
    private final QuestionRepository questionRepository;
    private final AnswerRepository answerRepository;
    private final NotificationService notificationService;

    public VoteService(VoteRepository voteRepository,
                       QuestionRepository questionRepository,
                       AnswerRepository answerRepository,
                       NotificationService notificationService) {
        this.voteRepository = voteRepository;
        this.questionRepository = questionRepository;
        this.answerRepository = answerRepository;
        this.notificationService = notificationService;
    }

    @Transactional
    public VoteResponse voteOnQuestion(Long questionId, Integer value, User user) {
        int voteValue = checkValue(value);

        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new QuestionNotFoundException(questionId));

        if (question.getUser().getId().equals(user.getId())) {
            throw new VoteForbiddenException();
        }

        Optional<Vote> existing = voteRepository.findByUserIdAndQuestionId(user.getId(), questionId);
        int previousValue = existing.map(Vote::getValue).orElse(0);
        Vote vote = existing.orElseGet(() -> new Vote(voteValue, user, question, null));
        vote.setValue(voteValue);
        voteRepository.saveAndFlush(vote);

        // Notify only when the vote really changes to a new direction.
        if (voteValue != previousValue) {
            notificationService.notify(
                    voteValue == 1
                            ? NotificationType.QUESTION_UPVOTED
                            : NotificationType.QUESTION_DOWNVOTED,
                    question.getUser().getId(),
                    user.getId(),
                    questionId,
                    null,
                    null);
        }

        return questionVoteResponse(questionId, user);
    }

    @Transactional
    public VoteResponse removeQuestionVote(Long questionId, User user) {
        if (!questionRepository.existsById(questionId)) {
            throw new QuestionNotFoundException(questionId);
        }

        voteRepository.findByUserIdAndQuestionId(user.getId(), questionId)
                .ifPresent(voteRepository::delete);
        voteRepository.flush();

        return questionVoteResponse(questionId, user);
    }

    @Transactional
    public VoteResponse voteOnAnswer(Long answerId, Integer value, User user) {
        int voteValue = checkValue(value);

        Answer answer = answerRepository.findById(answerId)
                .orElseThrow(() -> new AnswerNotFoundException(answerId));

        if (answer.getUser().getId().equals(user.getId())) {
            throw new VoteForbiddenException();
        }

        Optional<Vote> existing = voteRepository.findByUserIdAndAnswerId(user.getId(), answerId);
        int previousValue = existing.map(Vote::getValue).orElse(0);
        Vote vote = existing.orElseGet(() -> new Vote(voteValue, user, null, answer));
        vote.setValue(voteValue);
        voteRepository.saveAndFlush(vote);

        // Notify only when the vote really changes to a new direction.
        // Repeating the same vote and removing a vote create no notification.
        if (voteValue != previousValue) {
            notificationService.notify(
                    voteValue == 1
                            ? NotificationType.ANSWER_UPVOTED
                            : NotificationType.ANSWER_DOWNVOTED,
                    answer.getUser().getId(),
                    user.getId(),
                    answer.getQuestion().getId(),
                    answerId,
                    null);
        }

        return answerVoteResponse(answerId, user);
    }

    @Transactional
    public VoteResponse removeAnswerVote(Long answerId, User user) {
        if (!answerRepository.existsById(answerId)) {
            throw new AnswerNotFoundException(answerId);
        }

        voteRepository.findByUserIdAndAnswerId(user.getId(), answerId)
                .ifPresent(voteRepository::delete);
        voteRepository.flush();

        return answerVoteResponse(answerId, user);
    }

    /** Vote totals and current user's vote for a question. */
    @Transactional(readOnly = true)
    public VoteResponse questionVoteResponse(Long questionId, User user) {
        long upvotes = voteRepository.countByQuestionIdAndValue(questionId, 1);
        long downvotes = voteRepository.countByQuestionIdAndValue(questionId, -1);
        int userVote = voteRepository.findByUserIdAndQuestionId(user.getId(), questionId)
                .map(Vote::getValue)
                .orElse(0);
        return new VoteResponse(upvotes, downvotes, userVote);
    }

    /** Vote totals and current user's vote for an answer. */
    @Transactional(readOnly = true)
    public VoteResponse answerVoteResponse(Long answerId, User user) {
        long upvotes = voteRepository.countByAnswerIdAndValue(answerId, 1);
        long downvotes = voteRepository.countByAnswerIdAndValue(answerId, -1);
        int userVote = voteRepository.findByUserIdAndAnswerId(user.getId(), answerId)
                .map(Vote::getValue)
                .orElse(0);
        return new VoteResponse(upvotes, downvotes, userVote);
    }

    private int checkValue(Integer value) {
        if (value == null || (value != 1 && value != -1)) {
            throw new InvalidVoteException();
        }
        return value;
    }
}
