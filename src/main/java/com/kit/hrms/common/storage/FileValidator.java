package com.kit.hrms.common.storage;

import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Checks the size, and that the extension, the declared type and the real content agree. */
@Component
public class FileValidator {

    private static final String TEXT = "text/plain";
    private static final Map<String, byte[]> SIGNATURES = Map.of(
            "application/pdf", new byte[] {'%', 'P', 'D', 'F', '-'},
            "image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF},
            "image/png", new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});

    private static final Map<String, Set<String>> EXTENSIONS = Map.of(
            "application/pdf", Set.of("pdf"),
            "image/jpeg", Set.of("jpg", "jpeg"),
            "image/png", Set.of("png"),
            TEXT, Set.of("txt"));

    /**
     * Returns the detected content type.
     *
     * @param declaredType what the client claims, or null when it says nothing
     */
    public String validate(FileCategory category, String fileName, String declaredType, byte[] content) {
        if (content.length == 0) {
            throw new AppException(CommonErrorCode.VALIDATION_FAILED, "The file is empty.");
        }
        if (content.length > FileCategory.MAX_BYTES) {
            throw new AppException(CommonErrorCode.FILE_TOO_LARGE);
        }
        String extension = fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return category.contentTypes().stream()
                .filter(type -> type.equals(TEXT) ? isText(content) : startsWith(content, SIGNATURES.get(type)))
                .filter(type -> EXTENSIONS.get(type).contains(extension))
                .filter(type -> declaredType == null || declaredType.split(";", 2)[0].strip().equalsIgnoreCase(type))
                .findFirst()
                .orElseThrow(() -> new AppException(CommonErrorCode.FILE_TYPE_NOT_ALLOWED));
    }

    /** Keeps the last path part and removes characters that are unsafe in a header or file name. */
    public String cleanName(String originalName) {
        String name = originalName == null ? "" : originalName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}\"<>:|?*]", "_").strip();
        if (name.isEmpty()) {
            name = "file";
        }
        return name.length() <= 160 ? name : name.substring(name.length() - 160);
    }

    /** UTF-8 without control characters, and not another known type under a wrong name. */
    private static boolean isText(byte[] content) {
        if (SIGNATURES.values().stream().anyMatch(signature -> startsWith(content, signature))) {
            return false;
        }
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).chars()
                    .noneMatch(character -> character < ' ' && "\t\n\f\r".indexOf(character) < 0);
        } catch (CharacterCodingException ex) {
            return false;
        }
    }

    private static boolean startsWith(byte[] content, byte[] signature) {
        return content.length >= signature.length
                && Arrays.equals(content, 0, signature.length, signature, 0, signature.length);
    }
}
