package com.vsp.file.export;

import com.vsp.file.file.domain.FileAsset;

public interface ResultUploader {

  FileAsset upload(UploadResultCommand command);
}
