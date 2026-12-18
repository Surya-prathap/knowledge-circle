package com.knowledgecircle.dto;

import java.util.List;

/** One smart-search result together with questions related to it. */
public record SearchResultResponse(QuestionResponse question, List<QuestionResponse> related) {
}
