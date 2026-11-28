package com.vsp.file.job.messaging;

public interface JobEventPublisher {

  void publish(JobMessage message);
}
