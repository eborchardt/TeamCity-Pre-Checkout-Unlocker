package com.example.teamcity.precheckoutunlocker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LockingProcessUnlockerTest {

  @TempDir
  Path temp;

  private final FakeRunner runner = new FakeRunner();
  private final RecordingLog log = new RecordingLog();
  private final LockingProcessUnlocker unlocker = new LockingProcessUnlocker(runner);
  private File handle;
  private File checkoutDir;

  @BeforeEach
  void setUp() {
    handle = temp.resolve("handle.exe").toFile();
    checkoutDir = temp.toFile();
  }

  @Test
  void handleNotFoundLogsAndRunsNothing() {
    List<LockingProcess> killed = unlocker.unlock(null, checkoutDir, Collections.emptySet(), log);

    assertTrue(killed.isEmpty());
    assertTrue(runner.commands.isEmpty());
    assertTrue(log.messages.get(0).startsWith("Starting locking process detection in "));
    assertTrue(log.messages.get(1).contains("handle.exe (SysinternalsHandle tool) was not found"));
    assertTrue(log.warnings.isEmpty());
  }

  @Test
  void missingCheckoutDirectoryReportsZeroKilled() {
    unlocker.unlock(handle, temp.resolve("absent").toFile(), Collections.emptySet(), log);

    assertTrue(runner.commands.isEmpty());
    assertEquals("Killed 0 processes", last(log.messages));
  }

  @Test
  void noLockingProcessesReportsZeroKilled() {
    runner.results.add(new CommandRunner.Result(0, "No matching handles found.", false));

    List<LockingProcess> killed = unlocker.unlock(handle, checkoutDir, Collections.emptySet(), log);

    assertTrue(killed.isEmpty());
    assertEquals(Arrays.asList(handle.getAbsolutePath(), "/accepteula", checkoutDir.getAbsolutePath()),
                 runner.commands.get(0));
    assertTrue(log.messages.contains("Found 0 processes locking files in " + checkoutDir));
    assertEquals("Killed 0 processes", last(log.messages));
  }

  @Test
  void handleExitingNonZeroWithNoMatchesIsNotAFailure() {
    runner.results.add(new CommandRunner.Result(1, "No matching handles found.", false));

    unlocker.unlock(handle, checkoutDir, Collections.emptySet(), log);

    assertTrue(log.warnings.isEmpty());
    assertEquals("Killed 0 processes", last(log.messages));
  }

  @Test
  void killsEachProcessTreeAndReportsNamesAndPids() {
    runner.results.add(new CommandRunner.Result(0,
      "devenv.exe pid: 4120 type: File 1A4: x\nMSBuild.exe pid: 77 type: File 48: y\n", false));
    runner.results.add(new CommandRunner.Result(0, "SUCCESS", false));
    runner.results.add(new CommandRunner.Result(0, "SUCCESS", false));

    List<LockingProcess> killed = unlocker.unlock(handle, checkoutDir, Collections.emptySet(), log);

    assertEquals(2, killed.size());
    assertEquals(Arrays.asList("taskkill", "/F", "/T", "/PID", "4120"), runner.commands.get(1));
    assertEquals(Arrays.asList("taskkill", "/F", "/T", "/PID", "77"), runner.commands.get(2));
    assertTrue(log.messages.contains("Killed devenv.exe (PID 4120)"));
    assertTrue(log.messages.contains("Killed MSBuild.exe (PID 77)"));
    assertEquals("Killed 2 processes\n  devenv.exe (PID 4120)\n  MSBuild.exe (PID 77)", last(log.messages));
  }

  @Test
  void skipsProtectedProcesses() {
    runner.results.add(new CommandRunner.Result(0, "java.exe pid: 10 type: File 4: x\n", false));

    List<LockingProcess> killed = unlocker.unlock(handle, checkoutDir, new HashSet<>(Arrays.asList(10L)), log);

    assertTrue(killed.isEmpty());
    assertEquals(1, runner.commands.size());
    assertTrue(log.warnings.get(0).startsWith("Skipped java.exe (PID 10)"));
    assertEquals("Killed 0 processes", last(log.messages));
  }

  @Test
  void failedKillIsAWarningAndNotCounted() {
    runner.results.add(new CommandRunner.Result(0, "a.exe pid: 5 type: File 4: x\n", false));
    runner.results.add(new CommandRunner.Result(128, "ERROR: Access is denied.", false));

    List<LockingProcess> killed = unlocker.unlock(handle, checkoutDir, Collections.emptySet(), log);

    assertTrue(killed.isEmpty());
    assertEquals("Failed to kill a.exe (PID 5): taskkill exited with code 128: ERROR: Access is denied.",
                 log.warnings.get(0));
    assertEquals("Killed 0 processes", last(log.messages));
  }

  @Test
  void singularCount() {
    runner.results.add(new CommandRunner.Result(0, "a.exe pid: 5 type: File 4: x\n", false));
    runner.results.add(new CommandRunner.Result(0, "SUCCESS", false));

    unlocker.unlock(handle, checkoutDir, Collections.emptySet(), log);

    assertEquals("Killed 1 process\n  a.exe (PID 5)", last(log.messages));
  }

  @Test
  void handleFailuresAreWarnings() {
    runner.results.add(new CommandRunner.Result(-1, "Make sure that you are an administrator.", false));
    unlocker.unlock(handle, checkoutDir, Collections.emptySet(), log);
    assertTrue(log.warnings.get(0).contains("administrator rights"));
    assertEquals("Killed 0 processes", last(log.messages));

    runner.results.add(new CommandRunner.Result(-1, "", true));
    unlocker.unlock(handle, checkoutDir, Collections.emptySet(), log);
    assertTrue(log.warnings.get(1).contains("did not finish within 60 seconds"));

    runner.failNext = new IOException("CreateProcess error=5");
    unlocker.unlock(handle, checkoutDir, Collections.emptySet(), log);
    assertTrue(log.warnings.get(2).contains("CreateProcess error=5"));
    assertEquals("Killed 0 processes", last(log.messages));
  }

  private static String last(List<String> list) {
    return list.get(list.size() - 1);
  }

  private static final class FakeRunner implements CommandRunner {
    final List<List<String>> commands = new ArrayList<>();
    final Deque<Result> results = new ArrayDeque<>();
    IOException failNext;

    @Override
    public Result run(List<String> command, long timeoutSeconds) throws IOException {
      commands.add(command);
      if (failNext != null) {
        IOException e = failNext;
        failNext = null;
        throw e;
      }
      return results.removeFirst();
    }
  }

  private static final class RecordingLog implements UnlockLog {
    final List<String> messages = new ArrayList<>();
    final List<String> warnings = new ArrayList<>();

    @Override
    public void message(String text) {
      messages.add(text);
    }

    @Override
    public void warning(String text) {
      warnings.add(text);
    }
  }
}
