package com.example.teamcity.precheckoutunlocker;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import jetbrains.buildServer.serverSide.SBuildAgent;
import jetbrains.buildServer.serverSide.SRunningBuild;
import jetbrains.buildServer.tools.ToolUsagesProvider;
import jetbrains.buildServer.tools.ToolVersion;
import jetbrains.buildServer.tools.impl.ParameterReferencesToolUsageDetector;
import org.jetbrains.annotations.NotNull;

/**
 * Makes TeamCity deliver the Sysinternals handle.exe tool to every build on a Windows agent.
 * TeamCity sends an installed tool to an agent only for builds that require it, and the Build Files
 * Cleaner (Swabra) requires handle.exe only when its own build feature detects locking processes.
 * When the tool is not installed on the server, this provider requires nothing.
 */
public class HandleToolUsageProvider implements ToolUsagesProvider {
  private static final String TOOL_REFERENCE = "%" + PreCheckoutUnlockerConstants.HANDLE_TOOL_PARAMETER + "%";

  private final ParameterReferencesToolUsageDetector detector;

  public HandleToolUsageProvider(@NotNull ParameterReferencesToolUsageDetector detector) {
    this.detector = detector;
  }

  @NotNull
  @Override
  public List<ToolVersion> getRequiredTools(@NotNull SRunningBuild build) {
    SBuildAgent agent = build.getAgent();
    if (!isWindows(agent.getOperatingSystemName())) return Collections.emptyList();
    return detector.getToolUsagesFromParameters(
      build, Collections.singletonMap(PreCheckoutUnlockerConstants.HANDLE_TOOL_PARAMETER, TOOL_REFERENCE));
  }

  static boolean isWindows(String operatingSystemName) {
    return operatingSystemName != null && operatingSystemName.toLowerCase(Locale.ROOT).contains("windows");
  }
}
