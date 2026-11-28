package com.vsp.file.job.application;

import com.vsp.file.job.domain.Job;
import com.vsp.file.job.domain.JobRepository;
import com.vsp.file.shared.auth.ResourceOwnerLookup;
import com.vsp.file.shared.auth.ResourceType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class JobOwnerLookup implements ResourceOwnerLookup {

  private final JobRepository jobRepository;

  public JobOwnerLookup(JobRepository jobRepository) {
    this.jobRepository = jobRepository;
  }

  @Override
  public ResourceType supports() {
    return ResourceType.JOB;
  }

  @Override
  public Optional<UUID> findOwnerId(String resourceId) {
    UUID id;
    try {
      id = UUID.fromString(resourceId);
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
    return jobRepository.findById(id).map(Job::getCreatedBy);
  }
}
