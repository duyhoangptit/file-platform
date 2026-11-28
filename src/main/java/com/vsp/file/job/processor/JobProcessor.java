package com.vsp.file.job.processor;

import com.vsp.file.job.domain.JobType;

public interface JobProcessor {

  JobType supports();

  void process(JobContext context);
}
