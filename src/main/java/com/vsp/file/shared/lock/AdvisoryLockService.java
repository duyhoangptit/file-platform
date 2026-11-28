package com.vsp.file.shared.lock;

public interface AdvisoryLockService {

  boolean tryLock(long lockKey);
}
