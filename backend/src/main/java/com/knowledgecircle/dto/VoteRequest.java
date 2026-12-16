package com.knowledgecircle.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Body of a vote request.
 * value must be 1 (upvote) or -1 (downvote).
 */
public record VoteRequest(@NotNull(message = "Vote value is required") Integer value) {
}
