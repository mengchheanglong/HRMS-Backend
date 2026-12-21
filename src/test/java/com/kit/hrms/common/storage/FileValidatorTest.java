package com.kit.hrms.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FileValidatorTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1};
    private static final byte[] PROGRAM = {'M', 'Z', 1, 2, 3, 4, 5, 6};

    private final FileValidator validator = new FileValidator();

    @Test
    @DisplayName("NFR-03 the content decides the type, not the name")
    void checksContent() {
        assertThat(validator.validate(FileCategory.STAFF_DOCUMENT, "photo.PNG", PNG)).isEqualTo("image/png");
        refuse(CommonErrorCode.FILE_TYPE_NOT_ALLOWED, FileCategory.STAFF_DOCUMENT, "cv.pdf", PROGRAM);
        refuse(CommonErrorCode.FILE_TYPE_NOT_ALLOWED, FileCategory.STAFF_DOCUMENT, "photo.pdf", PNG);
        refuse(CommonErrorCode.FILE_TYPE_NOT_ALLOWED, FileCategory.CV, "photo.png", PNG);
        refuse(CommonErrorCode.VALIDATION_FAILED, FileCategory.CV, "cv.pdf", new byte[0]);
    }

    @Test
    @DisplayName("NFR-03 the size limit is inclusive")
    void checksSize() {
        byte[] content = Arrays.copyOf("%PDF-".getBytes(), 5 * 1024 * 1024);
        assertThat(validator.validate(FileCategory.CV, "cv.pdf", content)).isEqualTo("application/pdf");
        refuse(CommonErrorCode.FILE_TOO_LARGE, FileCategory.CV, "cv.pdf", Arrays.copyOf(content, content.length + 1));
    }

    @Test
    void cleansNames() {
        assertThat(validator.cleanName("C:\\files\\a\"b\r\n.pdf")).isEqualTo("a_b__.pdf");
        assertThat(validator.cleanName(null)).isEqualTo("file");
    }

    private void refuse(CommonErrorCode code, FileCategory category, String name, byte[] content) {
        assertThatThrownBy(() -> validator.validate(category, name, content))
                .isInstanceOfSatisfying(AppException.class, ex -> assertThat(ex.code()).isEqualTo(code));
    }
}
