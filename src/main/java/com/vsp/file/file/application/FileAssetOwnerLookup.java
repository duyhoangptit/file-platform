package com.vsp.file.file.application;

import com.vsp.file.file.domain.FileAsset;
import com.vsp.file.file.domain.FileAssetRepository;
import com.vsp.file.shared.auth.ResourceOwnerLookup;
import com.vsp.file.shared.auth.ResourceType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class FileAssetOwnerLookup implements ResourceOwnerLookup {

  private final FileAssetRepository fileAssetRepository;

  public FileAssetOwnerLookup(FileAssetRepository fileAssetRepository) {
    this.fileAssetRepository = fileAssetRepository;
  }

  @Override
  public ResourceType supports() {
    return ResourceType.FILE_ASSET;
  }

  @Override
  public Optional<UUID> findOwnerId(String resourceId) {
    UUID id;
    try {
      id = UUID.fromString(resourceId);
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
    return fileAssetRepository.findById(id).map(FileAsset::getOwnerId);
  }
}
