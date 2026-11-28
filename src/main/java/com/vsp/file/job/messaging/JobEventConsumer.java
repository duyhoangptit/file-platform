package com.vsp.file.job.messaging;

public interface JobEventConsumer {

  void onMessage(JobMessage message, Acknowledgement acknowledgement);
}
