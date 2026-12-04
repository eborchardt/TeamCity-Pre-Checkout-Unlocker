# Pre-Checkout Unlocker

Status: deployed
Updated: 2026-12-04

## Request

I need a plugin that will force Windows agents to use swabra to kill any locking
processes in the working directory of a build before starting checkout. There
should be logging for this activity saying that it is starting. If swabra is not
found, it should just leave a log entry in the build log saying as much and
continue the build. It should also log how many processes are killed, even if it
is zero, and what the process and pid were.

## Summary

A server and agent plugin. Its agent part runs on Windows build agents before every build's checkout.
It uses the Sysinternals handle.exe that Swabra uses (agent tool
`SysinternalsHandle`) to find processes holding handles in the build's checkout
directory, kills each process tree, and logs each one, plus a count that it
logs even when the count is zero. A customer installs it as a sample.

Swabra keeps its locking-process logic in its own classloader and exposes no
API, so the plugin repeats the steps Swabra performs (find handle.exe, run it on
the directory, kill the reported PIDs) using only Open API and the JDK.

TeamCity delivers an installed tool to an agent only for builds that require
it. Swabra requires handle.exe only for builds with its feature's locking
detection on. The server part is a `ToolUsagesProvider` that requires the
`SysinternalsHandle` tool for every build on a Windows agent, so the agent part
finds it.

| Field | Value |
| -- | -- |
| Plugin Purpose | sample |
| Plugin Type | server and agent |
| Ticket | None |
| Plugin id | pre-checkout-unlocker |
| Java package | com.example.teamcity.precheckoutunlocker |
| Vendor | (blank) |
| Target TeamCity version | 2025.11.x (API 2025.11) |
| Java target | 11, from https://www.jetbrains.com/help/teamcity/2025.11/supported-platforms-and-environments.html ("Supported Java versions: OpenJDK and Oracle Java 11 … to 21") |
| Build | Gradle 8.12, rodm 1.5.5, Java |

## Behavior

0. Server, when it prepares a build for an agent: if the agent's OS name
   contains `Windows`, `HandleToolUsageProvider` returns the tools that
   `ParameterReferencesToolUsageDetector` finds for
   `%teamcity.tool.SysinternalsHandle%`. That is the installed handle.exe tool,
   or nothing when it is not installed. The agent downloads the tool in the
   "Updating tools for build" stage, before `buildStarted`.
1. `buildStarted` fires on the agent. This happens before the agent-side checkout
   and before the server-side checkout patch is applied.
2. If the agent OS is not Windows, do nothing and write no log output.
3. If the build's configuration parameter
   `teamcity.preCheckoutUnlocker.enabled` is not `true` (case-insensitive),
   stop. When the parameter is set to another value, log one line that the
   unlocker is off for this build first. When it is unset, write no log output.
4. Open a build log block named `Pre-checkout unlocker`. Log:
   `Starting locking process detection in <checkoutDir> before checkout`.
5. Find handle.exe:
   1. `teamcity.tool.SysinternalsHandle` from the build's shared configuration
      parameters. TeamCity sets it to the unpacked tool directory when the tool
      is installed. Use `<dir>\handle.exe`.
   2. Otherwise `<agentToolsDir>\SysinternalsHandle\handle.exe`.
   3. If neither file exists, log
      `Swabra's handle.exe (SysinternalsHandle tool) was not found on this agent. Install it under Administration | Tools. Skipping locking process detection.`,
      close the block, and continue the build.
6. If the checkout directory does not exist, log that there is nothing to
   unlock, log `Killed 0 processes`, and close the block.
7. Run `handle.exe /accepteula <checkoutDir>` with a 60-second timeout. Parse
   each line containing `pid: ` into (process name, PID), deduplicated by PID.
   Treat `No matching handles found.` or empty output as zero processes.
8. If handle.exe fails (non-zero exit, timeout, I/O error, or output saying
   `Make sure that you are an administrator.`), log a warning with the reason
   and output excerpt, log `Killed 0 processes`, close the block, and continue.
9. Log `Found N locking process(es):` followed by one line per process:
   `<name> (PID <pid>)`.
10. Skip, with a warning line, any PID that is the agent JVM or one of its
    ancestors (`ProcessHandle.current()` and its parent chain).
