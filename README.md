# termux-setup-framework

Shared, agent-agnostic setup contract for Android apps that install a CLI agent
inside Termux.

The library owns the parts every setup app needs to agree on: the recipe
interface, the consent disclosure, the uninstall choices, the capability flags
and the common check result. It does not own an agent name, an agent command, a
screen or a Termux transport. Those belong in the consuming app.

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
- an uninstall option has no id, no label or no command;
- two uninstall options share an id;
- a destructive uninstall option is offered without `PURGE`;
- `uninstallOptions()` or `capabilities()` is `null`, or either contains
  `null`.

The same rules are covered by JVM tests, so an invalid recipe fails CI before it
can reach a device. `LibrarySourcePolicyTest` additionally fails the build if
`src/main` gains an agent-specific name or an INTERNET permission.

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
key. It does not run on a phone.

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
