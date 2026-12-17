package com.knowledgecircle.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.knowledgecircle.exception.AttachmentValidationException;

/**
 * Stores attachment files on the local disk and checks their real content.
 * Filenames and browser content types are never trusted.
 */
@Service
public class AttachmentStorageService {

    /** Supported file types, recognised by magic bytes. */
    public enum MediaType {
        JPEG("image/jpeg", "jpg", "jpg", "jpeg"),
        PNG("image/png", "png", "png"),
        WEBP("image/webp", "webp", "webp"),
        PDF("application/pdf", "pdf", "pdf");

        private final String contentType;
        private final String extension;
        private final String[] allowedExtensions;

        MediaType(String contentType, String extension, String... allowedExtensions) {
            this.contentType = contentType;
            this.extension = extension;
            this.allowedExtensions = allowedExtensions;
        }

        public String contentType() {
            return contentType;
        }

        public String extension() {
            return extension;
        }

        public boolean allowsExtension(String ext) {
            for (String allowed : allowedExtensions) {
                if (allowed.equals(ext)) {
                    return true;
                }
            }
            return false;
        }

        public static MediaType fromExtension(String ext) {
            for (MediaType type : values()) {
                if (type.allowsExtension(ext)) {
                    return type;
                }
            }
            return null;
        }
    }

    private final Path baseDir;

    public AttachmentStorageService(@Value("${app.attachments.storage-dir:uploads/attachments}") String storageDir) {
        this.baseDir = Paths.get(storageDir).toAbsolutePath().normalize();
    }

    /**
     * Checks the extension and the real content of the file.
     * Returns the detected media type or throws a validation error.
     */
    public MediaType validateAndDetect(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AttachmentValidationException("Empty files are not allowed.");
        }

        String original = file.getOriginalFilename();
        String ext = extensionOf(original);
        if (ext.isEmpty()) {
            throw new AttachmentValidationException(
                    "Unsupported file type. Only JPG, JPEG, PNG, WEBP and PDF are allowed.");
        }

        MediaType byExtension = MediaType.fromExtension(ext);
        if (byExtension == null) {
            throw new AttachmentValidationException(
                    "Unsupported file type. Only JPG, JPEG, PNG, WEBP and PDF are allowed.");
        }

        MediaType detected = detectFromBytes(file);
        if (detected == null) {
            throw new AttachmentValidationException(
                    "Unsupported file content. Only JPG, JPEG, PNG, WEBP and PDF are allowed.");
        }

        if (detected != byExtension) {
            throw new AttachmentValidationException("File content does not match the file extension.");
        }

        return detected;
    }

    /** Writes the file under a random name and returns that name. */
    public String store(MultipartFile file, MediaType type) {
        try {
            Files.createDirectories(baseDir);
            String storedName = UUID.randomUUID() + "." + type.extension();
            Path target = resolve(storedName);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return storedName;
        } catch (IOException ex) {
            throw new AttachmentValidationException("Could not save the file. Please try again.");
        }
    }

    /** Resolves a stored name inside the storage directory and blocks path traversal. */
    public Path resolve(String storedName) {
        if (storedName == null || storedName.isEmpty()
                || storedName.contains("/") || storedName.contains("\\") || storedName.contains("..")) {
            throw new AttachmentValidationException("Invalid attachment reference.");
        }
        Path path = baseDir.resolve(storedName).normalize();
        if (!path.startsWith(baseDir)) {
            throw new AttachmentValidationException("Invalid attachment reference.");
        }
        return path;
    }

    public boolean exists(String storedName) {
        return Files.isRegularFile(resolve(storedName));
    }

    /** Removes the file from disk. A missing file is not an error. */
    public void delete(String storedName) {
        try {
            Files.deleteIfExists(resolve(storedName));
        } catch (IOException | RuntimeException ignored) {
            // Missing or already removed files are fine.
        }
    }

    private static String extensionOf(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** Reads the first bytes and identifies valid JPEG, PNG, WEBP and PDF files. */
    private static MediaType detectFromBytes(MultipartFile file) {
        byte[] head = new byte[12];
        int read = 0;
        try (InputStream in = file.getInputStream()) {
            while (read < head.length) {
                int n = in.read(head, read, head.length - read);
                if (n < 0) {
                    break;
                }
                read += n;
            }
        } catch (IOException ex) {
            return null;
        }

        // JPEG: FF D8 FF
        if (read >= 3
                && (head[0] & 0xFF) == 0xFF
                && (head[1] & 0xFF) == 0xD8
                && (head[2] & 0xFF) == 0xFF) {
            return MediaType.JPEG;
        }

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (read >= 8
                && (head[0] & 0xFF) == 0x89
                && head[1] == 0x50 && head[2] == 0x4E && head[3] == 0x47
                && head[4] == 0x0D && head[5] == 0x0A && head[6] == 0x1A && head[7] == 0x0A) {
            return MediaType.PNG;
        }

        // WEBP: RIFF....WEBP
        if (read >= 12
                && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P') {
            return MediaType.WEBP;
        }

        // PDF: %PDF-
        if (read >= 5
                && head[0] == '%' && head[1] == 'P' && head[2] == 'D' && head[3] == 'F' && head[4] == '-') {
            return MediaType.PDF;
        }

        return null;
    }
}
