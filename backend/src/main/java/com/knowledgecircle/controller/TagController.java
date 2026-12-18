package com.knowledgecircle.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.knowledgecircle.dto.QuestionResponse;
import com.knowledgecircle.dto.TagCountResponse;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.service.QuestionService;
import com.knowledgecircle.service.TagService;

/**
 * Tag endpoints. All need a valid JWT, like the rest of the API.
 */
@RestController
@RequestMapping("/api/tags")
public class TagController {

    private final TagService tagService;
    private final QuestionService questionService;

    public TagController(TagService tagService, QuestionService questionService) {
        this.tagService = tagService;
        this.questionService = questionService;
    }

    /** 200 with all tags and their question counts, ordered by name. */
    @GetMapping
    public ResponseEntity<List<TagCountResponse>> list() {
        return ResponseEntity.ok(tagService.listAll());
    }

    /** 200 with tags whose name contains q, ignoring case. */
    @GetMapping("/search")
    public ResponseEntity<List<TagCountResponse>> search(@RequestParam(required = false) String q) {
        return ResponseEntity.ok(tagService.search(q));
    }

    /** 200 with the most used tags first. limit defaults to 10, max 50. */
    @GetMapping("/popular")
    public ResponseEntity<List<TagCountResponse>> popular(
            @RequestParam(defaultValue = "10") int limit) {
        return ResponseEntity.ok(tagService.popular(limit));
    }

    /**
     * 200 with questions that have this tag. Supports search, sort, scope and
     * extra tag filters, the same way as GET /api/questions. 404 when the tag is missing.
     */
    @GetMapping("/{id}/questions")
    public ResponseEntity<List<QuestionResponse>> questions(
            @PathVariable Long id,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String tags,
            Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(questionService.findByTag(
                id, user, search, sort, scope, TagService.filterKeys(tags)));
    }
}
