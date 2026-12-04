# Pre-Checkout Unlocker

A TeamCity plugin for TeamCity 2025.11, with a server part and an agent part. On Windows build agents, it kills
processes that hold files open in the build's checkout directory, before the
checkout starts.

## What it does

The plugin is off by default. It runs only for builds that turn it on, see
[Turning it on](#turning-it-on).

When such a build starts on a Windows agent, before checkout, the plugin adds a
`Pre-checkout unlocker` block to the build log and:

1. Logs that locking process detection is starting in the checkout directory.
2. Finds the Sysinternals `handle.exe` that the Build Files Cleaner (Swabra)
   uses, installed as the agent tool `SysinternalsHandle`. If it is not
   installed, the plugin logs that and the build continues.
3. Runs `handle.exe` on the checkout directory and logs each locking process by
   name and PID.
4. Kills each locking process and its child processes with `taskkill /F /T`. It
   never kills the TeamCity agent process or its parent processes.
5. Logs how many processes were killed, including zero, with the name and PID of
   each one.

A failure, such as missing administrator rights or a process that cannot be
killed, is logged as a warning. The plugin never fails a build. On Linux and
macOS agents, it does nothing.

### Requirements

- Install `handle.exe` on the server: **Administration | Tools**, choose
  **Install tool**, select **Sysinternals handle.exe**, and either let TeamCity
  download it or upload the `handle.exe` file from the Sysinternals Handle
  package. Upload the bare `handle.exe`, not the zip.
- The plugin's server part makes TeamCity deliver the tool to Windows agents
  for every build. Without it, TeamCity sends handle.exe only to builds that use
  the Build Files Cleaner (Swabra) feature with locking process detection.
- `handle.exe` needs administrator rights. Run the Windows agent service as
  LocalSystem or as an administrator account.

### Turning it on

Add the configuration parameter `teamcity.preCheckoutUnlocker.enabled` with the
value `true` to a build configuration or a project. A project value applies to
all its subprojects and build configurations. Start with a few build
configurations, and add it to a parent project when the results are good.

Any other value, or no value, leaves the plugin off. When the parameter is set
to another value, such as `false` in one build configuration of an enabled
project, the build log has one line saying that the plugin is off.

### Caution

The plugin kills any process with a handle in the checkout directory. That
includes an IDE, a terminal or an Explorer window that someone has open in that
directory on the agent machine.

## Build

Requires JDK 11 or later.

```bash
./gradlew build serverPlugin
```

The plugin zip is
`pre-checkout-unlocker-server/build/distributions/pre-checkout-unlocker.zip`. Keep that file name when you upload it, so each new version replaces the previous one.

## Install

1. In TeamCity, open **Administration | Plugins** and click **Upload plugin
   zip**. Select the zip from the build.
2. Choose **Enable...** in the plugin's row. No server restart is needed.
3. The agents download the plugin and restart when they are idle.