11. Kill each remaining process tree with `taskkill /F /T /PID <pid>` (60-second
    timeout). Log `Killed <name> (PID <pid>)` on exit code 0. Otherwise log a
    warning `Failed to kill <name> (PID <pid>): <taskkill output>`.
12. Log `Killed N process(es)`, followed by the name and PID of each one, and
    close the block. The build proceeds to checkout. The unlocker never fails
    the build: any unexpected exception is logged as a warning.

## Extension points

| Need | Type | Module | Source |
| -- | -- | -- | -- |
| Run before checkout | `AgentLifeCycleAdapter.buildStarted(AgentRunningBuild)` | agent | local source `agent-openapi/src/jetbrains/buildServer/agent/AgentLifeCycleListener.java` |
| Register the listener | `EventDispatcher<AgentLifeCycleListener>` | agent | local source, Swabra's `Swabra.java` registers the same way |
| Checkout directory, build parameters, build log | `AgentRunningBuild.getCheckoutDirectory()`, `getSharedConfigParameters()`, `getBuildLogger()` | agent | local source `agent-openapi/src/jetbrains/buildServer/agent/AgentRunningBuild.java` |
| Agent tools directory | `BuildAgentConfiguration.getAgentToolsDirectory()` | agent | local source `agent-openapi/src/jetbrains/buildServer/agent/BuildAgentConfiguration.java` |
| Log block, messages, warnings | `BuildProgressLogger.activityStarted/activityFinished`, `message`, `warning` | agent | local source `runtime-util/src/jetbrains/buildServer/agent/BuildProgressLogger.java` |
| handle.exe location | config parameter `teamcity.tool.SysinternalsHandle` | agent | local source `agent-core/.../tools/ToolAgentConfigurationImpl.java` (sets `teamcity.tool.<id>`), `external-repos/swabra/server/.../HandleToolType.java` (`HANDLE_TOOL = "SysinternalsHandle"`) |
| handle.exe invocation and output format | (reimplemented) | agent | local source `common/src/jetbrains/buildServer/windows/LockingProcessesFinder.java` |
| Deliver handle.exe to Windows agents | `ToolUsagesProvider` | server | local source `server-tools-api/src/jetbrains/buildServer/tools/ToolUsagesProvider.java`, called from `server-core/.../RunningBuildImpl.java` when the agent build is prepared |
| Resolve the tool reference to the installed tool | `ParameterReferencesToolUsageDetector.getToolUsagesFromParameters` | server | local source `server-tools-api/.../impl/ParameterReferencesToolUsageDetector.java`; the bundled inspections plugin uses it the same way (`InspectionToolUsageProvider`). Returns nothing when the tool is not installed |
| Agent OS | `SBuildAgent.getOperatingSystemName()` | server | Open API |

`BundledToolsRegistry` (what Swabra uses) and `LockingProcessesFinder` and
`ProcessTreeTerminator` exist only in internal modules (`agent-core`,
`common`), confirmed against the published 2025.11 jars. The plugin does not
use them.

## Settings

| Name | Type | Default | Required | Secret |
| -- | -- | -- | -- | -- |
| `teamcity.preCheckoutUnlocker.enabled` (configuration parameter, opt-in) | boolean | unset (off) | No | No |

## Module layout

```
pre-checkout-unlocker/
├── pre-checkout-unlocker-common/
├── pre-checkout-unlocker-agent/
└── pre-checkout-unlocker-server/
```

- `PreCheckoutUnlockerListener` (agent): `AgentLifeCycleAdapter`. Registers with
  the event dispatcher, checks OS and opt-in, adapts the build logger, calls
  `LockingProcessUnlocker`.
- `LockingProcessUnlocker` (agent): steps 5 to 12. TeamCity-free: depends on
  `UnlockLog`, `CommandRunner`, and a protected-PID set.
- `HandleLocator` (agent): resolves handle.exe from the parameter value and the
  tools directory. TeamCity-free.
- `HandleOutputParser` (agent): parses handle.exe stdout into `LockingProcess`
  records, detects "no handles" and "not an administrator". TeamCity-free.
- `LockingProcess` (agent): name and PID value class.
- `CommandRunner` / `ProcessCommandRunner` (agent): run a command with a timeout
  through `ProcessBuilder`, return exit code and output.
- `UnlockLog` (agent): `message` / `warning` interface, adapted to
  `BuildProgressLogger`.
