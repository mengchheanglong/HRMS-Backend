package com.kit.hrms.modules.document.api;

import java.io.InputStream;

/** The caller closes the stream. */
public record DocumentContent(String fileName, String contentType, long sizeBytes, InputStream stream) {
}
