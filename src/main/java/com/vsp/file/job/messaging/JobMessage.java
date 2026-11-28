package com.vsp.file.job.messaging;

import com.vsp.file.job.domain.JobType;
import java.util.UUID;

public record JobMessage(UUID jobId, JobType jobType) {}
