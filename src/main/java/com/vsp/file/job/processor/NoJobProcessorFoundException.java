package com.vsp.file.job.processor;

import com.vsp.file.job.domain.JobType;

public class NoJobProcessorFoundException extends RuntimeException {

  public NoJobProcessorFoundException(JobType jobType) {
    super("Không tìm thấy JobProcessor nào cho loại job: " + jobType);
  }
}
