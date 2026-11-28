package com.vsp.file.shared.pagination;

public class InvalidCursorException extends RuntimeException {

  public InvalidCursorException() {
    super("Cursor phân trang không hợp lệ");
  }
}
