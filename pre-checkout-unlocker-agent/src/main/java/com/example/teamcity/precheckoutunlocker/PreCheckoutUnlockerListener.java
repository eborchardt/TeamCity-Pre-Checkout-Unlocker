package com.example.teamcity.precheckoutunlocker;

import java.io.File;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import jetbrains.buildServer.agent.AgentLifeCycleAdapter;
import jetbrains.buildServer.agent.AgentLifeCycleListener;
import jetbrains.buildServer.agent.AgentRunningBuild;
import jetbrains.buildServer.agent.BuildAgentConfiguration;
import jetbrains.buildServer.agent.BuildProgressLogger;
import jetbrains.buildServer.util.EventDispatcher;
import org.jetbrains.annotations.NotNull;

/**
 * On Windows agents, kills the processes that lock files in the checkout directory when a build
 * starts, before checkout. It runs only for a build with {@value #ENABLED_PARAMETER}{@code =true}.
 */
public class PreCheckoutUnlockerListener extends AgentLifeCycleAdapter {
  public static final String ENABLED_PARAMETER = PreCheckoutUnlockerConstants.ENABLED_PARAMETER;
  private static final String BLOCK_NAME = "Pre-checkout unlocker";
  private static final String BLOCK_TYPE = "pre-checkout-unlocker";

  private final BuildAgentConfiguration agentConfiguration;
  private final LockingProcessUnlocker unlocker = new LockingProcessUnlocker(new ProcessCommandRunner());

  public PreCheckoutUnlockerListener(@NotNull EventDispatcher<AgentLifeCycleListener> dispatcher,
                                     @NotNull BuildAgentConfiguration agentConfiguration) {
    this.agentConfiguration = agentConfiguration;
    dispatcher.addListener(this);
  }

  @Override
  public void buildStarted(@NotNull AgentRunningBuild runningBuild) {
    if (!isWindows()) return;

    BuildProgressLogger logger = runningBuild.getBuildLogger();
    Map<String, String> parameters = runningBuild.getSharedConfigParameters();
    String enabled = parameters.get(ENABLED_PARAMETER);
    if (!EnabledParameter.isEnabled(enabled)) {
      if (enabled != null) {
        logger.message(BLOCK_NAME + " is off for this build: " + ENABLED_PARAMETER + "=" + enabled
                       + ". Set it to true to turn it on.");
      }
      return;
    }

    logger.activityStarted(BLOCK_NAME, BLOCK_TYPE);
    try {
      File handleExe = HandleLocator.locate(parameters.get(HandleLocator.TOOL_PARAMETER),
                                            agentConfiguration.getAgentToolsDirectory());
      unlocker.unlock(handleExe, runningBuild.getCheckoutDirectory(), agentProcessTree(), new UnlockLog() {
        @Override
        public void message(String text) {
          logger.message(text);
        }

        @Override
        public void warning(String text) {
          logger.warning(text);
        }
      });
    } catch (RuntimeException e) {
      logger.warning(BLOCK_NAME + " failed: " + e + ". The build continues.");
    } finally {
      logger.activityFinished(BLOCK_NAME, BLOCK_TYPE);
    }
  }

  private static boolean isWindows() {
    return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
  }

  /** The agent JVM and its parent processes, such as the agent launcher and the service wrapper. */
  private static Set<Long> agentProcessTree() {
    Set<Long> pids = new HashSet<>();
    Optional<ProcessHandle> current = Optional.of(ProcessHandle.current());
    while (current.isPresent()) {
      pids.add(current.get().pid());
      current = current.get().parent();
    }
    return pids;
  }
}
