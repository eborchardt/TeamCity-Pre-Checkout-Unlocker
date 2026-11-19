package com.example.teamcity.precheckoutunlocker;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parses the output of {@code handle.exe /accepteula <path>}. Each handle line has the form
 * {@code <process name> pid: <pid> type: <type> <handle>: <path>}.
 */
public final class HandleOutputParser {
  static final String NO_MATCHES = "No matching handles found.";
  static final String NO_ADMIN_RIGHTS = "Make sure that you are an administrator.";
  private static final String PID_MARKER = "pid: ";

  private HandleOutputParser() {
  }

  public static boolean reportsNoMatches(String output) {
    return output != null && output.contains(NO_MATCHES);
  }

  public static boolean requiresAdministrator(String output) {
    return output != null && output.contains(NO_ADMIN_RIGHTS);
  }

  /** @return the locking processes, one per PID, in the order handle.exe first lists them */
  public static List<LockingProcess> parse(String output) {
    Map<Long, LockingProcess> byPid = new LinkedHashMap<>();
    if (output == null || output.trim().isEmpty() || output.contains(NO_MATCHES)) {
      return new ArrayList<>();
    }
    for (String line : output.split("\r?\n")) {
      int marker = line.indexOf(PID_MARKER);
      if (marker <= 0) continue;
      String name = line.substring(0, marker).trim();
      int start = marker + PID_MARKER.length();
      int end = start;
      while (end < line.length() && Character.isWhitespace(line.charAt(end))) end++;
      start = end;
      while (end < line.length() && Character.isDigit(line.charAt(end))) end++;
      if (end == start || name.isEmpty()) continue;
      long pid;
      try {
        pid = Long.parseLong(line.substring(start, end));
      } catch (NumberFormatException e) {
        continue;
      }
      byPid.putIfAbsent(pid, new LockingProcess(name, pid));
    }
    return new ArrayList<>(byPid.values());
  }
}
