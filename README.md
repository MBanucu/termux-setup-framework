# termux-setup-framework

Shared, agent-agnostic setup contract for Android apps that install a CLI agent
inside Termux.

The library owns the parts every setup app needs to agree on: the recipe
interface, the consent disclosure, the uninstall choices, the capability flags,
the common check result, the Termux readiness check, the setup state machine,
the reusable screens and a Termux-backed transport. It does not own an agent
name, an agent command, a product colour or an app's branding; the recipe and
the host supply those.

[![ci](https://github.com/MBanucu/termux-setup-framework/actions/workflows/ci.yml/badge.svg)](https://github.com/MBanucu/termux-setup-framework/actions/workflows/ci.yml)
[![emulator](https://github.com/MBanucu/termux-setup-framework/actions/workflows/emulator.yml/badge.svg)](https://github.com/MBanucu/termux-setup-framework/actions/workflows/emulator.yml)

## Screens

The shared page structure is documented in [docs/ui.md](docs/ui.md). The
captures are real framebuffer dumps from the synthetic `SetupTestActivity` on
the API 35 x86_64 emulator, not mockups. The page content is capped at 600dp and
centred on a tablet or in landscape; a phone in portrait keeps the full window
width and its existing 20dp page inset.

| Overview | Setup | Menu |
|---|---|---|
| [![Overview page with readiness, agent status and a host action](docs/images/ui/overview.png)](docs/ui.md#overview) | [![Setup page with ready Termux and the full readiness report](docs/images/ui/setup-ready.png)](docs/ui.md#setup) | [![Open menu drawer with the current Setup page marked and the version footer](docs/images/ui/menu.png)](docs/ui.md#menu-and-version-footer) |
| **Tools** | **Help** | **About** |
| [![Tools page with the diagnostics entry point](docs/images/ui/tools.png)](docs/ui.md#tools) | [![Help page with grouped cards and disclosure chevrons](docs/images/ui/help.png)](docs/ui.md#help) | [![About page with app, framework, recipe and license details](docs/images/ui/about.png)](docs/ui.md#about) |
| **Setup, missing permission** | **Landscape (3200x1440)** | **Tablet (2560x1600)** |
| [![Setup page with the missing RUN_COMMAND permission remediation](docs/images/ui/setup-missing-permission.png)](docs/ui.md#setup) | [![Overview in landscape with the content column centred](docs/images/ui/landscape.png)](docs/ui.md#window-size-and-content-width) | [![Setup page on a tablet with the content column centred](docs/images/ui/tablet.png)](docs/ui.md#window-size-and-content-width) |

## Coordinates

| item | value |
|---|---|
| group | `io.github.mbanucu` |
| artifact | `termux-setup-framework` |
| version | `0.7.0` |
| packaging | Android AAR, Java 17 |
| minSdk / targetSdk | 24 / 35 |
| license | GPL-3.0-or-later |

The apps depend on a **published** version:

```kotlin
dependencies {
    implementation("io.github.mbanucu:termux-setup-framework:0.7.0")
}
```

`0.1.0` was the contract-only release. `0.2.0` added the setup flow, the
reusable screens, the Termux transport and the on-demand `Supervisor` described
below. `0.2.1` fixes LF-only command output rendering as a staircase in the
result terminal ([#14](https://github.com/MBanucu/termux-setup-framework/issues/14)).
`0.3.0` adds the five-destination navigation shell, the About page, contextual
help and the `SetupHostAction` API ([#20](https://github.com/MBanucu/termux-setup-framework/issues/20)).
`0.3.1` replays the streamed PTY buffer on the result page, so carriage-return
progress redraws in place, and keeps Copy on the logical result bundle
([#35](https://github.com/MBanucu/termux-setup-framework/issues/35)).
`0.3.2` renders diagnostics output in a terminal pane in a plain dialog, replays
the result at the live terminal grid width and after layout, and adopts
`android-accessible-terminal` `0.3.3` so a drag inside the result terminal
scrolls its history instead of moving the page
([#37](https://github.com/MBanucu/termux-setup-framework/issues/37),
[#38](https://github.com/MBanucu/termux-setup-framework/issues/38),
[#40](https://github.com/MBanucu/termux-setup-framework/issues/40)).
`0.3.3` fits the read-only result pane to its content up to 240dp, moves Copy
into the OUTPUT title as an icon, removes the redundant Done action and keeps
the hamburger on the result page; Back returns to Setup and a menu destination
leaves the result. It adopts `android-accessible-terminal` `0.3.4`, whose
read-only pane no longer reserves a prompt row and adds the fit API
([#45](https://github.com/MBanucu/termux-setup-framework/issues/45)).

`0.4.0` adds `SetupHostCheck`, so a host can put its own readiness check (for
example an adb probe) in the same readiness card as the Termux rows,
`SetupActivity#refreshHostChecks()` to rebuild the page when that check's
result changes, and `checkActions()` to add a host action, such as an adb
repair, to the Termux check it settles.

`0.5.0` compacts the Overview. The readiness and agent-status cards show a
coloured mark (green check, red cross, amber question mark), the all-caps title
and the info icon, and nothing else: the coloured headline under the title moved
to that card's own page. Every card uses the same tighter padding. A host check
gets a gateway card under the readiness card whose tap opens its own page with
the full detail and its actions, so a connect button has somewhere to live, and
its tile is no longer drawn on the readiness details page.

`0.5.2` draws a host check's gateway card on Setup as well as the Overview. A
check with a tile is no longer repeated as a row inside the Termux readiness
card, so a check such as adb no longer reads as a Termux readiness item;
`withoutTile()` remains the way to keep a check as a readiness row.

The apps consume the framework as a published AAR, not as a source project or a
Gradle composite build in their own repositories. A framework change is released
as a new version, and each app pins the version it has tested. Framework CI uses
composite substitution to verify the next change against both apps before it is
released. The low-level libraries are pinned by the framework itself:

```kotlin
implementation("io.github.mbanucu:android-accessible-terminal:0.3.4")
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
| `Supervisor` | Blocking on-demand supervision check: runs the recipe's check command, parses the status and keeps the latest one in memory. The apps call it off the UI thread. |
| `Command`, `CommandResult` | One command with its purpose, and the exit code, streams, transport error and summary of its run. |
| `CommandRun` | One attempt of a command: the command, its result once it finishes, its start and finish times and whether the flow stopped watching. |
| `SetupPipeline` | The CI-style setup pipeline: the readiness checks, the install command and the status check as five steps with a state and a duration. Pure Java and derived only from the preflight report, the parsed status and the flow's command runs. |
| `CommandTransport` | The one interface the flow uses to send a command and receive live output. `TermuxCommandTransport` is the Android implementation; tests supply a fake. |
| `SetupActivity` | The reusable, unbranded screen host. A consuming app subclasses it and returns its recipe; it may also override `hostActions()`, which adds app-specific shortcuts to Overview and the hamburger menu on every HOME render, `hostChecks()`, which adds app-specific readiness checks to the readiness card, and `checkActions()`, which adds an app action to one of the Termux check tiles. The activity owns no agent name or command. |
| `SetupHostAction` | One host-owned shortcut or readiness-check action: a stable id, a non-blank label, an optional description used as the accessibility content description, a `Runnable` that runs on the UI thread and an optional `Predicate<SetupStatus>` that enables it. No Android type is stored in the value. |
| `SetupHostCheck` | One readiness check a host owns: a stable id, a label, an `OK`/`ATTENTION`/`UNKNOWN` state, an optional detail and ordered actions. The activity draws it with the Termux rows and on the readiness details page. |
| `SetupTheme` | The resolved colours the screens draw with. A host overrides one method for an accent or a complete palette. |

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

`SetupStatus` keeps the parsed fields and `checkedAtEpochMillis()`.
`isStale(now)` reports whether that check is older than
`STALE_AFTER_MILLIS` (15 minutes). The shared screens use it to show
**Check now** in the status card when the status is missing or stale, so old
state is not presented as current. The status is held by the flow for the
activity's lifetime; a cold start still begins with "Not checked yet."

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
command is the honest test: `SetupFlow` calls
`TermuxPreflight.confirmAllowExternalApps()` after any command that Termux ran
successfully, and the readiness card stops showing `UNKNOWN` from then on. A
refusal is explained with the exact line to run inside Termux:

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
- `checkInBackground()` sends the same command without changing the stage:
  the home tile fills itself in, `Snapshot.checking()` drives a spinner, and a
  failure stays on the tile instead of opening the result screen. A foreground
  command cancels it.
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
and a one-line summary. The library declares no service of its own, schedules no
background work and posts no notification. It hands each command to Termux's
`RUN_COMMAND` service; Termux runs the command and owns its notification.

### Screen contract

`SetupActivity` turns the flow into a small navigation shell and the flow
screens every app needs. A host subclasses it, returns its recipe and declares
the subclass with its own label, icon and theme:

```java
public final class MySetupActivity extends io.github.mbanucu.termux.setup.SetupActivity {
    @Override
    protected SetupAgent agent() {
        return new ExampleAgent();
    }
}
```

```xml
<activity
    android:name=".MySetupActivity"
    android:exported="true"
    android:label="@string/app_name" />
```

A host that wants its own shortcuts overrides `hostActions()`. The framework
renders them on Overview and under **App actions** in the menu, in the returned
order:

```java
@Override
protected List<SetupHostAction> hostActions() {
    return List.of(
            SetupHostAction.of("open-agent", "Open Example Agent",
                            "Starts Example Agent in Termux", this::openAgent)
                    .enabledWhen(status -> status != null && status.installed()),
            SetupHostAction.of("open-terminal", "Open Termux", this::openTermux));
}
```

The hook is called on the UI thread on every HOME render and the list is not
cached between renders. A `null` return or a `null` list is treated as empty,
`null` entries are skipped, and a duplicate id keeps the first action. The host
owns any `startActivity()` call or other side effect and must not retain the
activity beyond its lifetime. The hook adds no permission and no dependency.

An action is enabled by default. `enabledWhen()` receives the parsed
`SetupStatus`, or `null` before the first check, and decides whether the
Overview button and the menu row are enabled. A disabled action keeps its label
and content description, so a host can gate an open shortcut on a successful
installed status without rebuilding the list. A host action that does not depend
on the agent, such as opening Termux, should keep the default enabled predicate.

The activity builds its views in Java, so the AAR carries no layouts and no
product colours. The home pages have one header, the top bar: the host package's
icon and label above the page title. The screens outside that shell (consent,
running, result, uninstall, messages) draw their own app/agent header. The day
palette comes from the activity theme's standard Android attributes and the
night palette follows the system `uiMode`, including the status-bar icon
appearance. A host can override `setupTheme()` to change the accent with
`SetupTheme.withAccent(int)`; accents that would be unreadable on the resolved
background are lifted until they meet the contrast contract. The destructive
uninstall confirmation fills its button with the theme's error colour and
labels it with `SetupTheme.onError()`, a colour derived from that fill instead
of the accent, so the warning stays readable when the two palettes differ. On
the HOME stage a persistent top bar shows the hamburger button (`setup_menu`,
content description "Open menu"), the host app label and the current page
title. The hamburger opens a platform-view navigation drawer anchored below the
app bar: a translucent scrim, a rounded elevated surface (320dp on a phone,
360dp on a tablet, always leaving a scrim margin), a short open/close animation
that yields to a zero animator duration scale, and Back or a scrim tap to
dismiss. It is not a `Dialog` and adds no AndroidX
`DrawerLayout`/`NavigationView` dependency. The current destination is marked,
every row including About is at least 48dp high, and the footer
(`setup_menu_footer`) shows the app label, the app version as
`versionName (versionCode)`, and the framework version. The footer is itself a
48dp clickable row with a TalkBack description and opens About. When the host
declares actions, an **App actions** section lists one 48dp row per action before
the footer.

| HOME page | what it shows | visibility |
|---|---|---|
| Overview | Tagline, a compact Termux readiness summary whose hint appears only when something needs attention, a one-line `setup_status` tile that checks the agent in the background when the page opens (a small spinner while it runs, the `setup_check_now` action as the line itself when the status is missing or stale, and version/package/runtime details only when the check found a problem), a compact `setup_pipeline` gateway with the overall setup state, a **Setup actions** group with one `setup_info_actions` control for the install/reinstall and open actions (`setup_install` reads Install when the agent is not installed and Reinstall when it is; `setup_open` is the primary action when it is installed and the recipe declares OPEN_AGENT), any `hostActions()` shortcuts inside `setup_host_actions`, and a `setup_nav_setup` "Setup details" button. The readiness, status and pipeline tiles open their own detail page. | always |
| Readiness details | Tapping the readiness tile shows the three checks with their states and remediations, explains how readiness is read, and offers the **Fix Termux** actions when something needs attention. When `allow-external-apps` is missing or unknown, a **Fix allow-external-apps** card shows the `termux.properties` command in a content-sized read-only `TerminalView` with a `setup_details_copy_allow_external` copy glyph and a `setup_open_termux` "Open Termux" button (Termux offers no third-party session creation, so it resumes Termux and falls back to the install page). | only from the readiness tile |
| Agent status details | Tapping the status tile shows the check command as a formatted script (one statement per line, `then`/`else`/`fi` blocks indented, statements over 60 columns wrapped with backslash continuations, quoted text untouched) in a read-only `TerminalView` that starts at the first line, with a `setup_details_copy` copy glyph for the exact command. Both panes are sized after layout to their content, capped so the output and fix cards stay on screen, and keep a 120dp minimum in landscape with a 360dp page minimum so the page scrolls instead of collapsing. The check output gets its own `TerminalView` and `setup_details_copy_output` copy glyph, followed by the install command with a consent-gated Install action when the agent is missing. | only from the status tile |
| Setup | The full `setup_preflight` card with all three checks and one `setup_info_readiness` control on the card title, a **Fix Termux** group with one `setup_info_fix_termux` control when Termux or its permission needs attention, the `setup_status` card with `setup_check_now` when the status is missing or stale, the message card, and a **Setup actions** group with one `setup_info_actions` control for install/reinstall, check, uninstall and refresh. `setup_open` stays on Overview. | always |
| Setup status | The CI-style pipeline: an overall run state with the total command time, then one row per step (`setup_pipeline_step`) for Termux, RUN_COMMAND permission, allow-external-apps, install and verify. A step shows a coloured mark, its state, the failure detail and, for a command that ran, its duration. A running command shows **Running**, and a run the user stopped watching shows **Interrupted** rather than a spinner that can never settle. | always |
| Tools | A one-line explanation and the `setup_diagnostics` entry point: an App, Framework, Readiness, Status and Last command report with **Copy diagnostics** and **Share** actions, plus the check and last-command output in a bounded, read-only AAT `TerminalView`. The dialog sizes to its content up to 82% / 640dp. | only when the recipe declares `Capability.DIAGNOSTICS` |
| Help | Short explanations grouped as **Before you start**, **Setup actions**, **If something fails** and **About this app**; each group is one card and every row has a disclosure chevron. Tapping a row expands its explanation inline, one row at a time, from the same registry as the inline `ⓘ` controls. | always |
| About | The host app name and package, the app version as `versionName · build versionCode`, the framework version, the agent display name, the declared capabilities in words, the `GPL-3.0-or-later` license, a **View source on GitHub** link with the URL as secondary text, and a compact `setup_about_copy` "Copy support info" action beside the version. | always |

Only the selected page is built, so the `setup_*` ids are unique at runtime. The
selected destination survives rotation through `onSaveInstanceState`. Back
closes an open menu first, then returns a Help page opened by **Learn more in
Help** to the page that opened the dialog, then returns any other non-Overview
page to Overview (including About and Help), then leaves the activity. Host
actions appear only in the Overview body and the menu; Setup, Tools, Help and
About do not show them.

On the full-screen consent and uninstall stages, Back behaves like Cancel: it
returns to the HOME page that opened the stage and sends no command. Back while
a command is running offers to stop listening and return HOME or to stay; Stop
listening asks the same question. Stopping closes the command reference and
keeps the "may still be running in Termux" message. On a result, Back returns to
the HOME page that started the command: a check returns to Overview or Setup with
a refreshed status and preflight, while install, uninstall and open return to
Setup.

### Contextual help

`SetupHelp` is the single topic registry behind both the inline `ⓘ` controls and
the Help page. Every topic has a stable id, a Help row id, a title, a body, a
content description and exactly one group. The groups are fixed and each has at
least one topic:

| group | topics |
|---|---|
| Before you start | What this app does, how readiness is checked, Termux, RUN_COMMAND permission and allow-external-apps. |
| Setup actions | What the setup actions do, reinstall, check setup and Check now, uninstall, refresh, install Termux, grant Termux permission and open app settings. |
| If something fails | What the status means and what diagnostics contains. |
| About this app | What to include in a bug report. |

All text is in `strings.xml`; nothing names an agent. A body that needs the
recipe's display name uses `%1$s` and the activity passes `agent.displayName()`.
Inline help is deliberately sparse: one 24dp `ic_info` vector in a 48dp
`ImageButton` on the readiness card, one on the status card, one on each of the
**Setup actions** and **Fix Termux** group titles, one on the Tools diagnostics
entry point, and one on the About version. Setup has no per-readiness row or
per-action icons. Each icon uses the registry topic's content description and
never replaces the visible label, state or remediation text.

Tapping an `ⓘ` closes the hamburger menu first if it is open, then shows a
platform `AlertDialog` with the topic title, the exact Help body, a **Learn more
in Help** action and **Close**. The short dialog copy and the Help row are the
same string, so there is no second version to maintain. **Learn more in Help**
opens Help, expands the matching row and scrolls it into view; Back on Help
returns to the page that opened the dialog. Choosing Help from the menu keeps
the normal Back-to-Overview rule. The dialog itself does not open a browser or
run a command.

The Help page (`Destination.HELP`, menu row `setup_menu_help` before About) is
built by iterating the same registry: one card per group and one 48dp row per
topic with a trailing chevron. Tapping a row expands the body inline and rotates
the chevron; only one row is expanded at a time, and tapping the open row closes
it. There is no second topic list or duplicated help text to maintain.

The Help row is one focusable control. TalkBack reads the title, the
`collapsed` or `expanded` state from the row's state description, and whether
the tap opens or closes the explanation; the chevron itself is decorative.
Readiness rows are also one TalkBack node each, so "Termux: Ready" and
"RUN_COMMAND permission: Missing" stay understandable without an info icon.

To add a topic, add its title, body and content-description strings and one
`SetupHelp` constant with a unique id, Help row id and group. Add a stable
`setup_help_row_*` id. Add a `setup_info_*` id and an `ⓘ` control only when the
topic belongs on a card or action group; every topic is still listed in Help.
`SetupHelpTest` fails the build on a duplicate id or row id, a missing resource
or an empty group; the instrumentation suite checks the chevrons, the expanded
state and the inline body on the Help page, the dialog title/body and Learn more
navigation, the content descriptions, the 48dp target bounds at 1.0x and 1.3x,
and the visible text. Those tests assert the accessibility metadata and visible
text; they do not claim a manual TalkBack pass.

The framework version is generated at build time as `setup_framework_version`
with `resValue`: a release's `-PVERSION_NAME`, the `-Pversion` smoke-build
override, or otherwise `projectVersion` in `gradle/libs.versions.toml`. It is
the same resolved value the AAR publishes, so the About page and the menu footer
cannot drift from the artifact. No Java constant and no `BuildConfig` field is
involved.

"Copy support info" puts a short, plain-text support block on the clipboard and
shows a confirmation toast. The small copy icon sits beside the App version; it
is not a page-level primary action. The block contains only these four lines and
nothing about the device, user, accounts or command output:

```text
App: Setup test 1.2.3 (42)
Framework: 0.7.0
Recipe: synthetic-minimal
Android API: 35
```

`SetupVersionText` is the pure-Java formatter behind the app version, framework
version and support block; the activity supplies the resource,
`PackageManager` and `Build.VERSION.SDK_INT` values. Missing values become
`unknown` instead of disappearing.

The flow stages stay full-screen without the navigation bar:

| flow screen | what it shows |
|---|---|
| consent | The title, size, linked sources and the exact install command in a shared preview card. The command keeps its exact string in a bounded, selectable monospace block that scrolls internally; its title row has a copy icon and an accessible copy confirmation, and the SHA-256 is repeated on its own selectable line. Start and Cancel sit in a fixed bar outside the page scroll, so both stay visible at 1.0x and 1.3x font scale; on a wide window that bar is capped and centred with the content column. |
| run | A `TerminalView` with live output when the host holds INTERNET; otherwise the finished command's output arrives in the result bundle. Install, check and uninstall are read-only. An OPEN command accepts input and answers terminal queries when live output is active. Back and **Stop listening** ask whether to stop watching and return HOME or stay; stopping closes the command reference and says the command may still be running in Termux. |
| result/check | A check whose output parses into a status shows one **Result** card with the installed state, version, package, runtime and error instead of a separate status and verdict card. Its raw capture starts collapsed behind **Show raw output**; the revealed **Raw output** card replays the streamed PTY buffer when live output was available, so carriage-return progress redraws in place, and falls back to the finalized result bundle otherwise. A capture containing only the status keys omits the raw card. Install, uninstall and open results keep the verdict and the full **Output** card. Both panes keep the run terminal's 12dp side margins in a full-bleed card inside the capped content column, so the replay uses the same grid width and wraps long lines where the live screen did. The read-only pane is sized to its content up to a 240dp maximum, so a short result leaves no empty terminal rows. The title row names the pane and carries a copy icon whose content description is "Copy output"; it uses the logical bundle text rather than the raw stream. The app header shows the hamburger; Back returns to the page that started the command (Overview or Setup for a check; Setup for install, uninstall and open), so the refreshed status is visible, and a menu destination leaves the result for that page. |
| uninstall choices | Every non-destructive option and, when `PURGE` is declared, every destructive one with its warning, plus the same bounded and copyable exact-command card for the selected option. Confirm and Cancel stay in the fixed action bar outside the scroll, capped and centred with the column on a wide window. |

The views have stable `setup_*` ids in `res/values/ids.xml` so a host or an
instrumentation test can address them without depending on a layout. The
strings are generic and translatable; nothing in the AAR names an agent.

`startActivity(new Intent(this, MySetupActivity.class))` is the only host-side
change required for the default path. A host that already owns a richer
terminal, or that wants to fake the probes in its own tests, overrides
`createTransport()` or `probes()`.

### Termux transport and live output

`TermuxCommandTransport` sends each command through the pinned
`termux-run-command` client as a background `app-shell` command. The answer
arrives through a one-shot `PendingIntent` and a `BroadcastReceiver` registered
only for the duration of that command. The framework declares no service and
posts no notification; Termux owns the notification for the command it runs.
The `TermuxResultService` declared by `termux-run-command` is removed from the
merged manifest. A host that still wants that dependency service for its own
`TermuxCommand` use can declare it in its app manifest, which has higher merger
priority.

Live output is optional and honest. Termux cannot hand another app a pipe, so a
running command's output can only be tailed over a loopback socket. That socket
requires `android.permission.INTERNET`, which **the framework does not request**.
When the host already holds INTERNET, the transport opens a loopback listener
and has Termux's shell `tee` the command's output to it; when the host does not,
the command still runs and its complete output arrives in the result bundle when
it finishes. The transport checks the host's permission at runtime with
`checkSelfPermission`, so a library consumer sees the fallback rather than a
crash or a hidden requirement.

The command wrapper uses `script(1)` for a PTY and `stdbuf(1)` when Termux has
them. Without `script` it runs `bash -lc` directly; without `stdbuf` the tee is
still usable, only less prompt. In both cases the result bundle carries the
complete output. The result page replays the streamed buffer when there was one
and falls back to that bundle otherwise, so a host without live output still
shows the finished command. The replay renders at the run terminal's width:
both stages keep the terminal in the same 600dp content column, the output card
is full-bleed within that column and its terminal keeps the same 12dp side
margins, and the text is fed after layout, so a tablet or wide landscape window
does not re-wrap the live grid. The framework still requires Termux and the
`com.termux.permission.RUN_COMMAND` grant; the manifest carries the package
query needed to see Termux on Android 11+, and the dependency
contributes the permission declaration. Neither the library nor its manifest
requests INTERNET.

### Synthetic test recipe

`SyntheticSetupAgent` in `src/test` exercises the contract and the status format
with placeholder commands that are never executed. `SetupTestAgent` in
`src/androidTest` is the emulator recipe: it runs real but harmless shell
commands that only print, so the instrumentation suite exercises the real
transport and screens without installing a product or touching the network.
Neither is published or names a real product.

## Module layout

```text
.
├── build.gradle.kts                  Android library, publishing and signing
├── settings.gradle.kts
├── gradle/libs.versions.toml         pinned versions and SDK levels
├── gradle/wrapper/                   Gradle 9.9.2 wrapper
├── src/main/
│   ├── AndroidManifest.xml           Termux query; removes the dependency service
│   ├── res/values/                   generic strings and stable setup_* ids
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
│       ├── CommandRun.java
│       ├── SetupFlow.java
│       ├── SetupPipeline.java
│       ├── Supervisor.java
│       ├── SetupActivity.java
│       ├── ContentColumn.java
│       ├── SetupHostAction.java
│       ├── SetupHelp.java
│       ├── SetupTheme.java
│       ├── SetupVersionText.java
│       ├── TermuxCommandTransport.java
│       ├── TermuxResultAdapter.java
│       └── package-info.java
├── src/test/java/...                 JVM tests and the synthetic contract recipe
├── src/androidTest/                  emulator host, synthetic recipes and screen tests
├── test/consumer-matrix.py           consumer pin, entry-point and recipe checks
└── .github/
    ├── scripts/emulator-setup-test.sh  Termux install, bootstrap and instrumentation
    └── workflows/
        ├── ci.yml                    wrapper check, AAR build, JVM tests, publishing smoke,
        │                             consumer matrix
        ├── emulator.yml              hosted x86_64 screen instrumentation (not required)
        └── release.yml               Central Portal publication on a version tag
```

The framework is intentionally one module. The apps stay separate so their
`applicationId`s, F-Droid listings and release cadences do not move.

## Building and CI

Requirements: JDK 21 (Temurin in CI) and an Android SDK with platform 35 and
build-tools 36.0.0. The AAR bytecode still targets Java 17. No device, emulator,
adb or Termux installation is needed.

```bash
./gradlew test assembleRelease
./gradlew publishToMavenLocal -Pversion=0.0.0-ci
./gradlew nmcpZipAggregation
```

`ci.yml` runs the same commands on pushes to `main`, tag pushes and pull
requests: wrapper validation, `test assembleRelease`, a Maven Local publication
check for the AAR, POM, sources and javadoc, and a signed release-bundle smoke
test with a throwaway key. A feature-branch push is covered by its pull request,
so one push starts one run instead of two. It does not run on a phone. The JVM
tests cover the preflight combinations, invalid recipes, consent, capability
gating, destructive uninstall gating, every dispatch path, status parsing,
listener transitions and the version/support formatting (including empty and
unknown values).

### Consumer matrix

Every framework pull request also builds the real consumers. The `consumer
matrix` job clones `MBanucu/opencode-termux-setup` and
`MBanucu/freebuff-termux-setup` at `main`, then runs `assembleDebug`,
`assembleDebugAndroidTest`, `assembleRelease` and `testDebugUnitTest` in each
`android/` directory with `--include-build` pointing at the framework checkout.
The Gradle composite substitutes this checkout for the published
`termux-setup-framework` AAR, so a framework API break fails here before a
release, while the apps keep pinning a released version. One run covers the
framework AAR and JVM tests plus both consumers' debug, instrumentation, release
and unit-test builds; a dependency-insight step fails if the substitution did
not actually replace the AAR.

The static check reads both version catalogs and fails when a
`termux-setup-framework` pin is missing. Two pins that disagree are a warning
here, not a failure: they are set in the apps' repositories, so a framework pull
request cannot fix the drift and a drift must not block an unrelated change. The
scheduled `consumer drift` workflow runs the same check with
`--require-agreement` and fails on it, so the drift is still noticed. The check
does not compare the pins to the framework's in-development `projectVersion`: a
version bump merges here before either app can pin it. It also requires each
main Activity to extend `SetupActivity`, rejects a reappearing local
`SetupActivity`, `ConsentDialog`, `SetupFlow` or `SetupState`, and validates
that each app's F-Droid recipe still names the repository, uses
`subdir: android` and has a `gradle:` build.

The `consumer matrix` check is the merge gate for framework changes. Device e2e
stays in each app's CI, including opencode's uninstall coverage, and so does the
byte-identical release build: the framework job compiles and tests both apps, it
does not pretend to replace a device or a release reproducibility check. The
ruleset requires `Gradle wrapper`, `build and JVM tests`, `consumer matrix` and
`emulator instrumentation (API 35)`.

The screen layer and the Termux-backed command transport run on a hosted x86_64
emulator in `emulator.yml`. The check is named
`emulator instrumentation (API 35)`.

The emulator job builds only `:assembleDebugAndroidTest`, installs the
debuggable Termux x86_64 build, writes `allow-external-apps=true` through
`run-as` before the first launch, waits for the bootstrap, installs
`util-linux` and `coreutils`, grants the test APK RUN_COMMAND, and runs
`SetupScreensTest`. The recipes are synthetic, so the job proves the preflight,
consent, install, check, status, diagnostics, open and uninstall screens
without installing a real agent. It does not replace a device test on the
product's actual architecture; the aarch64 package and a real installer remain
the consuming app's end-to-end concern.

### Running the screens on a phone

The same instrumentation runs on an attached API 35 device, which is the quick
way to check a change without waiting for the emulator job:

```bash
./gradlew :assembleDebugAndroidTest
adb install -r -g build/outputs/apk/androidTest/debug/*.apk
adb shell am instrument -w -e class \
    io.github.mbanucu.termux.setup.SetupScreensTest \
    io.github.mbanucu.termux.setup.test/androidx.test.runner.AndroidJUnitRunner
```

The phone must be unlocked: behind the keyguard the test activity never reaches
`RESUMED`, and every test fails with `NoActivityResumedException`. `phone-tools`
on the maintainer machine unlocks the phone; `phone-unlock` enters the PIN from
the secrets file (`phone-unlock --check` only reports the keyguard) and
`phone-wake` wakes the screen. Keep the display on for the run with
`adb shell svc power stayon usb`.

A few tests force a pixel size with `wm size` that assumes the emulator's
420 dpi. On a much denser phone those same pixels are a very small dp viewport
and `resultTerminalDragScrollsHistoryWithoutMovingThePage` cannot scroll its raw
toggle into view, so check the device density before blaming the change.

## Releasing

The release workflow publishes the tag to Maven Central through the Central
Portal. The tag is the version; a branch ref or a mismatched `workflow_dispatch`
input is refused before anything is built. See [`RELEASING.md`](RELEASING.md) for
the one-time namespace, token, PGP key and repository-secret setup.

`0.1.0` was the contract-only release. `0.2.0` added the setup flow, the reusable
screens, the Termux transport and `Supervisor`
([#7](https://github.com/MBanucu/termux-setup-framework/issues/7)). `0.2.1` fixed
LF-only command output rendering as separate left-aligned lines in the result
terminal ([#14](https://github.com/MBanucu/termux-setup-framework/issues/14)).
`0.3.0` added the five destinations (Overview, Setup, Tools, Help and About),
the hamburger menu and version footer, the About page, contextual help for every
check and action, and the `SetupHostAction` API for app-specific shortcuts
([#20](https://github.com/MBanucu/termux-setup-framework/issues/20)). It was
additive; existing `SetupActivity` subclasses compile unchanged, and no
permission or runtime dependency was added.

`0.3.1` fixed the result page so a command that was streamed over the host's
loopback socket is replayed from that live PTY buffer: carriage-return progress
redraws overwrite in place instead of becoming separate rows, and the result
matches what the run page showed. When no live output is available, it falls
back to the normalized result bundle. Copy output stays on the logical bundle
text ([#35](https://github.com/MBanucu/termux-setup-framework/issues/35)).

`0.3.2` moved diagnostics into a terminal pane in a plain dialog, made the
result output full-bleed at the run page's terminal width, fed it after layout,
and adopted `android-accessible-terminal` 0.3.3 so an embedded result terminal
keeps its drags.

`0.3.3` fits the read-only result pane to its content up to 240dp, puts Copy in
the OUTPUT title as an icon, removes Done and keeps the hamburger on the result
page; Back returns to Setup and a menu destination leaves the result. It adopts
`android-accessible-terminal` 0.3.4, whose read-only pane uses its whole height
and can be fitted to its content
([#45](https://github.com/MBanucu/termux-setup-framework/issues/45)).

`0.3.4` completed the visual and usability pass over
the shared setup screens: a day/night palette with AA contrast, a bounded and
copyable exact command, safe Back on every stage, check results that return to
the page that started them, an actionable Overview, preserved scroll positions,
disclosure Help rows, a quieter About page, hidden internal check output,
grouped contextual help, a 600dp content column on wide windows, an anchored
drawer menu and theme-aware platform dialogs. Grouping replaces the per-row
`setup_info_*` ids with the grouped ids listed in [`docs/ui.md`](docs/ui.md);
the Help row ids and the other `setup_*` ids stay unchanged. It keeps
`android-accessible-terminal` 0.3.4
([#47](https://github.com/MBanucu/termux-setup-framework/issues/47)).

Later versions are not described here; their notes are on the
[releases page](https://github.com/MBanucu/termux-setup-framework/releases).
`0.7.0` is the current release.

## License

GPL-3.0-or-later. See [`LICENSE`](LICENSE).
