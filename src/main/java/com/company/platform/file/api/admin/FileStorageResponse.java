package com.company.platform.file.api.admin;

import com.company.platform.file.application.admin.FileStorageUsage;
import java.time.Instant;
import java.util.List;

public record FileStorageResponse(
    long totalFiles,
    long totalBytes,
    List<FileStatsResponse.Bucket> byCategory,
    List<FileStatsResponse.Bucket> byStorageStatus,
    Instant computedAt) {

  public static FileStorageResponse from(FileStorageUsage u) {
    return new FileStorageResponse(
        u.totalFiles(),
        u.totalBytes(),
        FileStatsResponse.buckets(u.byCategory()),
        FileStatsResponse.buckets(u.byStorageStatus()),
        u.computedAt());
  }
}
