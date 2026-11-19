# Pre-Checkout Unlocker

Status: built
Updated: 2026-11-19

## Request

I need a plugin that will force Windows agents to use swabra to kill any locking
processes in the working directory of a build before starting checkout. There
should be logging for this activity saying that it is starting. If swabra is not
found, it should just leave a log entry in the build log saying as much and
continue the build. It should also log how many processes are killed, even if it
is zero, and what the process and pid were.

## Summary

An agent plugin that runs on Windows build agents before every build's checkout.
It uses the Sysinternals handle.exe that Swabra uses (agent tool
`SysinternalsHandle`) to find processes holding handles in the build's checkout
directory, kills each process tree, and logs each one, plus a count that it
logs even when the count is zero. A customer installs it as a sample.

Swabra keeps its locking-process logic in its own classloader and exposes no
API, so the plugin repeats the steps Swabra performs (find handle.exe, run it on
the directory, kill the reported PIDs) using only Open API and the JDK.

| Field | Value |
| -- | -- |
| Plugin Purpose | sample |
| Plugin Type | agent (packaged in a server plugin zip) |
| Ticket | None |
| Plugin id | pre-checkout-unlocker |
| Java package | com.example.teamcity.precheckoutunlocker |
| Vendor | (blank) |
| Target TeamCity version | 2025.11.x (API 2025.11) |
| Java target | 11, from https://www.jetbrains.com/help/teamcity/2025.11/supported-platforms-and-environments.html ("Supported Java versions: OpenJDK and Oracle Java 11 … to 21") |
| Build | Gradle 8.12, rodm 1.5.5, Java |

## Behavior

1. `buildStarted` fires on the agent. This happens before the agent-side checkout
   and before the server-side checkout patch is applied.
2. If the agent OS is not Windows, do nothing and write no log output.
3. If the build's configuration parameter
   `teamcity.preCheckoutUnlocker.enabled` is `false` (case-insensitive), log
   one line that the unlocker is disabled for this build, and stop.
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

`BundledToolsRegistry` (what Swabra uses) and `LockingProcessesFinder` and
`ProcessTreeTerminator` exist only in internal modules (`agent-core`,
`common`), confirmed against the published 2025.11 jars. The plugin does not
use them.

## Settings

| Name | Type | Default | Required | Secret |
| -- | -- | -- | -- | -- |
| `teamcity.preCheckoutUnlocker.enabled` (build configuration parameter) | boolean | `true` | No | No |

## Module layout

```
pre-checkout-unlocker/
├── pre-checkout-unlocker-agent/
└── pre-checkout-unlocker-server/
```

- `PreCheckoutUnlockerListener` (agent): `AgentLifeCycleAdapter`. Registers with
  the event dispatcher, checks OS and opt-out, adapts the build logger, calls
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
- server subproject: no classes. Packages the agent zip with the server
  descriptor (`allowRuntimeReload`, `nodeResponsibilitiesAware = true`: no
  server-side behavior, safe on every node).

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

## Defaulted decisions

| Item | Default used |
| -- | -- |
| Language and build | Java, Gradle 8.12, rodm 1.5.5 |
| Java package | `com.example.teamcity.precheckoutunlocker` |
| Vendor | blank (sample) |
| Unit tests | Yes |
| Target patch version for deploy | 2025.11.3, the latest 2025.11 patch (to confirm) |
| Opt-out parameter name | `teamcity.preCheckoutUnlocker.enabled` |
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
