package com.knowledgecircle.dto;

/**
 * Vote totals for one question or answer, plus the current user's vote.
 * userVote is 1 for an upvote, -1 for a downvote and 0 when there is no vote.
 */
public record VoteResponse(
        long upvotes,
        long downvotes,
        int userVote) {
}
