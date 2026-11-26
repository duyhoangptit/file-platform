package com.company.platform.file.application.admin;

import java.time.Instant;
import java.util.List;

/** Dung lượng đang lưu (file chưa xoá, chưa hết hạn) tại thời điểm {@code computedAt}. */
public record FileStorageUsage(
    long totalFiles,
    long totalBytes,
    List<FileStats.Bucket> byCategory,
    List<FileStats.Bucket> byStorageStatus,
    Instant computedAt) {}
