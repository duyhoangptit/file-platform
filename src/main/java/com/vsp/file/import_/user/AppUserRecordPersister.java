package com.vsp.file.import_.user;

import com.vsp.file.import_.RecordPersister;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class AppUserRecordPersister implements RecordPersister<UserImportRecord> {

  private final AppUserWriteRepository appUserWriteRepository;
  private final Clock clock;

  AppUserRecordPersister(AppUserWriteRepository appUserWriteRepository, Clock clock) {
    this.appUserWriteRepository = appUserWriteRepository;
    this.clock = clock;
  }

  // 1 transaction / batch (không phải toàn file, không phải từng dòng) — mục 6.4 design doc /
  // checklist CLAUDE.md.
  @Override
  @Transactional
  public void persistBatch(List<UserImportRecord> records) {
    List<AppUserRecord> entities = records.stream().map(this::toEntity).toList();
    appUserWriteRepository.saveAll(entities);
  }

  private AppUserRecord toEntity(UserImportRecord record) {
    return new AppUserRecord(
        UUID.randomUUID(),
        record.email(),
        record.fullName(),
        record.phoneNumber(),
        record.status(),
        record.role(),
        record.country(),
        record.city(),
        clock.instant());
  }
}
