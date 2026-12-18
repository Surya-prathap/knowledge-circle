package com.knowledgecircle.service;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.knowledgecircle.dto.AttachmentResponse;
import com.knowledgecircle.entity.Attachment;
import com.knowledgecircle.entity.Question;
import com.knowledgecircle.entity.User;
import com.knowledgecircle.exception.AttachmentNotFoundException;
import com.knowledgecircle.exception.AttachmentValidationException;
import com.knowledgecircle.exception.QuestionForbiddenException;
import com.knowledgecircle.exception.QuestionNotFoundException;
import com.knowledgecircle.repository.AttachmentRepository;
import com.knowledgecircle.repository.QuestionRepository;
import com.knowledgecircle.service.AttachmentStorageService.MediaType;

/**
 * Attachment rules and database records.
 * Only the owner of a question can add or remove its attachments.
 */
@Service
public class AttachmentService {

    public static final int MAX_ATTACHMENTS = 5;
    public static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024; // 10 MB
    public static final long MAX_PDF_BYTES = 20L * 1024 * 1024;   // 20 MB
    public static final long MAX_TOTAL_BYTES = 40L * 1024 * 1024; // 40 MB

    private final AttachmentRepository attachmentRepository;
    private final QuestionRepository questionRepository;
    private final AttachmentStorageService storage;

    public AttachmentService(AttachmentRepository attachmentRepository,
                             QuestionRepository questionRepository,
                             AttachmentStorageService storage) {
        this.attachmentRepository = attachmentRepository;
        this.questionRepository = questionRepository;
        this.storage = storage;
    }

