package com.example.teamcity.precheckoutunlocker;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Finds the processes that hold handles in a directory with handle.exe and kills each process tree
 * with taskkill. Never throws: every failure becomes a warning, so the build continues.
 */
public final class LockingProcessUnlocker {
  static final long TIMEOUT_SECONDS = 60;
  private static final int MAX_OUTPUT_IN_LOG = 2000;

  private final CommandRunner runner;

  public LockingProcessUnlocker(CommandRunner runner) {
    this.runner = runner;
  }

  /**
   * @param handleExe handle.exe, or null when it is not installed
   * @param directory the directory to unlock
   * @param protectedPids processes that must never be killed, such as the agent itself
   * @return the processes that were killed
   */
  public List<LockingProcess> unlock(File handleExe, File directory, Set<Long> protectedPids, UnlockLog log) {
    List<LockingProcess> killed = new ArrayList<>();
    log.message("Starting locking process detection in " + directory + " before checkout");

    if (handleExe == null) {
      log.message("Swabra's handle.exe (" + HandleLocator.TOOL_ID + " tool) was not found on this agent. "
                  + "Install it under Administration | Tools. Skipping locking process detection.");
      return killed;
    }

    if (!directory.isDirectory()) {
      log.message("The checkout directory does not exist yet, so nothing can lock it.");
      reportKilled(killed, log);
      return killed;
    }

    List<LockingProcess> found;
    try {
      found = findLockingProcesses(handleExe, directory);
    } catch (HandleFailure e) {
      log.warning("Locking process detection failed: " + e.getMessage());
      reportKilled(killed, log);
      return killed;
    }

    StringBuilder list = new StringBuilder("Found " + count(found.size()) + " locking files in " + directory
                                           + (found.isEmpty() ? "" : ":"));
    for (LockingProcess p : found) list.append("\n  ").append(p);
    log.message(list.toString());

    for (LockingProcess p : found) {
      if (protectedPids.contains(p.getPid())) {
        log.warning("Skipped " + p + ": it is the TeamCity agent process or one of its parents");
        continue;
      }
      if (kill(p, log)) killed.add(p);
    }

    reportKilled(killed, log);
    return killed;
  }

  private List<LockingProcess> findLockingProcesses(File handleExe, File directory) throws HandleFailure {
    CommandRunner.Result result;
    try {
      result = runner.run(Arrays.asList(handleExe.getAbsolutePath(), "/accepteula", directory.getAbsolutePath()),
                          TIMEOUT_SECONDS);
    } catch (IOException e) {
      throw new HandleFailure("could not run " + handleExe + ": " + e.getMessage());
    }
    String output = result.getOutput() == null ? "" : result.getOutput();
    if (result.isTimedOut()) {
      throw new HandleFailure("handle.exe did not finish within " + TIMEOUT_SECONDS + " seconds");
    }
    if (HandleOutputParser.requiresAdministrator(output)) {
      throw new HandleFailure("handle.exe needs administrator rights. Run the agent as an administrator "
                              + "or as LocalSystem.");
    }
    if (result.getExitCode() != 0 && !HandleOutputParser.reportsNoMatches(output)) {
      throw new HandleFailure("handle.exe exited with code " + result.getExitCode() + ". Output:\n"
                              + truncate(output));
    }
    return HandleOutputParser.parse(output);
  }

  private boolean kill(LockingProcess p, UnlockLog log) {
    try {
      CommandRunner.Result result = runner.run(
        Arrays.asList("taskkill", "/F", "/T", "/PID", String.valueOf(p.getPid())), TIMEOUT_SECONDS);
      if (!result.isTimedOut() && result.getExitCode() == 0) {
        log.message("Killed " + p);
        return true;
      }
      String reason = result.isTimedOut()
                      ? "taskkill did not finish within " + TIMEOUT_SECONDS + " seconds"
                      : "taskkill exited with code " + result.getExitCode() + ": " + truncate(result.getOutput()).trim();
      log.warning("Failed to kill " + p + ": " + reason);
    } catch (IOException e) {
      log.warning("Failed to kill " + p + ": " + e.getMessage());
    }
    return false;
  }

  private static void reportKilled(List<LockingProcess> killed, UnlockLog log) {
    StringBuilder sb = new StringBuilder("Killed " + count(killed.size()));
    for (LockingProcess p : killed) sb.append("\n  ").append(p);
    log.message(sb.toString());
  }

  private static String count(int n) {
    return n + (n == 1 ? " process" : " processes");
  }

  private static String truncate(String s) {
    if (s == null) return "";
    return s.length() <= MAX_OUTPUT_IN_LOG ? s : s.substring(0, MAX_OUTPUT_IN_LOG) + "...";
  }

  private static final class HandleFailure extends Exception {
    HandleFailure(String message) {
      super(message);
    }
  }
}
