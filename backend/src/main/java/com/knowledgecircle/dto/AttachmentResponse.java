package com.knowledgecircle.dto;

/**
 * Public view of a question attachment.
 * url is the authenticated endpoint that streams the file. No server path is exposed.
 */
public record AttachmentResponse(
        Long id,
        String originalFilename,
        String contentType,
        long fileSize,
        String url) {
}
