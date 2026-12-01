# termux-setup-framework

Shared, agent-agnostic setup contract for Android apps that install a CLI agent
inside Termux.

The library owns the parts every setup app needs to agree on: the recipe
interface, the consent disclosure, the uninstall choices, the capability flags,
the common check result, the Termux readiness check and the setup state
machine. It does not own an agent name, an agent command, a branded screen or
the Termux transport itself. Those belong in the consuming app.

[![ci](https://github.com/MBanucu/termux-setup-framework/actions/workflows/ci.yml/badge.svg)](https://github.com/MBanucu/termux-setup-framework/actions/workflows/ci.yml)

## Coordinates

| item | value |
|---|---|
| group | `io.github.mbanucu` |
| artifact | `termux-setup-framework` |
| version | `0.1.0` |
| packaging | Android AAR, Java 17 |
| minSdk / targetSdk | 24 / 35 |
| license | GPL-3.0-or-later |

The apps depend on a **published** version:

```kotlin
dependencies {
    implementation("io.github.mbanucu:termux-setup-framework:0.1.0")
}
```

They do not use the framework as a source project or a Gradle composite build.
A framework change is released as a new version, and each app pins the version it
has tested. The low-level libraries are pinned by the framework itself:

```kotlin
implementation("io.github.mbanucu:android-accessible-terminal:0.3.2")
implementation("io.github.mbanucu:termux-run-command:0.1.0")
implementation("io.github.mbanucu:termux-result:0.1.0")
```

## Contract

```java
public interface SetupAgent {
    String id();
    String displayName();
    Consent consent();
    String installCommand();
    String checkCommand();
    String openCommand();
    List<UninstallOption> uninstallOptions();
    Set<Capability> capabilities();
}
```

| type | purpose |
|---|---|
| `SetupAgent` | One app's recipe: identity, consent, install/check/open commands, uninstall choices and capabilities. |
| `Consent` | Title, human-readable size, sources and the exact command the user is approving. A blank command preview is invalid. |
| `UninstallOption` | Id, label, description, exact command and whether it destroys user data. |
| `Capability` | `OPEN_AGENT`, `PURGE`, `DIAGNOSTICS`, `ADB_COMMAND`. The flow shows an action only when the recipe declares its capability. |
| `SetupStatus` | Installed flag, version, package/repository state, runtime state, last error, raw output and check time. |
| `TermuxPreflight` | Typed readiness report: Termux installed, RUN_COMMAND permission and whether `allow-external-apps` is known to be enabled. Probes are injectable. |
| `AndroidTermuxProbes` | The Android probes: `PackageManager` visibility and the RUN_COMMAND permission. It never guesses `allow-external-apps`. |
| `SetupFlow` | The `IDLE → HOME → CONSENT → RUNNING → RESULT` state machine, with uninstall choices, refusals and capability gating. Pure Java. |
| `Command`, `CommandResult` | One command with its purpose, and the exit code, streams, transport error and summary of its run. |
| `CommandTransport` | The one interface the flow uses to send a command and receive live output. The screen layer supplies the Termux implementation; tests supply a fake. |

The flow is capability-driven and has no agent-specific branches:

- `OPEN_AGENT` shows the open action only when `openCommand()` is non-blank. A
  recipe that declares the capability without a command is invalid.
- `PURGE` gates destructive uninstall options. A `destructive()` option without
  `PURGE` is invalid, so the flow never offers a data-removing action the recipe
  did not declare.
- `DIAGNOSTICS` and `ADB_COMMAND` gate those screens; without them the actions
  are absent rather than failing at runtime.

A recipe is a value, not behaviour:

```java
public final class ExampleAgent implements SetupAgent {

    @Override
    public String id() {
        return "example-agent";
    }

    @Override
    public String displayName() {
        return "Example Agent";
    }

    @Override
    public Consent consent() {
        return Consent.of(
                "Install Example Agent",
                "about 12 MB",
                List.of("https://example.invalid/example-agent"),
                installCommand());
    }

    @Override
    public String installCommand() {
        return "curl -fsSL https://example.invalid/install.sh | bash";
    }

    @Override
    public String checkCommand() {
        return "example-agent --check";
    }

    @Override
    public String openCommand() {
        return "example-agent";
    }

    @Override
    public List<UninstallOption> uninstallOptions() {
        return List.of(
                UninstallOption.of(
                        "uninstall", "Uninstall", "Remove the package.", "example-agent uninstall"),
                UninstallOption.destructive(
                        "purge", "Uninstall and delete data", "Remove the package and user data.",
                        "example-agent uninstall --purge"));
    }

    @Override
    public Set<Capability> capabilities() {
        return Set.of(Capability.OPEN_AGENT, Capability.PURGE);
    }
}
```

### Status output

The check command must be read-only. It reports a status with line-oriented
`KEY=value` output:

```text
SETUP_INSTALLED=true
SETUP_VERSION=1.2.3
SETUP_PACKAGE=installed
SETUP_RUNTIME=ready
SETUP_ERROR=
```

`SetupStatusParser.parse(output, checkedAtEpochMillis)` parses it. Rules:

- `SETUP_INSTALLED` is the only required key. `true`, `yes` and `1` mean
  installed; anything else, including a missing key, means not installed.
- `SETUP_VERSION`, `SETUP_PACKAGE`, `SETUP_RUNTIME` and `SETUP_ERROR` are
  optional; an empty value becomes `null`.
- Unknown lines are preserved in `rawOutput()` and are never an error.
- ANSI colour sequences and trailing carriage returns are ignored.

`SETUP_PACKAGE` is the free-form package or repository state. `SETUP_RUNTIME`
is the free-form runtime state; for a recipe that needs a compatibility layer,
this is where that state goes.

### Validation

`SetupAgentValidator.validate(agent)` throws `SetupValidationException` with
every violation in one pass. A recipe is invalid when:

- the agent id is missing or blank;
- the display name is missing or blank;
- the install or check command is missing or blank;
- `OPEN_AGENT` is declared but the open command is missing or blank; the open
  command may be empty when the capability is absent;
- the consent is missing, has no title, or has no command preview;
- the consent preview differs from `installCommand()`, so the command shown is
  not the command that would run;
- an uninstall option has no id, no label or no command;
- two uninstall options share an id;
- a destructive uninstall option is offered without `PURGE`;
- `uninstallOptions()` or `capabilities()` is `null`, or either contains
  `null`.

The same rules are covered by JVM tests, so an invalid recipe fails CI before it
can reach a device. `LibrarySourcePolicyTest` additionally fails the build if
`src/main` gains an agent-specific name or an INTERNET permission.

### Preflight

The first screen asks the same three questions in every app:

```java
TermuxPreflight.Report report =
        new TermuxPreflight(new AndroidTermuxProbes(context)).check();
```

| check | outcomes | meaning |
|---|---|---|
| `TERMUX_INSTALLED` | `OK`, `MISSING` | Whether `com.termux` is visible through `PackageManager`. Missing is a hard stop. |
| `RUN_COMMAND_PERMISSION` | `OK`, `MISSING`, `UNKNOWN` | Whether this app holds `com.termux.permission.RUN_COMMAND`. Missing is a hard stop; unknown is used when Termux is absent or the probe fails. |
| `ALLOW_EXTERNAL_APPS` | `OK`, `MISSING`, `UNKNOWN` | Whether Termux's private `allow-external-apps` setting is known to be enabled. |

`ALLOW_EXTERNAL_APPS` is `UNKNOWN` by default and **unknown does not block the
first command**. Termux stores the setting in its private home, which no other
app can read. A host may report `ALLOWED` or `NOT_ALLOWED` only when it has a
trustworthy source; `AndroidTermuxProbes` deliberately reports neither. The first
command is the honest test, and a refusal is explained with the exact line to
run inside Termux:

```text
echo 'allow-external-apps=true' >> ~/.termux/termux.properties && termux-reload-settings
```

A report that says `NOT_ALLOWED` is a hard stop because the command will be
refused. `Report.canRunCommands()` is true only when Termux is installed, the
permission is held and the setting is not known to be disabled.
`Report.problems()` and `Report.blockingSummary()` feed the status card.

Every probe is an interface, so JVM tests exercise all combinations. A probe that
throws becomes `MISSING` or `UNKNOWN` with the exception text instead of
crashing the screen.

### Setup flow

`SetupFlow` is the screen logic without Android:

```java
SetupFlow flow = new SetupFlow(agent, preflight, transport);
flow.addListener(listener);
flow.start();
```

The constructor runs `SetupAgentValidator` before anything else, so an invalid
recipe fails before the first screen. The stages are:

```text
IDLE -> HOME -> CONSENT -> RUNNING -> RESULT
          |                   ^
          +-> UNINSTALL_CHOICE-+
          +-> CHECK / OPEN ----+
```

- `start()` runs the preflight and shows `HOME`. `refreshPreflight()` re-runs it
  after the user installs Termux or grants the permission.
- `requestInstall()` shows the consent; `confirmInstall()` sends the install
  command only after the preview matched the exact command. `cancelConsent()`
  sends nothing.
- `check()` sends the read-only status command. Its output is parsed by
  `SetupStatusParser` and stored in the snapshot; a failed command also becomes
  the status error and the result message.
- `open()` is available only when the recipe declares `Capability.OPEN_AGENT`
  and has a non-blank command. An open command is interactive: `writeInput()`
  forwards text to it. `writeInput()` is refused for install, check and uninstall
  commands.
- `requestUninstall()` offers only the options the recipe declared. The default
  selection is the first non-destructive option; a recipe with only destructive
  choices preselects nothing, so the user must pick one. `confirmUninstall()`
  re-checks `Capability.PURGE` before sending a destructive command.
- `dismissResult()` returns `HOME`. `abandonRun()` stops listening and says the
  command may still be running in Termux; it never claims to have killed
  anything it cannot reach.

Every action method returns `false` when the action is not available and puts a
short reason in `Snapshot.message()`. Screens bind to `Snapshot` rather than
reading mutable fields. `Listener.onStateChanged()` is called after every
transition and `Listener.onCommandOutput()` with live output. Transport callbacks
may arrive on a background thread, so a listener that touches views must post to
the main thread.

`CommandTransport` is the only dependency on Termux. Its `send()` returns a
handle with optional `write()`, `resize()` and `close()`; the final
`CommandResult` carries the exit code, both output streams, a transport error
and a one-line summary. The library never starts a service, schedules background
work or posts a notification on its own.

### Synthetic test recipe

`SyntheticSetupAgent` lives in `src/test` only. It exercises the contract and the
status format with placeholder commands that are never executed. It is not
published and does not name a real product.

## Module layout

```text
.
├── build.gradle.kts                  Android library, publishing and signing
├── settings.gradle.kts
├── gradle/libs.versions.toml         pinned versions and SDK levels
├── gradle/wrapper/                   Gradle 9.9.2 wrapper
├── src/main/
│   ├── AndroidManifest.xml           empty manifest: no permissions, no services
│   └── java/io/github/mbanucu/termux/setup/
│       ├── SetupAgent.java
│       ├── Consent.java
│       ├── UninstallOption.java
│       ├── Capability.java
│       ├── SetupStatus.java
│       ├── SetupStatusParser.java
│       ├── SetupAgentValidator.java
│       ├── SetupValidationException.java
│       ├── TermuxPreflight.java
│       ├── AndroidTermuxProbes.java
│       ├── Command.java
│       ├── CommandResult.java
│       ├── CommandTransport.java
│       ├── SetupFlow.java
│       └── package-info.java
├── src/test/java/...                 JVM tests and the synthetic recipe
└── .github/workflows/
    ├── ci.yml                        wrapper check, AAR build, JVM tests, publishing smoke
    └── release.yml                   prepared Central Portal publication (not run)
```

The framework is intentionally one module. The apps stay separate so their
`applicationId`s, F-Droid listings and release cadences do not move.

## Building and CI

Requirements: JDK 17 and an Android SDK with platform 35 and build-tools 36.0.0.
No device, emulator, adb or Termux installation is needed.

```bash
./gradlew test assembleRelease
./gradlew publishToMavenLocal -Pversion=0.0.0-ci
./gradlew nmcpZipAggregation
```

`ci.yml` runs the same commands on every push and pull request: wrapper
validation, `test assembleRelease`, a Maven Local publication check for the AAR,
POM, sources and javadoc, and a signed release-bundle smoke test with a throwaway
key. It does not run on a phone. The JVM tests cover the preflight combinations,
invalid recipes, consent, capability gating, destructive uninstall gating, every
dispatch path, status parsing and listener transitions.

The screen layer and the Termux-backed command transport run on a hosted
emulator in their own workflow, added with that layer. The contract module's CI
does not install or launch anything on a device.

## Releasing

The release workflow publishes the tag to Maven Central through the Central
Portal. The tag is the version; a branch ref or a mismatched `workflow_dispatch`
input is refused before anything is built. See [`RELEASING.md`](RELEASING.md) for
the one-time namespace, token, PGP key and repository-secret setup.

The publication is prepared but **0.1.0 has not been published or tagged**. After
the first release, the apps pin that published version; until then they have
nothing to consume.

## License

GPL-3.0-or-later. See [`LICENSE`](LICENSE).
