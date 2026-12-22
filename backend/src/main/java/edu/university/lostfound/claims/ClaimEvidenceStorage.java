package edu.university.lostfound.claims;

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
public class ClaimEvidenceStorage {

    static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;
    private final Path root;

    public ClaimEvidenceStorage(
            @Value("${app.storage.private-evidence-directory:./private-evidence}") String directory) {
        this.root = Path.of(directory).toAbsolutePath().normalize();
    }

    public StoredFile store(MultipartFile upload) {
        if (upload == null || upload.isEmpty() || upload.getSize() < 1) {
            throw invalidEvidence();
        }
        if (upload.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new AuthApiException(
                    HttpStatus.CONTENT_TOO_LARGE,
                    "EVIDENCE_TOO_LARGE",
                    "Evidence files must not exceed 5 MiB.");
        }

        final byte[] bytes;
        try {
            bytes = upload.getBytes();
        } catch (IOException exception) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_EVIDENCE_FILE",
                    "The evidence file could not be read.");
        }
        if (bytes.length == 0 || bytes.length > MAX_FILE_SIZE_BYTES) {
            throw invalidEvidence();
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
            throw new AuthApiException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "EVIDENCE_STORAGE_FAILED",
                    "The evidence file could not be stored.");
        }
    }

    public Path existingFile(String objectKey) {
        Path file = resolve(objectKey);
        if (!Files.isRegularFile(file)) {
            throw new AuthApiException(
                    HttpStatus.NOT_FOUND,
                    "EVIDENCE_NOT_FOUND",
                    "Evidence was not found.");
        }
        return file;
    }

    public void delete(String objectKey) {
        try {
            Files.deleteIfExists(resolve(objectKey));
        } catch (IOException ignored) {
            // An orphan-cleanup failure must not mask the transaction or request failure.
        }
    }

    private Path resolve(String objectKey) {
        if (objectKey == null || !objectKey.matches("[0-9a-f]{32}")) {
            throw new IllegalArgumentException("Invalid opaque evidence key.");
        }
        Path file = root.resolve(objectKey).normalize();
        if (!file.startsWith(root)) {
            throw new IllegalArgumentException("Evidence path escaped its private directory.");
        }
        return file;
    }

    private String sniffMediaType(byte[] bytes) {
        if (bytes.length >= 8
                && (bytes[0] & 0xff) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4e
                && bytes[3] == 0x47
                && bytes[4] == 0x0d
                && bytes[5] == 0x0a
                && bytes[6] == 0x1a
                && bytes[7] == 0x0a) {
            return "image/png";
        }
        if (bytes.length >= 3
                && (bytes[0] & 0xff) == 0xff
                && (bytes[1] & 0xff) == 0xd8
                && (bytes[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        if (bytes.length >= 5
                && bytes[0] == '%'
                && bytes[1] == 'P'
                && bytes[2] == 'D'
                && bytes[3] == 'F'
                && bytes[4] == '-') {
            return "application/pdf";
        }
        throw invalidEvidence();
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime.", exception);
        }
    }

    private AuthApiException invalidEvidence() {
        return new AuthApiException(
                HttpStatus.BAD_REQUEST,
                "INVALID_EVIDENCE_FILE",
                "Evidence must be a non-empty PNG, JPEG, or PDF file.");
    }

    public record StoredFile(String objectKey, String mediaType, long sizeBytes, String sha256Hex) {
    }
}
