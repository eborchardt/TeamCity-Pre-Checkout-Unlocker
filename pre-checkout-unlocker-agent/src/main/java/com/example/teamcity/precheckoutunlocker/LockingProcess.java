package com.example.teamcity.precheckoutunlocker;

import java.util.Objects;

/** A process that holds a handle in the scanned directory, as handle.exe reports it. */
public final class LockingProcess {
  private final String name;
  private final long pid;

  public LockingProcess(String name, long pid) {
    this.name = name;
    this.pid = pid;
  }

  public String getName() {
    return name;
  }

  public long getPid() {
    return pid;
  }

  @Override
  public String toString() {
    return name + " (PID " + pid + ")";
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof LockingProcess)) return false;
    LockingProcess that = (LockingProcess) o;
    return pid == that.pid && Objects.equals(name, that.name);
  }

  @Override
  public int hashCode() {
    return Objects.hash(name, pid);
  }
}