- `META-INF/build-agent-plugin-pre-checkout-unlocker.xml` (agent): Spring bean.
- `PreCheckoutUnlockerConstants` (common): tool id, tool parameter, opt-in
  parameter, shared by server and agent.
- `HandleToolUsageProvider` (server): `ToolUsagesProvider`. Requires the
  `SysinternalsHandle` tool for builds on Windows agents, through
  `ParameterReferencesToolUsageDetector.getToolUsagesFromParameters`.
- `META-INF/build-server-plugin-pre-checkout-unlocker.xml` (server): Spring
  bean.
- Server descriptor: `allowRuntimeReload`, `nodeResponsibilitiesAware = true`.
  The provider holds no state and runs on whichever node starts a build.

## UI

None.

## Tests

JUnit 5, TeamCity-free classes only:

- `HandleOutputParserTest`: typical multi-line output, duplicate PIDs, process
  names with spaces, "No matching handles found.", empty output, admin-rights
  message, malformed pid lines.
- `HandleLocatorTest`: parameter wins, tools-dir fallback, neither present.
- `LockingProcessUnlockerTest` with a fake `CommandRunner` and recording
  `UnlockLog`: handle not found (log line, no commands run), directory missing
  (`Killed 0`), zero processes (`Killed 0`), two processes killed (count, names,
  PIDs), protected PID skipped, taskkill failure (warning, not counted),
  handle.exe failure (warning, `Killed 0`).
- `HandleToolUsageProviderTest`: `isWindows` for Windows, Linux, macOS, null and unknown OS names. The provider glue is covered by the deploy check.

## Deploy check

- Server: docker-repro, `jetbrains/teamcity-server:2025.11.3` (latest 2025.11
  patch, to confirm at deploy), new workspace
  `workspace/teamcity-plugins/pre-checkout-unlocker/docker-repro`, with 1 agent.
- Expected in `/app/rest/server/plugins`: `pre-checkout-unlocker`
- Agent smoke build: the docker-repro agent is Linux, so a build there only
  confirms the plugin loads and stays silent on non-Windows. The kill path needs
  a Windows agent: the local agent at `c:\teamcity\buildagent` could be pointed
  at the repro server, or the user runs the smoke build on a Windows agent of
  their own. The smoke build is a Command Line step on Windows that starts a
  process that holds a file open in the checkout directory and leaves it running
  (for example `start "" powershell -NoProfile -Command "$f=[IO.File]::Open('lock.txt','OpenOrCreate'); Start-Sleep 3600"`),
  followed by a second run of the build, whose log must show the process found
  and killed.

## Risks

- Built-in alternative: a Swabra build feature with **Locking processes: Kill**,
  applied to every configuration through a default template on the Root
  project. Not chosen because Swabra only looks for locking processes when its
  own cleanup hits a locked file. It does not scan unconditionally before every
  checkout.
- handle.exe needs administrator rights. An agent that runs as a non-admin user
  gets a warning and no kills.
- Killing is aggressive: any process with a handle in the checkout directory is
  killed, including an engineer's IDE or Explorer window on that agent machine,
  or a process from another build running in the same directory, which normally
  cannot happen.
- Ordering against Swabra's own `buildStarted` cleanup is not defined. Both can
  run; the result is the same.
- `teamcity.tool.<id>` is the parameter that tool installation writes. The
  parameter name is not documented as Open API. The tools-directory fallback
  covers a change.
- handle.exe output format (`<name> pid: <n> type: …`) is parsed by text. The
  parsing matches TeamCity's own parser.
- End-to-end kill behavior cannot be verified on the Linux docker-repro agent.
- The tool is delivered to every build on a Windows agent, including builds
  that opt out of the kill. It is about 750 KB and downloaded once per agent.
- `ParameterReferencesToolUsageDetector` lives in an `impl` package of the
  public `server-tools-api` module. A bundled plugin uses it, but it is less
  stable than core Open API.

## Defaulted decisions

