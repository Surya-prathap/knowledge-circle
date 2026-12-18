package com.knowledgecircle.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.knowledgecircle.dto.FollowResponse;
import com.knowledgecircle.dto.QuestionRequest;
import com.knowledgecircle.dto.QuestionResponse;
import com.knowledgecircle.dto.SearchResultResponse;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.service.QuestionService;
import com.knowledgecircle.service.TagService;

import jakarta.validation.Valid;

/**
 * Question endpoints.
 * SecurityConfig asks for a login here, so only a valid JWT gets through.
 */
@RestController
@RequestMapping("/api/questions")
public class QuestionController {

    private final QuestionService questionService;

    public QuestionController(QuestionService questionService) {
        this.questionService = questionService;
    }

    /** 201 when the question is created. 400 for bad input. 401 when not logged in. */
    @PostMapping
    public ResponseEntity<QuestionResponse> create(@Valid @RequestBody QuestionRequest request,
                                                   Authentication authentication) {
        User author = (User) authentication.getPrincipal();
        QuestionResponse question = questionService.create(request, author);
        return ResponseEntity.status(HttpStatus.CREATED).body(question);
    }

    /**
     * 200 with questions. With no search, newest first by default. 401 when not logged in.
     * search matches keywords in the title and content, ranked by relevance.
     * sort is "newest" or "oldest" and is also the tie-breaker for equal relevance.
     * scope is "mine" for the user's own questions, "others" to exclude them,
     * or empty for all questions. tags is a comma-separated list of tag names;
     * a question must have every listed tag.
     */
    @GetMapping
    public ResponseEntity<List<QuestionResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String tags,
            Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(questionService.findAll(
                user, search, sort, scope, TagService.filterKeys(tags)));
    }

    /**
     * 200 with smart-search results, each with up to 3 related questions. 401 when not logged in.
     * q is the search text. limit caps the number of results (default 20, max 50).
     * sort is "newest" or "oldest" and is the tie-breaker for equal relevance.
     * scope is "mine" for the user's own questions, "others" to exclude them,
     * or empty for all questions. tags is a comma-separated list of tag names;
     * a question must have every listed tag.
     * An empty q returns newest questions first.
     */
    @GetMapping("/search")
    public ResponseEntity<List<SearchResultResponse>> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String tags,
            Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(questionService.searchWithRelated(
                user, q, limit, sort, scope, TagService.filterKeys(tags)));
    }

    /**
     * 200 with the questions the logged-in user follows. 401 when not logged in.
     * tags is an optional comma-separated tag filter.
     */
    @GetMapping("/following")
    public ResponseEntity<List<QuestionResponse>> following(
            @RequestParam(required = false) String tags,
            Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(questionService.findFollowed(user, TagService.filterKeys(tags)));
    }

    /** 200 with one question. 404 when the id does not exist. 401 when not logged in. */
    @GetMapping("/{id}")
    public ResponseEntity<QuestionResponse> getById(@PathVariable Long id, Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(questionService.findById(id, user));
    }

    /**
     * 200 with questions related to the given question, best match first.
     * limit defaults to 5 (max 20). 404 when the question does not exist. 401 when not logged in.
     */
    @GetMapping("/{id}/related")
    public ResponseEntity<List<QuestionResponse>> related(@PathVariable Long id,
                                                          @RequestParam(defaultValue = "5") int limit,
                                                          Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(questionService.findRelated(id, limit, user));
    }

    /** 200 with the updated question. 400 for bad input. 403 for another user. 404 when missing. */
    @PutMapping("/{id}")
    public ResponseEntity<QuestionResponse> update(@PathVariable Long id,
                                                   @Valid @RequestBody QuestionRequest request,
                                                   Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(questionService.update(id, request, user));
    }

    /** 200 with following=true. A second follow does not add another row. 404 when missing. */
    @PostMapping("/{id}/follow")
    public ResponseEntity<FollowResponse> follow(@PathVariable Long id, Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(questionService.follow(id, user));
    }

    /** 200 with following=false. 404 when missing. */
    @DeleteMapping("/{id}/follow")
    public ResponseEntity<FollowResponse> unfollow(@PathVariable Long id, Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(questionService.unfollow(id, user));
    }

    /** 204 when deleted. 403 for another user. 404 when missing. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        questionService.delete(id, user);
        return ResponseEntity.noContent().build();
    }
}
