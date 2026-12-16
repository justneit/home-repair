package com.homerepair.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * Private file storage ({@code app.storage.*}).
 *
 * @param root directory that holds uploaded files ({@code APP_STORAGE_ROOT}); relative paths are
 *     resolved against the working directory. Must not be inside a web-served directory or Git.
 * @param maxFileSize largest accepted upload per file ({@code APP_STORAGE_MAX_FILE_SIZE})
 */
@ConfigurationProperties("app.storage")
public record StorageProperties(String root, DataSize maxFileSize) {}
