package com.example.teamcity.precheckoutunlocker;

import java.io.File;

/**
 * Finds the Sysinternals handle.exe that Swabra uses. TeamCity installs it as the agent tool
 * {@value #TOOL_ID} and publishes its unpacked directory as the configuration parameter
 * {@value #TOOL_PARAMETER}.
 */
public final class HandleLocator {
  public static final String TOOL_ID = PreCheckoutUnlockerConstants.HANDLE_TOOL_ID;
  public static final String TOOL_PARAMETER = PreCheckoutUnlockerConstants.HANDLE_TOOL_PARAMETER;
  public static final String HANDLE_EXE = "handle.exe";

  private HandleLocator() {
  }

  /**
   * @param toolParameterValue value of {@value #TOOL_PARAMETER}, or null when the build does not have it
   * @param agentToolsDirectory the agent's tools directory, or null when unknown
   * @return handle.exe, or null when it is not installed
   */
  public static File locate(String toolParameterValue, File agentToolsDirectory) {
    if (toolParameterValue != null && !toolParameterValue.trim().isEmpty()) {
      File candidate = new File(toolParameterValue.trim(), HANDLE_EXE);
      if (candidate.isFile()) return candidate;
    }
    if (agentToolsDirectory != null) {
      File candidate = new File(new File(agentToolsDirectory, TOOL_ID), HANDLE_EXE);
      if (candidate.isFile()) return candidate;
    }
    return null;
  }
}