    /** Adds files to a question. Every limit is checked before anything is saved. */
    @Transactional
    public List<AttachmentResponse> upload(Long questionId, List<MultipartFile> files, User user) {
        Question question = findOwnedQuestion(questionId, user);

        if (files == null || files.isEmpty()) {
            throw new AttachmentValidationException("Select at least one file to upload.");
        }

        List<Attachment> existing = attachmentRepository.findByQuestionIdOrderByCreatedAtAscIdAsc(questionId);
        if (existing.size() + files.size() > MAX_ATTACHMENTS) {
            throw new AttachmentValidationException(
                    "A question can have at most " + MAX_ATTACHMENTS + " attachments.");
        }

        long total = 0;
        for (Attachment attachment : existing) {
            total += attachment.getFileSize();
        }

        // First pass: validate every file before writing anything.
        List<MediaType> types = new ArrayList<>();
        for (MultipartFile file : files) {
            MediaType type = storage.validateAndDetect(file);
            long size = file.getSize();
            if (type == MediaType.PDF && size > MAX_PDF_BYTES) {
                throw new AttachmentValidationException("PDF files must be 20 MB or smaller.");
            }
            if (type != MediaType.PDF && size > MAX_IMAGE_BYTES) {
                throw new AttachmentValidationException("Images must be 10 MB or smaller.");
            }
            total += size;
            types.add(type);
        }

        if (total > MAX_TOTAL_BYTES) {
            throw new AttachmentValidationException(
                    "The combined size of all attachments must be 40 MB or less.");
        }

        List<Attachment> saved = new ArrayList<>();
        List<String> storedNames = new ArrayList<>();
        try {
            for (int i = 0; i < files.size(); i++) {
                MultipartFile file = files.get(i);
                MediaType type = types.get(i);
                String storedName = storage.store(file, type);
                storedNames.add(storedName);

                Attachment attachment = new Attachment(
                        sanitizeFilename(file.getOriginalFilename(), type),
                        storedName,
                        type.contentType(),
                        file.getSize(),
                        question);
                saved.add(attachmentRepository.save(attachment));
            }
            attachmentRepository.flush();
        } catch (RuntimeException ex) {
            for (String name : storedNames) {
                storage.delete(name);
            }
            throw ex;
        }

        return saved.stream()
                .map(attachment -> toResponse(attachment, questionId))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AttachmentResponse> findByQuestion(Long questionId) {
        return attachmentRepository.findByQuestionIdOrderByCreatedAtAscIdAsc(questionId)
                .stream()
                .map(attachment -> toResponse(attachment, questionId))
                .toList();
    }

    /** Attachments of several questions, grouped by question id. Uses one query. */
    @Transactional(readOnly = true)
    public Map<Long, List<AttachmentResponse>> findByQuestions(List<Long> questionIds) {
        if (questionIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, List<AttachmentResponse>> grouped = new HashMap<>();
        for (Attachment attachment : attachmentRepository.findByQuestionIdsWithQuestion(questionIds)) {
            Long questionId = attachment.getQuestion().getId();
            grouped.computeIfAbsent(questionId, key -> new ArrayList<>())
                    .add(toResponse(attachment, questionId));
        }
        return grouped;
    }

    /** Removes one attachment from a question. Only the question owner may call this. */
    @Transactional
    public void delete(Long questionId, Long attachmentId, User user) {
        findOwnedQuestion(questionId, user);

        Attachment attachment = attachmentRepository.findByIdAndQuestionId(attachmentId, questionId)
                .orElseThrow(() -> new AttachmentNotFoundException(attachmentId));

        String storedName = attachment.getStoredName();
        attachmentRepository.delete(attachment);
        attachmentRepository.flush();
        storage.delete(storedName);
    }

    /**
     * Removes every attachment record of a question that is being deleted.
     * Returns the stored file names so the caller can delete them after the database delete succeeds.
     */
    @Transactional
    public List<String> removeAllForQuestion(Long questionId) {
        List<Attachment> attachments = attachmentRepository.findByQuestionIdOrderByCreatedAtAscIdAsc(questionId);
        if (attachments.isEmpty()) {
            return List.of();
        }

        List<String> storedNames = attachments.stream()
                .map(Attachment::getStoredName)
                .toList();

        attachmentRepository.deleteAll(attachments);
        attachmentRepository.flush();
        return storedNames;
    }

    /** Deletes the physical files of removed attachment records. Missing files are ignored. */
    public void deleteStoredFiles(List<String> storedNames) {
        for (String name : storedNames) {
            storage.delete(name);
        }
    }

    /** Finds the file of an attachment for streaming to the client. */
    @Transactional(readOnly = true)
    public AttachmentFile loadFile(Long questionId, Long attachmentId) {
        Attachment attachment = attachmentRepository.findByIdAndQuestionId(attachmentId, questionId)
                .orElseThrow(() -> new AttachmentNotFoundException(attachmentId));

        Path path = storage.resolve(attachment.getStoredName());
        if (!storage.exists(attachment.getStoredName())) {
            throw new AttachmentNotFoundException(attachmentId);
        }

        return new AttachmentFile(attachment, path);
    }

    private Question findOwnedQuestion(Long questionId, User user) {
        Question question = questionRepository.findById(questionId)
                .orElseThrow(() -> new QuestionNotFoundException(questionId));

        if (!question.getUser().getId().equals(user.getId())) {
            throw new QuestionForbiddenException();
        }

        return question;
    }

    private AttachmentResponse toResponse(Attachment attachment, Long questionId) {
        String url = "/api/questions/" + questionId + "/attachments/" + attachment.getId();
        return new AttachmentResponse(
                attachment.getId(),
                attachment.getOriginalFilename(),
                attachment.getContentType(),
                attachment.getFileSize(),
                url);
    }

    /** Keeps only the file name part and removes control characters. */
    private static String sanitizeFilename(String originalFilename, MediaType type) {
        String name = originalFilename == null ? "" : originalFilename;
        // Drop any folder part sent by the client.
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[\\p{Cntrl}]", "").trim();
        if (name.isEmpty()) {
            name = "file." + type.extension();
        }
        if (name.length() > 200) {
            String ext = "." + type.extension();
            name = name.substring(0, 200 - ext.length()) + ext;
        }
        return name;
    }

    /** An attachment record together with the safe path of its file. */
    public record AttachmentFile(Attachment attachment, Path path) {
    }
}
