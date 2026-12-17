package com.knowledgecircle.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.knowledgecircle.dto.AttachmentResponse;
import com.knowledgecircle.entity.Attachment;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.exception.AttachmentNotFoundException;
import com.knowledgecircle.service.AttachmentService;
import com.knowledgecircle.service.AttachmentService.AttachmentFile;

/**
 * Attachment endpoints.
 * SecurityConfig asks for a login here, so only a valid JWT gets through.
 */
@RestController
@RequestMapping("/api/questions/{questionId}/attachments")
public class AttachmentController {

    private final AttachmentService attachmentService;

    public AttachmentController(AttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    /** 201 with the saved attachments. 400 for bad files or limits. 403 for another user. 404 when missing. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<AttachmentResponse>> upload(
            @PathVariable Long questionId,
            @RequestParam("files") List<MultipartFile> files,
            Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        List<AttachmentResponse> saved = attachmentService.upload(questionId, files, user);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    /** 200 with the file. 404 when the attachment or its file is missing. 401 when not logged in. */
    @GetMapping("/{attachmentId}")
    public ResponseEntity<Resource> download(
            @PathVariable Long questionId,
            @PathVariable Long attachmentId,
            @RequestParam(required = false, defaultValue = "false") boolean download) throws IOException {
        AttachmentFile file = attachmentService.loadFile(questionId, attachmentId);
        Attachment attachment = file.attachment();

        MediaType mediaType = MediaType.parseMediaType(attachment.getContentType());
        ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(attachment.getOriginalFilename(), StandardCharsets.UTF_8)
                .build();

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType);
        headers.setContentLength(attachment.getFileSize());
        headers.setContentDisposition(disposition);
        headers.set("X-Content-Type-Options", "nosniff");
        headers.setCacheControl("private, max-age=300");

        Resource resource = new FileSystemResource(file.path());
        if (!resource.exists() || !resource.isReadable()) {
            throw new AttachmentNotFoundException(attachmentId);
        }

        return new ResponseEntity<>(resource, headers, HttpStatus.OK);
    }

    /** 204 when removed. 403 for another user. 404 when the question or attachment is missing. */
    @DeleteMapping("/{attachmentId}")
    public ResponseEntity<Void> delete(
            @PathVariable Long questionId,
            @PathVariable Long attachmentId,
            Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        attachmentService.delete(questionId, attachmentId, user);
        return ResponseEntity.noContent().build();
    }
}
