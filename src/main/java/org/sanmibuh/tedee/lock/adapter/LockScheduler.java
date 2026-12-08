package org.sanmibuh.tedee.lock.adapter;

public interface LockScheduler {

  void schedule(int deviceId, String cronExpression);

  void cancel(int deviceId, String cronExpression);
}
