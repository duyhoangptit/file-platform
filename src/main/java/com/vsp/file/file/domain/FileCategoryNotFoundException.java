package com.vsp.file.file.domain;

public class FileCategoryNotFoundException extends RuntimeException {

  public FileCategoryNotFoundException(String categoryCode) {
    super("Không tìm thấy file category: " + categoryCode);
  }
}
