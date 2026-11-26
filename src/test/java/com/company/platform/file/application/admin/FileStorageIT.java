package com.company.platform.file.application.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.company.platform.file.domain.FileAssetAdminQueryRepository;
import com.company.platform.file.domain.FileCategory;
import com.company.platform.file.domain.FileCategoryRepository;
import com.company.platform.shared.config.AdminProperties;
import com.company.platform.shared.pagination.UtcTimes;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = WebEnvironment.NONE)
@Testcontainers
class FileStorageIT {

  @Container @ServiceConnection
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  @Autowired FileStatsService statsService;
  @Autowired FileAssetAdminQueryRepository repository;
  @Autowired AdminProperties adminProperties;
  @Autowired FileCategoryRepository categoryRepository;
  @Autowired JdbcTemplate jdbc;

  private String category;

  @BeforeEach
  void seedCategory() {
    category = newCategory();
  }

  private String newCategory() {
    String code = "S_" + UUID.randomUUID().toString().substring(0, 8);
    categoryRepository.save(
        new FileCategory(code, "s-bucket", List.of("text/csv"), 10L, false, false, null, null));
    return code;
  }

  private void insert(String cat, long size, String status, boolean deleted, Instant expiresAt) {
    Instant now = Instant.now();
    jdbc.update(
        "INSERT INTO file_assets (id, category_code, bucket_name, object_key, original_filename,"
            + " mime_type, size_bytes, storage_status, scan_status, owner_type, owner_id,"
            + " uploaded_by, created_at, updated_at, expires_at, deleted_at)"
            + " VALUES (?, ?, 's-bucket', ?, 'f', 'text/csv', ?, ?, 'SKIPPED', 'USER', ?, ?, ?, ?,"
            + " ?, ?)",
        UUID.randomUUID(),
        cat,
        UUID.randomUUID().toString(),
        size,
        status,
        UUID.randomUUID(),
        UUID.randomUUID(),
        UtcTimes.toDb(now),
        UtcTimes.toDb(now),
        expiresAt == null ? null : UtcTimes.toDb(expiresAt),
        deleted ? UtcTimes.toDb(now) : null);
  }

  @Test
  void should_excludeDeletedAndExpired_when_computingStorage() {
    Instant now = Instant.now();
    insert(category, 100, "CLEAN", false, null);
    insert(category, 50, "CLEAN", true, null);
    insert(category, 30, "CLEAN", false, now.minus(1, ChronoUnit.HOURS));
    insert(category, 20, "CLEAN", false, now.plus(1, ChronoUnit.DAYS));

    FileStorageUsage u = statsService.storage(category);

    assertThat(u.totalFiles()).isEqualTo(2);
    assertThat(u.totalBytes()).isEqualTo(120);
  }

  @Test
  void should_excludeUploadingFromTotals_but_listItInByStorageStatus() {
    insert(category, 100, "CLEAN", false, null);
    insert(category, 999, "UPLOADING", false, null);

    FileStorageUsage u = statsService.storage(category);

    assertThat(u.totalBytes()).isEqualTo(100);
    assertThat(u.byCategory().stream().mapToLong(FileStats.Bucket::bytes).sum()).isEqualTo(100);
    assertThat(u.byStorageStatus())
        .contains(new FileStats.Bucket("UPLOADING", 1, 999), new FileStats.Bucket("CLEAN", 1, 100));
  }

  @Test
  void should_filterByCategory_when_categoryCodeGiven() {
    String other = newCategory();
    insert(category, 100, "CLEAN", false, null);
    insert(other, 7, "CLEAN", false, null);

    FileStorageUsage u = statsService.storage(category);

    assertThat(u.totalFiles()).isEqualTo(1);
    assertThat(u.totalBytes()).isEqualTo(100);
    assertThat(u.byCategory()).containsExactly(new FileStats.Bucket(category, 1, 100));
  }

  @Test
  void should_returnZeros_when_noFiles() {
    FileStorageUsage u = statsService.storage(category);

    assertThat(u.totalFiles()).isZero();
    assertThat(u.totalBytes()).isZero();
    assertThat(u.byCategory()).isEmpty();
    assertThat(u.byStorageStatus()).isEmpty();
  }

  @Test
  void should_returnCachedValue_when_calledWithin60Seconds() {
    MutableClock clock = new MutableClock(Instant.parse("2026-11-26T00:00:00Z"));
    FileStatsService svc = new FileStatsService(repository, adminProperties, clock);
    insert(category, 100, "CLEAN", false, null);

    FileStorageUsage first = svc.storage(category);
    insert(category, 50, "CLEAN", false, null);
    FileStorageUsage second = svc.storage(category);

    assertThat(second.totalBytes()).isEqualTo(first.totalBytes()).isEqualTo(100);
    assertThat(second.computedAt()).isEqualTo(first.computedAt());

    clock.advance(61);
    FileStorageUsage third = svc.storage(category);

    assertThat(third.totalBytes()).isEqualTo(150);
    assertThat(third.computedAt()).isEqualTo(clock.instant());
  }

  static class MutableClock extends Clock {
    private final AtomicReference<Instant> now;

    MutableClock(Instant start) {
      this.now = new AtomicReference<>(start);
    }

    void advance(long seconds) {
      now.updateAndGet(i -> i.plusSeconds(seconds));
    }

    @Override
    public java.time.ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now.get();
    }
  }
}