| Item | Default used |
| -- | -- |
| Language and build | Java, Gradle 8.12, rodm 1.5.5 |
| Java package | `com.example.teamcity.precheckoutunlocker` |
| Vendor | blank (sample) |
| Unit tests | Yes |
| Target patch version for deploy | 2025.11.3, the latest 2025.11 patch (to confirm) |
| Opt-in parameter name | `teamcity.preCheckoutUnlocker.enabled` |
| Non-Windows agents | Skip with no log output |
| handle.exe and taskkill timeouts | 60 seconds each |
| Protected processes | Agent JVM and its ancestors |
| Log format | A `Pre-checkout unlocker` block with normal messages, warnings for failures |
| Files written | None |
| Executables shipped | None (uses the agent's installed handle.exe and Windows `taskkill`) |

## Change log

| Date | Change |
| -- | -- |
| 2026-11-19 | Plan drafted |
| 2026-11-19 | Gate 1 accepted. Implemented agent listener, unlocker, handle locator and parser, tests, README. `handle.exe` exit codes other than 0 are accepted when the output says "No matching handles found." |
| 2026-11-19 | Built on TeamCity http://localhost:8100 (2026.2.2), build #1 (id 403), agent `ip_172.19.0.1` (Windows 11). 17 tests passed. Zip in `dist/`. Source served by git daemon on port 9419, because another daemon held 9418 on IPv6. The CLI PKCE token created the project without `project-config.xml`. A re-login and a description update wrote it. |
| 2026-11-19 | Deploy check on 8100 (2026.2.2, manual upload by the user): plugin loaded; smoke runs #1 and #2 on the Windows agent showed the "not found" path before checkout. Found that handle.exe reaches an agent only for builds that require it. Gate 1 re-approved for a server part: `HandleToolUsageProvider` plus a common module. Status back to `planned`. |
| 2026-11-19 | Implemented the server part (`HandleToolUsageProvider`, Spring XML, test) and the common module (`PreCheckoutUnlockerConstants`). Version 1.1.0. README explains the tool delivery and the bare `handle.exe` upload. |
| 2026-11-19 | Built 1.1.0 on 8100, build #3 (id 601), agent-1: Gradle `BUILD SUCCESSFUL`, 19 tests passed, zip in `dist/`. The build shows FAILURE only because of a Qodana step that was added to the configuration outside this plan and fails without a Docker socket on the agent. |
| 2026-11-19 | Deploy check of 1.1.0 on 8100: the unlocker ran twice per build, because the server kept both uploaded zips (versioned file names), and the agent loaded `pre-checkout-unlocker-agent-1.0.0` next to `-1.1.0`. Smoke #4 reported 0 because Build #4 (id 506), which shares the checkout directory, had already killed smoke #3's locker (PID 54624). A manual smoke run (id 801) found and killed a live locker (PID 27460). Fix: server and agent zips are both named `pre-checkout-unlocker.zip`; version 1.2.0. |
| 2026-11-19 | Deployed 1.2.0 to http://localhost:8100 (2026.2.2, newer than the 2025.11 target), uploaded by the user as `pre-checkout-unlocker.zip` after deleting the 1.0.0 and 1.1.0 files. Checked by the skill: plugin loaded at 1.2.0, no plugin errors in node1, node2 or agent logs, server holds one zip, agent holds one `pre-checkout-unlocker` directory. Windows smoke builds on agent `ip_172.19.0.1` (LocalSystem): #1/#2 handle.exe missing (before the tool was installed); #7 and #8 found and killed the previous run's locker with name and PID, one block each; #9 opt-out line only; #10 Found 0 / Killed 0; tool delivered by the server part in every run. Confirmed by the user rather than the skill: the upload, enable, and node1 reload. |
| 2026-12-04 | 1.3.0: the unlocker is opt-in. It runs only when `teamcity.preCheckoutUnlocker.enabled` is `true`, so a customer can try it on a few build configurations first. A project value cannot be overridden per agent from `buildAgent.properties`, because project and build configuration parameters take priority over agent configuration values. New `EnabledParameter` with `EnabledParameterTest`. Built locally with `gradlew clean build serverPlugin`: 22 tests passed. |
| 2026-12-04 | Deployed 1.3.0 to http://localhost:8100 (2026.2.2); the user reloaded it in the UI, the server reports only 1.3.0 loaded, and the agent holds `pre-checkout-unlocker-agent-1.3.0.jar`. Clean checkout smoke runs of `PcuVcsSettings_SmokeVcsSettings` (server-side checkout, "Delete all files before the build", settings from VCS) on agent `ip_172.19.0.1`, parameters passed as custom build parameters: #5 unset, no block, locker started; #6 unset, failed to start with `Failed to delete file: ...smoke-lock.txt` (control); #7 `true`, killed the locker before "Clean build enabled", success; #8 `false`, one "off" line, locker started; #9 `true`, killed #8's locker before the clean stage, success. |
