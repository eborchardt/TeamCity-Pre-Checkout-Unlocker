package com.example.teamcity.precheckoutunlocker;

/** Names shared by the server and agent parts. */
public final class PreCheckoutUnlockerConstants {
  /** Id of the Sysinternals handle.exe tool that the Build Files Cleaner (Swabra) installs. */
  public static final String HANDLE_TOOL_ID = "SysinternalsHandle";
  /** Configuration parameter that holds the unpacked directory of the handle.exe tool on an agent. */
  public static final String HANDLE_TOOL_PARAMETER = "teamcity.tool." + HANDLE_TOOL_ID;
  /** Configuration parameter. Only {@code true} turns the unlocker on for a build; it is off by default. */
  public static final String ENABLED_PARAMETER = "teamcity.preCheckoutUnlocker.enabled";

  private PreCheckoutUnlockerConstants() {
  }
}
