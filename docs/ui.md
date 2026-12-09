# Setup UI

`SetupActivity` is the shared, unbranded setup UI. It has two kinds of screens:

- the **HOME shell** with a top bar and six destinations: Overview, Setup,
  Setup status, Tools, Help and About;
- the **full-screen flow stages**: consent, running, result and uninstall
  choices.

The captures below are real framebuffer dumps from the framework's synthetic
host, `SetupTestActivity`, on the API 35 x86_64 emulator. The host label is
"Setup test"; the recipes are the synthetic ones from `SetupTestAgent`. The
layout, type, spacing and colours are the shipped framework, not a mockup.

## Page map

| Page | What belongs there |
|---|---|
| [Overview](#overview) | The host header and tagline, a compact readiness summary, the state-aware agent status with a Check now action, install/reinstall and open, host actions and a link to Setup. |
| [Setup](#setup) | The full Termux readiness report, the agent status, and every install, check, uninstall, refresh and Termux-remediation action. |
| [Setup status](#setup-status) | The CI-style pipeline: the readiness steps, install and verify, each with a state and a duration. |
| [Tools](#tools) | Read-only diagnostics; shown only when the recipe declares `Capability.DIAGNOSTICS`. |
| [Consent](#consent-and-uninstall) | The exact install command before anything is sent, with linked sources and fixed Start/Cancel actions. |
| [Uninstall](#consent-and-uninstall) | The removal choices and the exact selected command, with fixed Confirm/Cancel actions. |
| [Help](#help) | Every contextual-help topic, grouped by when the user needs it. |
| [About](#about) | App, framework, recipe, license and support information. |
| [Menu](#menu-and-version-footer) | The navigation drawer, the current-page marker, app actions and the version footer. |

## Dark theme

The screens follow the system night mode. `SetupTheme` selects a fixed night
palette when `uiMode` is `UI_MODE_NIGHT_YES`, so a host whose activity theme is
light-only still gets dark pages after the normal configuration recreation. A
host that already supplies a dark theme is detected from its background colour.
The terminal keeps its own dark palette in both modes; only the surrounding
cards, text and controls change.

The status and navigation bars take the page background, and their icons switch
between dark and light with the palette. Text, muted text, borders, status
colours and the primary button are checked against the page background and card
surface in both modes. A host accent that is too dark or too light is lifted
only enough to stay readable, and the primary label is the darker or lighter
on-colour with the higher contrast.

The contextual-help, destructive-confirmation and stop/stay platform dialogs
follow the same palette: night uses the dark platform dialog theme, while day
keeps the host's dialog theme unchanged.

| Overview | Setup |
|---|---|
| ![Overview in dark mode](images/ui/night-overview.png) | ![Setup in dark mode](images/ui/night-setup.png) |

| Consent | Result |
|---|---|
| ![Consent in dark mode](images/ui/night-consent.png) | ![Result in dark mode](images/ui/night-result.png) |

| Help | About |
|---|---|
| ![Help in dark mode](images/ui/night-help.png) | ![About in dark mode](images/ui/night-about.png) |

## Window size and content width

![Overview in landscape at 3200x1440, with the content column centred](images/ui/landscape.png)

![Setup page at a tablet-like 2560x1600 width](images/ui/tablet.png)

Every page keeps its content in a single column capped at 600dp. On a phone in
portrait the column takes the window width, so the 20dp page inset, the card
widths and the text measure are the same as before. On a tablet or in landscape
the column stops at 600dp and the page centres it; cards and actions stay inside
that column and never stretch across the window. Consent and uninstall keep
their fixed action bar outside the page scroll, and that bar uses the same
capped column: Start/Cancel and Confirm/Cancel align with the command card
instead of spanning the window. The cap is applied while measuring, so the same
page code serves a phone, a tablet and a landscape window without a separate
wide-layout branch.

The single centred column is deliberate. A two-column card grid is optional in
the issue and would add a second reading order; the single column keeps the
existing top-to-bottom page and its one `ScrollView`, while the cap uses the
wide window as centred margin. The run and result stages use the same column, so
the result replay keeps the run terminal's grid: their 12dp terminal inset is
measured from the column, not from the window edge.

`SetupContentWidthTest` resizes the emulator display and reads the laid-out
`setup_content_column`: at 3200x1440 and at 2560x1600 the column is at most
600dp and is centred, and the readiness card stays inside it. It opens the
consent flow at both wide sizes and checks that the fixed `setup_actions` bar
is capped, centred and aligned with the command card. The same test checks that
a 1080x2400 portrait phone still uses the full window width.

## Overview

![Overview page with readiness, agent status and a host action](images/ui/overview.png)

Overview is the landing page after the preflight finishes. It contains:

- the host package's label and icon, the recipe display name in the tagline and
  the Overview page title;
- a compact **Termux readiness** card with the ready/attention/missing state,
  the host's own checks under the Termux rows, and one `ⓘ` control on its title.
  Tapping the card opens Setup for the full check list and fixes;
- an **Agent status** card from the last read-only check, or "Not checked yet",
  with one `ⓘ` control on its title. An installed status shows the version and
  the relative check time. When the status is missing or older than 15 minutes,
  the card adds a **Check now** text button that runs the same check as Setup
  through the run and result stages and returns to the page that started it;
- a **Setup actions** group with one `ⓘ` control for the whole group. The group
  holds **Install** as the primary action when the agent is not installed. Once
  a check says it is installed, the install action reads **Reinstall** and
  **Open** becomes primary when the recipe declares `Capability.OPEN_AGENT`;
- the host's `hostActions()` shortcuts, in the declared order. A shortcut can
  supply an enabled predicate; one gated on an installed status stays visible
  but disabled until a check succeeds; and
- a **Setup details** button to the full Setup page.

Overview fills its status card in the background. A check that lands while a
finger is on the page waits for the finger to lift before the page is rebuilt,
so the tap it was under still reaches its action instead of being lost with the
view that was replaced.

Host actions are visible only on Overview and in the menu. The capture uses the
test host's "Open host app" and "Open host tools" shortcuts.

## Setup

The Setup page is the full readiness and status view. It is not a repeat of
Overview with more buttons; it is where every check and remediation lives.

![Setup page with ready Termux and the full readiness report](images/ui/setup-ready.png)

The top card, **Termux readiness**, lists all three checks with one `ⓘ` on the
card title instead of one on every row:

- **Termux** — installed and visible to `PackageManager`;
- **RUN_COMMAND permission** — held by this app;
- **allow-external-apps** — unknown until Termux itself accepts or refuses a
  command.

Each row is a single TalkBack node that reads the label and state together, for
example "Termux: Ready". The state stays visible as words, not colour alone.

When Termux is installed but the permission is missing, a **Fix Termux** group
adds **Grant Termux permission** and **Open app settings** controls with one
`ⓘ` for the group. When Termux itself is missing, the same group holds **Install
Termux**. The capture below is the deterministic missing-permission state from
`EXTRA_PROBES=missing-permission`.

![Setup page with the missing RUN_COMMAND permission remediation](images/ui/setup-missing-permission.png)

The Overview cards share one shape: a coloured mark (green check, red cross or
amber question mark), the all-caps title and an `ⓘ`, and nothing else; the
verdict used to sit under the title as a coloured headline, which made every
card tall. The mark's content description carries that verdict, so TalkBack still
announces it, and a problem keeps one muted detail line on the tile as the hint
Setup offers. Tapping **Termux readiness** or **Agent status** opens that card's
page with the detail.

Below the readiness card and the optional **Fix Termux** group are the **Agent
status** card, an optional message card, and a **Setup actions** group with one
`ⓘ`: install/reinstall, check setup, uninstall (when the recipe declares
options) and refresh. Install Termux lives in **Fix Termux**, not at the bottom
of the page. The status card also shows **Check now** when its check is missing
or older than 15 minutes. A check started here returns here when it finishes.
**Open** stays on Overview.

Each remaining dialog is short. It uses the exact Help topic title and body and
adds **Learn more in Help**; the capture below shows the readiness topic.

![Readiness info dialog with a Learn more in Help action](images/ui/setup-info-dialog.png)

In the night palette the same dialog uses the dark platform dialog theme:

![Readiness info dialog in dark mode](images/ui/night-help-dialog.png)

The same page at 1.3x system font scale keeps every 48dp target apart:

![Setup page at 1.3x font scale](images/ui/setup-large-font.png)

## Setup status

The Setup status page (`Destination.PIPELINE`, menu row `setup_menu_status`) is
reachable from the menu and from the compact `setup_pipeline` gateway on
Overview. It reads like a CI run rather than a second readiness list:

- a **Setup run** card with the combined state and the total time of the
  commands that ran;
- one `setup_pipeline_step` row per step, in order: Termux, RUN_COMMAND
  permission, allow-external-apps, install and verify;
- each row has a coloured mark (green check, red cross, amber question mark,
  hollow circle for pending and `…` for running), the step label, its state,
  the failure detail and, when a command ran it, its duration.

The page derives its rows from the same facts the rest of the UI already holds:
the preflight report for the three readiness steps, the parsed status for the
install and verify steps, and the flow's last `CommandRun` per purpose for the
state and duration of a command. An install that ran in this flow reports
**Succeeded** or **Failed** with its duration; an agent the status already finds
installed reports **Succeeded** as "Already installed."; a command the user
stopped watching reports **Interrupted** with the "may still be running in
Termux" explanation, not a spinner that can never settle. Nothing on this page
runs a command; the actions stay on Overview and Setup.

## Consent and uninstall

Consent and uninstall share one exact-command card. The command keeps the
recipe's original string, including shell quoting, in a selectable monospace
block with a fixed 160dp height: a long installer scrolls inside the block
instead of growing the page. The title row carries a copy icon with a 48dp
target, content description "Copy command", and a polite live region that
announces **Copied** after the clipboard write. The SHA-256 is repeated on its
own selectable line below the block, so it is never read from the middle of a
wrapped command.

| Consent at 1.0x | Consent at 1.3x |
|---|---|
| ![Consent with linked sources and the bounded exact-command card](images/ui/consent.png) | ![Consent at 1.3x font scale with both actions still visible](images/ui/consent-large-font.png) |

Each source is a 48dp row: the short repository name is the link, the URL is
the secondary line, and any short context around the URL stays as detail.
Tapping the row opens the URL with `ACTION_VIEW` in a browser.

| Uninstall at 1.0x | Uninstall at 1.3x |
|---|---|
| ![Uninstall choices with the same bounded exact-command card](images/ui/uninstall.png) | ![Uninstall at 1.3x font scale with Confirm and Cancel still visible](images/ui/uninstall-large-font.png) |

On both screens, the primary action and **Cancel** live in a fixed bottom bar
outside the page scroll. They stay fully visible at 1.0x and 1.3x font scale on
the reference phone; only the page content and the command block scroll.

The night palette tints the uninstall choice rings from the palette: the checked
ring uses the accent and the unchecked ring the muted text colour, so the
unselected option no longer looks like an empty row. Day mode keeps the host
theme's platform radio tint.

![Uninstall choices in the night palette with palette-tinted rings](images/ui/night-uninstall.png)

### Destructive confirmation

An option that removes user data fills the primary button with the theme's
error colour, labels it with `SetupTheme.onError()` and asks for a second
confirmation before sending. The label is derived from the error fill rather
than the accent, so it stays above the 4.5:1 text-contrast floor even when the
accent's label colour would not. The fixed action bar keeps both choices
visible while the command preview scrolls.

![Destructive uninstall confirmation with an error-filled button and readable label](images/ui/uninstall-destructive.png)

The same state in the night palette:

![Destructive uninstall confirmation in the night palette](images/ui/night-uninstall-destructive.png)

Opening the confirmation itself with the night palette also uses the dark
platform dialog theme:

![Destructive uninstall confirmation dialog in dark mode](images/ui/night-uninstall-confirm.png)

## Result

The result stage shows the command verdict and its captured output. A check
whose output parses into an agent status merges that status and the verdict
into one **Result** card: the installed state replaces the generic success
line, and the version, package, runtime and any error stay next to it. The
captured output starts collapsed. When it contains anything the status cannot
show, such as progress, warnings or other diagnostic lines, **Show raw output**
reveals a full-bleed **Raw output** card and the same control hides it again. A
check whose capture contains only the status keys omits the raw card entirely
instead of showing an empty terminal.

![Check result with the parsed status summary and the raw output collapsed](images/ui/check-result.png)

![The same check with Show raw output expanded](images/ui/check-result-raw.png)

Install, uninstall and open results keep their verdict card and the full
**Output** card. Both panes are full-bleed within the capped content column and
their title keeps the 16dp card inset, while the read-only terminal keeps the
run page's 12dp side margins instead of the page's 20dp inset. The output is fed
after the terminal has its final size, so the replay uses the same grid as the
live run and a long line wraps at the same columns on a tablet or wide landscape
window. The read-only pane then shrinks to the rows its output uses, up to a
240dp maximum and never below the grid's four-row minimum; a result that used to
leave two or three black rows below its last line now ends at that line. The
output keeps the same 3000-row history limit. Its **Copy output** action is the
small copy icon at the right of the OUTPUT or RAW OUTPUT title row; it still
puts the logical result bundle on the clipboard, with the same confirmation as
before. The summary and action cards keep their standard padding. A drag that
starts in the terminal scrolls its history without moving the result page.

## Tools

Tools is optional and appears in the menu only when the recipe declares
`Capability.DIAGNOSTICS`. It explains what diagnostics contains and has one
entry point.

![Tools page with the diagnostics entry point](images/ui/tools.png)

The diagnostics dialog sizes itself to the report up to the existing 82% /
640dp cap. A short report stays short; a longer one gives the metadata its own
scrollbar while the command output stays in a bounded, read-only AAT
`TerminalView` with its own scrollback. The live PTY buffer wins when the
transport streamed it, otherwise the result bundle is used. The check's raw
output and a later command's output share that pane and are labelled when they
differ.

Metadata is grouped into **App**, **Framework**, **Readiness**, **Status** and
**Last command** with human labels; raw `SETUP_*` keys stay only in the
command transcript. **Copy diagnostics** puts the complete report (metadata and
transcript) on the clipboard, and **Share** sends the same text through the
Android chooser. The terminal also keeps AAT's selection and copy, so a copied
range is plain text without terminal control bytes.

## Help

Help is built from the same `SetupHelp` registry as every inline `ⓘ` control,
so the page and the dialogs cannot drift apart.

![Help page with grouped cards and disclosure chevrons](images/ui/help.png)

The four fixed groups are:

| Group | Topics |
|---|---|
| **Before you start** | What this app does, how readiness is checked, Termux, RUN_COMMAND permission, allow-external-apps. |
| **Setup actions** | What the setup actions do, reinstall, check setup and Check now, uninstall, refresh, install Termux, grant Termux permission, open app settings. |
| **If something fails** | What the status means, what diagnostics contains. |
| **About this app** | What to include in a bug report. |

Each group is one card with hairline dividers. Every topic is a full-width, 48dp
row with a trailing chevron. Tapping the row expands its explanation in place
and rotates the chevron a quarter turn; tapping the open row closes it. Only one
row is expanded at a time, so opening another row collapses the previous one.
The Help page never opens a dialog: its rows are the full copy behind the
`ⓘ` dialogs for the topics they share.

The row is one focusable control. TalkBack reads the title, the `collapsed` or
`expanded` state from the row's state description, and whether the row opens or
closes the explanation. The chevron is decorative and is not a separate focus
stop.

A **Learn more in Help** action in an info dialog opens this page, expands the
matching row and scrolls it into view. The capture below was reached from the
Setup status card and is already scrolled to the expanded **What the status
means** row.

![Help page opened from an info dialog with the matching row expanded](images/ui/help-linked.png)

On Help, Back returns to the page that opened the dialog, not always to
Overview. A Help page opened from the hamburger menu keeps the normal Back rule
and returns to Overview.

## About

![About page with app, framework, recipe and license details](images/ui/about.png)

About contains the support information a user or maintainer needs:

- **App**: host name and package name, with the version shown as
  `versionName · build versionCode`; a compact **Copy support info** icon sits
  beside the version instead of a page-level primary button;
- **Framework**: the framework version, the `GPL-3.0-or-later` license and a
  **View source on GitHub** link that opens the repository in a browser. The
  full URL stays visible as smaller secondary text;
- **Recipe**: the agent display name and the declared capabilities in words; the
  card has one heading, so the old duplicate **Recipe** label is gone;
- **Copy support info**: puts a short support block on the clipboard. It
  contains only the app label/version, framework version, recipe id and Android
  API level — no device, account or command data.

## Menu and version footer

The hamburger button is the leading control in the HOME top bar and in the
result page's app header. It opens a navigation drawer over the current page: a
translucent scrim dims the page while a rounded, elevated surface slides in
below the app bar, aligned with the hamburger. The surface does not replace the
page and does not cover the top bar.

![Open menu drawer with the current Setup page marked and the version footer](images/ui/menu.png)

The drawer is built from platform views in the activity window. It is not a
`Dialog` and does not use AndroidX `DrawerLayout`/`NavigationView`, so the AAR
still has no AndroidX dependency. On a phone the surface is 320dp wide; on a
tablet whose smallest width is at least 600dp it is 360dp. Both are capped to
leave at least a 24dp scrim margin on the trailing edge, so a narrow
split-screen window gets the available width instead of a full-width panel. The
surface has a 16dp corner radius, a hairline border and 12dp elevation. On a
short window its height stops below the app bar and the rows scroll inside the
surface.

Opening fades the scrim in and slides the surface 12dp over 180ms; closing takes
140ms. Both are skipped when the system animator duration scale is zero, so the
menu does not delay a user who removed motion. The page behind the scrim is
hidden from accessibility while the drawer is open; the pane is announced as
**Go to** and the rows keep the order below.

The menu lists Overview, Setup, Setup status, Tools (only with
`Capability.DIAGNOSTICS`), Help and About. The current destination is marked
with a check and a bordered row, for example `Setup  ✓`; it is also announced as
"Setup, current page" to a screen reader. Every row is at least 48dp high. The
row order — Overview, Setup, Setup status, Tools, Help, About, **App actions**,
footer — is the TalkBack order.

When the host declares actions, an **App actions** heading and one row per
action appear before the footer. The footer shows the host label, the app
version and the framework version, for example:

```text
Setup test
Version 1.2.3 (42) · Framework 0.3.4
```

The footer is itself a 48dp target with a TalkBack description; tapping it
closes the menu and opens About. This keeps the version reachable from every
HOME page without adding it to the top bar.

Back or a tap on the scrim closes the drawer and stays on the current page. The
scrim is not a TalkBack stop; only the drawer's heading, rows and footer are.

## Back behavior

On a HOME page, Back is a small navigation stack:

1. If the menu is open, Back closes it and stays on the page.
2. Otherwise, if Help was opened from an info dialog's **Learn more in Help**
   action, Back returns to the page that opened the dialog.
3. Otherwise, if the current page is not Overview, Back returns to Overview.
   This includes Setup, Tools, Help and About.
4. On Overview, Back leaves the activity (Android's default).

The selected destination survives rotation through `onSaveInstanceState`.

Each HOME destination remembers its own vertical scroll offset while the
activity lives. Returning from a result or an asynchronous preflight refresh
restores the offset the user left; a destination opened for the first time
starts at the top.

Consent, running, result and uninstall are **full-screen flow stages**. They
replace the HOME shell instead of opening as pages inside it, so the top bar and
page title are absent. The result page keeps the hamburger in its app header;
consent, running and uninstall have no menu. These stages are not part of the
Back stack above HOME.

Consent **Cancel** and **Back** return to the HOME page that opened the stage
and send no command; uninstall **Cancel** and **Back** do the same. **Stop
listening** asks whether to stop watching the command or stay, and Back while a
command is running shows the same choice. Stopping closes the command reference
and returns HOME with the "may still be running in Termux" message; it never
claims the command was killed. On a result, Back returns to the HOME page that
started the command: a check returns to Overview or Setup with the refreshed
status card and preflight, while install, uninstall and open return to Setup.
A menu destination leaves the result for the chosen page. The result page has
no separate Done action; Back and the menu are its dismissal controls.

## Host actions

A host adds app-specific shortcuts by overriding `hostActions()` and returning
`SetupHostAction` values:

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

The framework calls the hook on the UI thread on every HOME render. It preserves
the returned order, treats a `null` list as empty, skips `null` entries and
keeps the first action when two ids match. The action runs on the UI thread
when tapped, either on its Overview button or in the menu's **App actions**
section. The host owns the side effect, such as `startActivity()`, and must not
retain the activity beyond its lifetime. The hook adds no permission and no
dependency. The second `SetupHostAction.of` overload above omits the
description; the description is used as the accessibility content description.

Actions are enabled by default. `enabledWhen()` receives the parsed
`SetupStatus`, or `null` before the first check. A gated action stays visible
with its label and content description, but its Overview button and menu row
are disabled while the predicate is false. The sample gates **Open Example
Agent** on a successful installed status; **Open Termux** does not depend on the
agent and keeps the default enabled predicate.

Host actions never appear on Setup, Tools, Help or About, and never inside the
full-screen flow stages.

## Host readiness checks

A host can add checks it owns to the readiness card by overriding
`hostChecks()`:

```java
@Override
protected List<SetupHostCheck> hostChecks() {
    return List.of(new SetupHostCheck("adb", "ADB", state, detail, actions));
}
```

A `SetupHostCheck` is a stable id, a label, a `State` (`OK`, `ATTENTION` or
`UNKNOWN`), an optional one-line detail and an ordered list of
`SetupHostAction`s. Each check is a gateway card under the readiness card, on
the Overview and on Setup alike: the state mark and the label only, and a tap
opens the check's own page with the full detail and its actions as buttons, the
first primary. The card therefore stays as short as the readiness and
agent-status cards, an action such as a connect button has a page to live on,
and a host check is never mixed into the Termux readiness card.
`withoutTile()` keeps a check that has nothing to run as a row in the readiness
cards only. The framework normalizes the list the same way
it does for host actions: `null` is empty, `null` entries are skipped and the
first check with an id wins.

The framework keeps no copy of a host check's state. The host runs its check,
records the new state and detail and calls `refreshHostChecks()`, which rebuilds
the current page on the UI thread; the call is safe from a background thread,
the thread a check usually finishes on. Nothing is rebuilt while a full-screen
flow stage is showing.

A host that can settle one of the Termux checks by another route adds that
action with `checkActions(TermuxPreflight.Result)`. The action is drawn in the
Termux check's own tile, after the framework's remediation, so the alternative
fix sits with the check it settles instead of in a separate card. The hook
receives the check's last state, so a host can keep the action hidden while the
check is already fine; returning `null` or an empty list adds nothing.

## Info buttons and help

Inline help is deliberately sparse. One `ⓘ` sits on the **Termux readiness**
card title, one on the **Agent status** card title, one on each **Setup actions**
or **Fix Termux** group title, one beside the Tools diagnostics entry point, and
one beside the About version. There are no per-readiness-row or per-action
icons. The icon is a 24dp vector in a 48dp `ImageButton`, tinted with the theme's
muted colour, and its content description comes from the help registry. The
targets are in separate 48dp rows with card or section spacing, so they do not
overlap at 1.0x or 1.3x font scale; the instrumentation suite measures their
screen bounds at both.

Tapping `ⓘ`:

- closes the hamburger menu first if it is open;
- opens a platform `AlertDialog` with the topic title and the exact Help body,
  plus **Learn more in Help** and **Close**;
- does not open a browser or run a command.

**Learn more in Help** closes the dialog, opens Help, expands the matching row
and scrolls it into view. Back returns to the Setup, Overview, Tools or About
page that opened the dialog. Choosing Help from the menu instead keeps the
normal Back-to-Overview rule.

The Help page iterates the same `SetupHelp` registry by group, so adding a topic
there also adds its row. A topic has one stable id, one title, one body, one
content description and exactly one group; `SetupHelpTest` rejects duplicates,
missing resources and empty groups.
