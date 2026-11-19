package com.example.teamcity.precheckoutunlocker;

import java.io.IOException;
import java.util.List;

/** Runs an external command and returns its exit code and combined output. */
public interface CommandRunner {

  Result run(List<String> command, long timeoutSeconds) throws IOException;

  final class Result {
    private final int exitCode;
    private final String output;
    private final boolean timedOut;

    public Result(int exitCode, String output, boolean timedOut) {
      this.exitCode = exitCode;
      this.output = output;
      this.timedOut = timedOut;
    }

    public int getExitCode() {
      return exitCode;
    }

    public String getOutput() {
      return output;
    }

    public boolean isTimedOut() {
      return timedOut;
    }
  }
}
