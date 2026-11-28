package com.vsp.file.job.messaging;

public interface Acknowledgement {

  void acknowledge();

  void reject();
}
