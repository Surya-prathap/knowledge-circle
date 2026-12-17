package com.knowledgecircle.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import com.knowledgecircle.exception.AttachmentValidationException;
import com.knowledgecircle.service.AttachmentStorageService.MediaType;

/**
 * Checks file type detection, safe path handling and disk storage.
 * No database is needed for these tests.
 */
class AttachmentStorageServiceTest {

    @TempDir
    Path tempDir;

    private AttachmentStorageService service() {
        return new AttachmentStorageService(tempDir.toString());
    }

    private static byte[] jpeg() {
        return new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 'J', 'F', 'I', 'F'};
    }

    private static byte[] png() {
        return new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D};
    }

    private static byte[] webp() {
        return new byte[] {'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};
    }

    private static byte[] pdf() {
        return "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n".getBytes(StandardCharsets.UTF_8);
    }

    private static MultipartFile file(String name, String contentType, byte[] bytes) {
        return new MockMultipartFile("files", name, contentType, bytes);
    }

    @Test
    void acceptsValidFilesForEachAllowedType() {
        AttachmentStorageService storage = service();

        assertEquals(MediaType.JPEG, storage.validateAndDetect(file("photo.jpg", "image/jpeg", jpeg())));
        assertEquals(MediaType.JPEG, storage.validateAndDetect(file("photo.JPEG", "image/jpeg", jpeg())));
        assertEquals(MediaType.PNG, storage.validateAndDetect(file("screen.png", "image/png", png())));
        assertEquals(MediaType.WEBP, storage.validateAndDetect(file("pic.webp", "image/webp", webp())));
        assertEquals(MediaType.PDF, storage.validateAndDetect(file("doc.pdf", "application/pdf", pdf())));
    }

    @Test
    void rejectsUnsupportedExtensions() {
        AttachmentStorageService storage = service();

        assertThrows(AttachmentValidationException.class,
                () -> storage.validateAndDetect(file("script.exe", "application/octet-stream", jpeg())));
        assertThrows(AttachmentValidationException.class,
                () -> storage.validateAndDetect(file("notes.txt", "text/plain", pdf())));
        assertThrows(AttachmentValidationException.class,
                () -> storage.validateAndDetect(file("noextension", "application/pdf", pdf())));
    }

    @Test
    void doesNotTrustBrowserContentTypeOrFilename() {
        AttachmentStorageService storage = service();

        // A PNG renamed to .jpg must fail, even if the browser sends image/jpeg.
        assertThrows(AttachmentValidationException.class,
                () -> storage.validateAndDetect(file("fake.jpg", "image/jpeg", png())));
        // A script with a .pdf extension must fail.
        assertThrows(AttachmentValidationException.class,
                () -> storage.validateAndDetect(file("fake.pdf", "application/pdf",
                        "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8))));
        // An empty file must fail.
        assertThrows(AttachmentValidationException.class,
                () -> storage.validateAndDetect(file("empty.png", "image/png", new byte[0])));
    }

    @Test
    void storesUnderRandomNameAndDeletesTheFile() throws Exception {
        AttachmentStorageService storage = service();
        MultipartFile upload = file("../../evil name.png", "image/png", png());

        String storedName = storage.store(upload, MediaType.PNG);

        assertFalse(storedName.contains(".."));
        assertFalse(storedName.contains("/"));
        assertTrue(storedName.endsWith(".png"));
        Path storedPath = storage.resolve(storedName);
        assertTrue(storedPath.startsWith(tempDir.toAbsolutePath().normalize()));
        assertTrue(Files.exists(storedPath));
        assertEquals(png().length, Files.size(storedPath));

        storage.delete(storedName);
        assertFalse(Files.exists(storedPath));

        // Deleting a missing file must not fail.
        assertDoesNotThrow(() -> storage.delete(storedName));
    }

    @Test
    void rejectsPathTraversalReferences() {
        AttachmentStorageService storage = service();

        assertThrows(AttachmentValidationException.class, () -> storage.resolve("../secret.txt"));
        assertThrows(AttachmentValidationException.class, () -> storage.resolve("sub/file.png"));
        assertThrows(AttachmentValidationException.class, () -> storage.resolve("..\\file.png"));
        assertThrows(AttachmentValidationException.class, () -> storage.resolve(""));
    }
}
