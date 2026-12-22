package edu.university.lostfound.reports;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

import edu.university.lostfound.auth.AuthApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class ReportImageStorage {

    static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;
    private final Path root;

    public ReportImageStorage(
            @Value("${app.storage.report-image-directory:./report-images}") String directory) {
        this.root = Path.of(directory).toAbsolutePath().normalize();
    }

    public StoredFile store(MultipartFile upload) {
        if (upload == null || upload.isEmpty() || upload.getSize() < 1) {
            throw invalidImage();
        }
        if (upload.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new AuthApiException(
                    HttpStatus.CONTENT_TOO_LARGE,
                    "IMAGE_TOO_LARGE",
                    "Each photo must be 5 MiB or smaller.");
        }
        final byte[] bytes;
        try {
            bytes = upload.getBytes();
        } catch (IOException exception) {
            throw new AuthApiException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_FILE",
                    "The image file could not be read.");
        }
        if (bytes.length == 0 || bytes.length > MAX_FILE_SIZE_BYTES) {
            throw invalidImage();
        }
        String mediaType = sniffMediaType(bytes);
        String objectKey = UUID.randomUUID().toString().replace("-", "");
        Path destination = resolve(objectKey);
        try {
            Files.createDirectories(root);
            Files.write(destination, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            return new StoredFile(objectKey, mediaType, bytes.length, sha256(bytes));
        } catch (IOException exception) {
            delete(objectKey);
            throw new AuthApiException(HttpStatus.INTERNAL_SERVER_ERROR, "IMAGE_STORAGE_FAILED",
                    "The image file could not be stored.");
        }
    }

    public Path existingFile(String objectKey) {
        Path file = resolve(objectKey);
        if (!Files.isRegularFile(file)) {
            throw new AuthApiException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND",
                    "Report image was not found.");
        }
        return file;
    }

    public void delete(String objectKey) {
        try {
            Files.deleteIfExists(resolve(objectKey));
        } catch (IOException ignored) {
            // Do not mask the database/request failure with an orphan-file cleanup error.
        }
    }

    private Path resolve(String objectKey) {
        if (objectKey == null || !objectKey.matches("[0-9a-f]{32}")) {
            throw new IllegalArgumentException("Invalid opaque image key.");
        }
        Path file = root.resolve(objectKey).normalize();
        if (!file.startsWith(root)) {
            throw new IllegalArgumentException("Image path escaped its storage directory.");
        }
        return file;
    }

    private String sniffMediaType(byte[] bytes) {
        if (bytes.length >= 8
                && (bytes[0] & 0xff) == 0x89 && bytes[1] == 0x50
                && bytes[2] == 0x4e && bytes[3] == 0x47
                && bytes[4] == 0x0d && bytes[5] == 0x0a
                && bytes[6] == 0x1a && bytes[7] == 0x0a) {
            return "image/png";
        }
        if (bytes.length >= 3
                && (bytes[0] & 0xff) == 0xff
                && (bytes[1] & 0xff) == 0xd8
                && (bytes[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "image/webp";
        }
        throw invalidImage();
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime.", exception);
        }
    }

    private AuthApiException invalidImage() {
        return new AuthApiException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_FILE",
                "Photo must be a non-empty PNG, JPEG, or WebP file.");
    }

    public record StoredFile(String objectKey, String mediaType, long sizeBytes, String sha256Hex) {
    }
}
