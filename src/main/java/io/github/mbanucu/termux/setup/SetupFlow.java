/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The agent-agnostic setup flow.
 *
 * <p>It owns the transitions every setup app needs:
 *
 * <pre>
 * IDLE -&gt; HOME -&gt; CONSENT -&gt; RUNNING -&gt; RESULT
 *            |                    ^
 *            +-&gt; UNINSTALL_CHOICE -+
 *            +-&gt; CHECK/OPEN -------+
 * </pre>
 *
 * <p>The flow never contains an agent name or command. It reads them from a
 * validated {@link SetupAgent}, checks Termux with a {@link TermuxPreflight} and
 * sends commands through a {@link CommandTransport}. The UI binds to {@link
 * Snapshot} and calls the action methods; every method returns {@code false}
 * instead of throwing when the action is not available in the current state.
 *
 * <p>Capabilities are enforced twice: {@link SetupAgentValidator} refuses an
 * inconsistent recipe, and this flow checks the live capability again before it
 * dispatches OPEN or a destructive uninstall. A missing capability hides the
 * action rather than failing at runtime.
 *
 * <p>The class is safe to call from one thread at a time (the UI thread in an
 * app). Transport callbacks may arrive on another thread; {@link Listener}
 * implementations that touch views must post to the main thread.
 */
public final class SetupFlow {

    /** The screen the flow is showing. */
    public enum Stage {
        /** The flow has not started. */
        IDLE,
        /** Home, with preflight and the last status. */
        HOME,
        /** The install consent is on screen. */
        CONSENT,
        /** A command is running. */
        RUNNING,
        /** A command finished and its result is on screen. */
        RESULT,
        /** The uninstall choices are on screen. */
        UNINSTALL_CHOICE,
        /** The flow was closed and its transport released. */
        CLOSED
    }

    /** The immutable state a screen renders. */
    public static final class Snapshot {

        private final Stage stage;
        private final TermuxPreflight.Report preflight;
        private final SetupStatus status;
        private final Command runningCommand;
        private final Command lastCommand;
        private final CommandResult lastResult;
        private final String message;
        private final String selectedUninstallId;
        private final List<UninstallOption> uninstallOptions;
        private final Consent consent;
        private final boolean openAvailable;
        private final boolean purgeAvailable;
        private final boolean checking;
        private final Map<Command.Purpose, CommandRun> commandRuns;

        private Snapshot(Stage stage, TermuxPreflight.Report preflight, SetupStatus status,
                Command runningCommand, Command lastCommand, CommandResult lastResult,
                String message, String selectedUninstallId,
                List<UninstallOption> uninstallOptions, Consent consent,
                boolean openAvailable, boolean purgeAvailable, boolean checking,
                Map<Command.Purpose, CommandRun> commandRuns) {
            this.stage = stage;
            this.preflight = preflight;
            this.status = status;
            this.runningCommand = runningCommand;
            this.lastCommand = lastCommand;
            this.lastResult = lastResult;
            this.message = message;
            this.selectedUninstallId = selectedUninstallId;
            this.uninstallOptions = uninstallOptions;
            this.consent = consent;
            this.openAvailable = openAvailable;
            this.purgeAvailable = purgeAvailable;
            this.checking = checking;
            this.commandRuns = Collections.unmodifiableMap(
                    new EnumMap<>(commandRuns));
        }

        /** @return the screen to show */
        public Stage stage() {
            return stage;
        }

        /** @return the last preflight report, or {@code null} before {@link #start()} */
        public TermuxPreflight.Report preflight() {
            return preflight;
        }

        /** @return the last parsed agent status, or {@code null} before a check */
        public SetupStatus status() {
            return status;
        }

        /** @return the command running now, or {@code null} */
        public Command runningCommand() {
            return runningCommand;
        }

        /** @return the last command, or {@code null} */
        public Command lastCommand() {
            return lastCommand;
        }

        /** @return the last result, or {@code null} */
        public CommandResult lastResult() {
            return lastResult;
        }

        /** @return a refusal or failure message, or {@code null} */
        public String message() {
            return message;
        }

        /** @return the selected uninstall option id, or {@code null} */
        public String selectedUninstallId() {
            return selectedUninstallId;
        }

        /** @return the uninstall options this flow may offer, never {@code null} */
        public List<UninstallOption> uninstallOptions() {
            return uninstallOptions;
        }

        /** @return the selected uninstall option, or {@code null} */
        public UninstallOption selectedUninstallOption() {
            for (UninstallOption option : uninstallOptions) {
                if (option.id().equals(selectedUninstallId)) {
                    return option;
                }
            }
            return null;
        }

        /** @return the consent shown before install, never {@code null} */
        public Consent consent() {
            return consent;
        }

        /** @return whether OPEN_AGENT is declared and has a command */
        public boolean openAvailable() {
            return openAvailable;
        }

        /** @return whether PURGE is declared */
        public boolean purgeAvailable() {
            return purgeAvailable;
        }

        /** @return whether any uninstall option is offered */
        public boolean uninstallAvailable() {
            return !uninstallOptions.isEmpty();
        }

        /** @return whether the preflight allows a command to be sent */
        public boolean canRunCommands() {
            return preflight != null && preflight.canRunCommands();
        }

        /** @return whether a background check is running */
        public boolean checking() {
            return checking;
        }

        /**
         * The last attempt of every command purpose this flow sent.
         *
         * <p>Keys are purposes; a value is absent until that purpose has run in
         * this flow. Ordered by the enum's declaration, so an install precedes
         * its check.
         *
         * @return an unmodifiable map, never {@code null}
         */
        public Map<Command.Purpose, CommandRun> commandRuns() {
            return commandRuns;
        }

        /**
         * The last attempt of one command purpose.
         *
         * @param purpose the purpose
         * @return the attempt, or {@code null} when that purpose has not run
         */
        public CommandRun commandRun(Command.Purpose purpose) {
            return commandRuns.get(purpose);
        }
    }

    /** Receives state changes and live output. */
    public interface Listener {

        /**
         * Called after every transition and preflight refresh.
         *
         * @param snapshot the immutable state
         */
        void onStateChanged(Snapshot snapshot);

        /**
         * Called with output while a command runs.
         *
         * @param command the command that produced it
         * @param chunk the text
         */
        default void onCommandOutput(Command command, String chunk) {
        }
    }

    /** A source of wall-clock time, injectable for deterministic tests. */
    public interface TimeSource {

        /** @return the current time in epoch milliseconds */
        long nowEpochMillis();
    }

    private final SetupAgent agent;
    private final TermuxPreflight preflight;
    private final CommandTransport transport;
    private final TimeSource time;
    private final List<UninstallOption> uninstallOptions;
    private final Consent consent;
    private final boolean openAvailable;
    private final boolean purgeAvailable;
    private final List<Listener> listeners = new ArrayList<>();

    private Stage stage = Stage.IDLE;
    private TermuxPreflight.Report preflightReport;
    private SetupStatus status;
    private Command runningCommand;
    private Command lastCommand;
    private CommandResult lastResult;
    private String message;
    private String selectedUninstallId;
    private CommandTransport.Handle activeHandle;
    private boolean closed;
    private boolean checking;
    private Command backgroundCheck;
    private final EnumMap<Command.Purpose, CommandRun> commandRuns =
            new EnumMap<>(Command.Purpose.class);

    /**
     * Creates a flow with the system clock.
     *
     * @param agent the validated recipe
     * @param preflight the Termux preflight
     * @param transport where commands go
     * @throws SetupValidationException when the recipe is invalid
     */
    public SetupFlow(SetupAgent agent, TermuxPreflight preflight, CommandTransport transport) {
        this(agent, preflight, transport, System::currentTimeMillis);
    }

    /**
     * Creates a flow.
     *
     * @param agent the recipe; validated before anything is stored
     * @param preflight the Termux preflight
     * @param transport where commands go
     * @param time the clock used for status timestamps
     * @throws SetupValidationException when the recipe is invalid
     */
    public SetupFlow(SetupAgent agent, TermuxPreflight preflight, CommandTransport transport,
            TimeSource time) {
        SetupAgentValidator.validate(agent);
        this.agent = agent;
        this.preflight = Objects.requireNonNull(preflight, "preflight");
        this.transport = Objects.requireNonNull(transport, "transport");
        this.time = Objects.requireNonNull(time, "time");
        this.consent = agent.consent();

        Set<Capability> capabilities = agent.capabilities();
        boolean purge = capabilities != null && capabilities.contains(Capability.PURGE);
        this.purgeAvailable = purge;
        this.openAvailable = capabilities != null
                && capabilities.contains(Capability.OPEN_AGENT)
                && !isBlank(agent.openCommand());

        List<UninstallOption> gated = new ArrayList<>();
        for (UninstallOption option : agent.uninstallOptions()) {
            if (option == null) {
                continue;
            }
            if (option.destructive() && !purge) {
                // The validator rejects this recipe. Keep the second gate here
                // in case a mutable recipe changed after validation.
                continue;
            }
            gated.add(option);
        }
        this.uninstallOptions = Collections.unmodifiableList(gated);
    }

    /**
     * Runs the preflight and moves to {@link Stage#HOME}.
     *
     * @return {@code true} when this call started the flow; {@code false} when it
     *     was already started or closed
     */
    public synchronized boolean start() {
        if (closed || stage != Stage.IDLE) {
            return false;
        }
        preflightReport = preflight.check();
        stage = Stage.HOME;
        message = null;
        emit();
        return true;
    }

    /**
     * Re-runs the preflight without changing the screen.
     *
     * <p>Used after the user grants RUN_COMMAND or installs Termux.
     *
     * @return {@code true} when the preflight ran
     */
    public synchronized boolean refreshPreflight() {
        if (closed || stage == Stage.IDLE) {
            return false;
        }
        preflightReport = preflight.check();
        emit();
        return true;
    }

    /**
     * Opens the install consent.
     *
     * @return {@code true} when the consent screen is now showing
     */
    public synchronized boolean requestInstall() {
        if (!isHomeOrResult()) {
            return false;
        }
        if (!canStartCommand()) {
            return refuse(blockMessage());
        }
        message = null;
        stage = Stage.CONSENT;
        emit();
        return true;
    }

    /**
     * Leaves the consent screen without sending anything.
     *
     * @return {@code true} when the consent was showing
     */
    public synchronized boolean cancelConsent() {
        if (stage != Stage.CONSENT) {
            return false;
        }
        message = null;
        stage = Stage.HOME;
        emit();
        return true;
    }

    /**
     * Accepts the consent and sends the install command.
     *
     * @return {@code true} when the install command was dispatched
     */
    public synchronized boolean confirmInstall() {
        if (stage != Stage.CONSENT) {
            return false;
        }
        if (!canStartCommand()) {
            return refuse(blockMessage());
        }
        if (consent == null || isBlank(consent.commandPreview())) {
            return refuse("The recipe has no consent command preview.");
        }
        if (!consent.commandPreview().equals(agent.installCommand())) {
            return refuse("The consent preview does not match the install command.");
        }
        dispatch(Command.install(agent.installCommand(),
                "Install " + agent.displayName(),
                "Install " + agent.displayName() + " in Termux"));
        return true;
    }

    /**
     * Runs the recipe's check command.
     *
     * @return {@code true} when the check was dispatched
     */
    public synchronized boolean check() {
        if (!isHomeOrResult()) {
            return false;
        }
        if (!canStartCommand()) {
            return refuse(blockMessage());
        }
        dispatch(Command.check(agent.checkCommand(),
                "Check " + agent.displayName(),
                "Report the state of " + agent.displayName()));
        return true;
    }

    /**
     * Runs the recipe's check command without leaving {@link Stage#HOME}.
     *
     * <p>The Overview status card uses this at startup so it fills itself in.
     * Unlike {@link #check()}, the result does not open the result screen: it
     * updates the status the home page renders and reports no message, so a
     * failing background check cannot take over the screen. A command that is
     * already running is left alone.
     *
     * @return {@code true} when a background check was sent
     */
    public synchronized boolean checkInBackground() {
        if (closed || stage != Stage.HOME || checking) {
            return false;
        }
        // A refused allow-external-apps is the one reason to run a check anyway:
        // the check is what proves the setting was repaired, so blocking it would
        // leave the readiness card wrong until the app restarts.
        if (!canStartCommand()
                && (preflightReport == null || !preflightReport.hasTermuxAccess())) {
            return false;
        }
        Command command = Command.check(agent.checkCommand(),
                "Check " + agent.displayName(),
                "Report the state of " + agent.displayName());
        checking = true;
        backgroundCheck = command;
        commandRuns.put(command.purpose(), CommandRun.started(command, now()));
        emit();

        CommandTransport.Callback callback = new CommandTransport.Callback() {
            @Override
            public void onStarted(Command started) {
                // The home screen shows the parsed status, not live output.
            }

            @Override
            public void onOutput(Command running, String chunk) {
                // A background check keeps its output out of the result pane.
            }

            @Override
            public void onFinished(Command finished, CommandResult result) {
                handleBackgroundFinished(finished, result);
            }
        };

        CommandTransport.Handle handle = null;
        try {
            handle = transport.send(command, callback);
        } catch (RuntimeException failed) {
            handleBackgroundFinished(command, CommandResult.failed(describe(failed), now()));
            return true;
        }
        if (checking && backgroundCheck == command) {
            activeHandle = handle;
        } else if (handle != null) {
            handle.close();
        }
        return true;
    }

    /**
     * Runs the recipe's open command when OPEN_AGENT is declared.
     *
     * @return {@code true} when the open command was dispatched
     */
    public synchronized boolean open() {
        if (!openAvailable) {
            return refuse("This recipe does not declare Capability.OPEN_AGENT.");
        }
        if (!isHomeOrResult()) {
            return false;
        }
        if (!canStartCommand()) {
            return refuse(blockMessage());
        }
        dispatch(Command.open(agent.openCommand(),
                agent.displayName(),
                "Start " + agent.displayName()));
        return true;
    }

    /**
     * Opens the uninstall choices.
     *
     * @return {@code true} when an option screen is now showing
     */
    public synchronized boolean requestUninstall() {
        if (!isHomeOrResult()) {
            return false;
        }
        if (uninstallOptions.isEmpty()) {
            return refuse("This recipe has no uninstall options.");
        }
        if (selectedUninstallId == null) {
            UninstallOption safe = defaultUninstallOption();
            if (safe != null) {
                selectedUninstallId = safe.id();
            }
        }
        message = null;
        stage = Stage.UNINSTALL_CHOICE;
        emit();
        return true;
    }

    /**
     * Selects one uninstall option.
     *
     * @param optionId the option id
     * @return {@code true} when the option exists and is offered
     */
    public synchronized boolean selectUninstall(String optionId) {
        if (stage != Stage.UNINSTALL_CHOICE) {
            return false;
        }
        UninstallOption option = findUninstallOption(optionId);
        if (option == null) {
            return refuse("Unknown uninstall option.");
        }
        selectedUninstallId = option.id();
        emit();
        return true;
    }

    /**
     * Leaves the uninstall choices.
     *
     * @return {@code true} when the choices were showing
     */
    public synchronized boolean cancelUninstall() {
        if (stage != Stage.UNINSTALL_CHOICE) {
            return false;
        }
        message = null;
        stage = Stage.HOME;
        emit();
        return true;
    }

    /**
     * Sends the selected uninstall option.
     *
     * @return {@code true} when the uninstall command was dispatched
     */
    public synchronized boolean confirmUninstall() {
        return confirmUninstall(selectedUninstallId);
    }

    /**
     * Sends one uninstall option.
     *
     * @param optionId the option id
     * @return {@code true} when the uninstall command was dispatched
     */
    public synchronized boolean confirmUninstall(String optionId) {
        if (stage != Stage.UNINSTALL_CHOICE) {
            return false;
        }
        UninstallOption option = findUninstallOption(optionId);
        if (option == null) {
            return refuse("Unknown uninstall option.");
        }
        if (option.destructive() && !purgeAvailable) {
            return refuse("This uninstall option requires Capability.PURGE.");
        }
        if (!canStartCommand()) {
            return refuse(blockMessage());
        }
        dispatch(Command.uninstall(option.command(), option.label(), option.description()));
        return true;
    }

    /**
     * Leaves a result screen and returns home.
     *
     * @return {@code true} when a result was showing
     */
    public synchronized boolean dismissResult() {
        if (stage != Stage.RESULT) {
            return false;
        }
        message = null;
        stage = Stage.HOME;
        emit();
        return true;
    }

    /**
     * Stops listening to a running command and returns home.
     *
     * <p>The command may still be running in Termux. The message says so; the
     * framework never claims it killed something it cannot reach.
     *
     * @return {@code true} when a command was running
     */
    public synchronized boolean abandonRun() {
        if (stage != Stage.RUNNING) {
            return false;
        }
        closeHandle();
        if (runningCommand != null) {
            CommandRun run = commandRuns.get(runningCommand.purpose());
            if (run != null) {
                commandRuns.put(runningCommand.purpose(), run.abandoned());
            }
        }
        runningCommand = null;
        lastResult = null;
        stage = Stage.HOME;
        message = "Stopped listening. The command may still be running in Termux.";
        emit();
        return true;
    }

    /**
     * Sends text to the running command's standard input.
     *
     * @param text the text to write
     * @return {@code true} when an interactive command accepted it
     */
    public synchronized boolean writeInput(String text) {
        if (stage != Stage.RUNNING || runningCommand == null
                || !runningCommand.interactive() || activeHandle == null || text == null) {
            return false;
        }
        activeHandle.write(text);
        return true;
    }

    /**
     * Reports a new terminal grid to the running command.
     *
     * @param columns the width in cells
     * @param rows the height in cells
     * @return {@code true} when a command accepted the size
     */
    public synchronized boolean resize(int columns, int rows) {
        if (stage != Stage.RUNNING || activeHandle == null
                || columns <= 0 || rows <= 0) {
            return false;
        }
        activeHandle.resize(columns, rows);
        return true;
    }

    /** @return the current immutable state */
    public synchronized Snapshot snapshot() {
        return snapshotLocked();
    }

    /** @return the recipe id; never an agent-specific constant in this class */
    public String agentId() {
        return agent.id();
    }

    /** @return the recipe display name */
    public String displayName() {
        return agent.displayName();
    }

    /** @return the consent shown before install */
    public Consent consent() {
        return consent;
    }

    /** @return the uninstall options the flow may offer */
    public List<UninstallOption> uninstallOptions() {
        return uninstallOptions;
    }

    /** @return whether OPEN_AGENT is declared and has a command */
    public boolean openAvailable() {
        return openAvailable;
    }

    /** @return whether PURGE is declared */
    public boolean purgeAvailable() {
        return purgeAvailable;
    }

    /**
     * Adds a listener.
     *
     * @param listener the listener
     */
    public synchronized void addListener(Listener listener) {
        if (listener == null || closed) {
            return;
        }
        listeners.add(listener);
        if (stage != Stage.IDLE) {
            listener.onStateChanged(snapshotLocked());
        }
    }

    /**
     * Removes a listener.
     *
     * @param listener the listener
     */
    public synchronized void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    /**
     * Stops the transport and closes the flow.
     *
     * <p>Safe to call more than once.
     */
    public synchronized void close() {
        if (closed) {
            return;
        }
        closeHandle();
        checking = false;
        backgroundCheck = null;
        stage = Stage.CLOSED;
        closed = true;
        transport.close();
        emit();
        listeners.clear();
    }

    private void dispatch(Command command) {
        if (checking) {
            // A foreground command owns the transport from here on. Its callback
            // will no longer be accepted, so the background attempt is marked
            // abandoned instead of looking like a step that never settles.
            closeHandle();
            if (backgroundCheck != null) {
                CommandRun background = commandRuns.get(backgroundCheck.purpose());
                if (background != null && background.running()) {
                    commandRuns.put(backgroundCheck.purpose(), background.abandoned());
                }
            }
            checking = false;
            backgroundCheck = null;
        }
        runningCommand = command;
        lastCommand = command;
        lastResult = null;
        message = null;
        stage = Stage.RUNNING;
        commandRuns.put(command.purpose(), CommandRun.started(command, now()));
        emit();

        CommandTransport.Callback callback = new CommandTransport.Callback() {
            @Override
            public void onStarted(Command started) {
                // The flow already moved to RUNNING before sending.
            }

            @Override
            public void onOutput(Command running, String chunk) {
                handleOutput(running, chunk);
            }

            @Override
            public void onFinished(Command finished, CommandResult result) {
                handleFinished(finished, result);
            }
        };

        CommandTransport.Handle handle = null;
        try {
            handle = transport.send(command, callback);
        } catch (RuntimeException failed) {
            handleFinished(command, CommandResult.failed(describe(failed), now()));
            return;
        }
        if (stage == Stage.RUNNING && runningCommand == command) {
            activeHandle = handle;
        } else if (handle != null) {
            // The transport finished synchronously before returning its handle.
            handle.close();
        }
    }

    private void handleOutput(Command command, String chunk) {
        if (chunk == null || chunk.isEmpty()) {
            return;
        }
        List<Listener> copy;
        synchronized (this) {
            if (closed || stage != Stage.RUNNING || runningCommand != command) {
                return;
            }
            copy = new ArrayList<>(listeners);
        }
        for (Listener listener : copy) {
            listener.onCommandOutput(command, chunk);
        }
    }

    private synchronized void handleBackgroundFinished(Command command, CommandResult result) {
        if (closed || !checking || backgroundCheck != command) {
            return;
        }
        closeHandle();
        checking = false;
        backgroundCheck = null;
        lastResult = result == null
                ? CommandResult.failed("The transport returned no result.", now())
                : result;
        recordFinished(command, lastResult);
        settleExternalApps(lastResult);
        status = parseStatus(lastResult);
        message = null;
        emit();
    }

    /**
     * A command that Termux ran proves allow-external-apps, and one it refused
     * for want of the setting proves the opposite; either way no file read can
     * settle it, so refresh the preflight and stop the readiness card guessing.
     */
    private void settleExternalApps(CommandResult result) {
        if (result.success()) {
            preflight.confirmAllowExternalApps();
        } else if (refusedExternalApps(result)) {
            preflight.refuseAllowExternalApps();
        } else {
            return;
        }
        preflightReport = preflight.check();
    }

    /**
     * Whether Termux refused the command because allow-external-apps is off.
     *
     * <p>Termux answers RUN_COMMAND with an error that names the setting, so a
     * failure that mentions it is the refusal itself, not a command that ran and
     * exited non-zero. Only the transport error and stderr are read: a command's
     * own output may quote the setting for other reasons.
     */
    private static boolean refusedExternalApps(CommandResult result) {
        return mentionsAllowExternalApps(result.error())
                || mentionsAllowExternalApps(result.stderr());
    }

    private static boolean mentionsAllowExternalApps(String text) {
        return text != null && text.toLowerCase(Locale.ROOT).contains("allow-external-apps");
    }

    private synchronized void handleFinished(Command command, CommandResult result) {
        if (closed || stage != Stage.RUNNING || runningCommand != command) {
            return;
        }
        closeHandle();
        runningCommand = null;
        lastResult = result == null
                ? CommandResult.failed("The transport returned no result.", now())
                : result;
        recordFinished(command, lastResult);
        settleExternalApps(lastResult);
        if (command.purpose() == Command.Purpose.CHECK) {
            status = parseStatus(lastResult);
        }
        stage = Stage.RESULT;
        message = lastResult.success() ? null : lastResult.summary();
        emit();
    }

    private SetupStatus parseStatus(CommandResult result) {
        long checkedAt = now();
        SetupStatus parsed = SetupStatusParser.parse(result.output(), checkedAt);
        if (!parsed.installed() && parsed.lastError() == null && !result.success()) {
            return new SetupStatus(false, parsed.version(), parsed.packageState(),
                    parsed.runtimeState(), result.summary(), parsed.rawOutput(), checkedAt);
        }
        return parsed;
    }

    /**
     * Stores a finished attempt next to the one started when it was sent.
     *
     * <p>A transport may finish synchronously before {@link #dispatch} has
     * recorded a start (or the background check path has); in that case the
     * finish time doubles as the start, giving a zero-length duration instead of
     * an invented one.
     */
    private void recordFinished(Command command, CommandResult result) {
        CommandRun started = commandRuns.get(command.purpose());
        long startedAt = started != null && started.command() == command
                && started.startedAtEpochMillis() > 0L
                ? started.startedAtEpochMillis() : result.finishedAtEpochMillis();
        commandRuns.put(command.purpose(), CommandRun.finished(command, startedAt, result));
    }

    private void closeHandle() {
        if (activeHandle != null) {
            activeHandle.close();
            activeHandle = null;
        }
    }

    private boolean canStartCommand() {
        return preflightReport != null && preflightReport.canRunCommands();
    }

    private boolean isHomeOrResult() {
        return stage == Stage.HOME || stage == Stage.RESULT;
    }

    private boolean refuse(String reason) {
        message = reason == null || reason.trim().isEmpty()
                ? "That action is not available right now."
                : reason;
        emit();
        return false;
    }

    private String blockMessage() {
        if (preflightReport == null) {
            return "Run the Termux preflight first.";
        }
        String summary = preflightReport.blockingSummary();
        return summary.isEmpty() ? "Termux is not ready for a command." : summary;
    }

    private UninstallOption defaultUninstallOption() {
        for (UninstallOption option : uninstallOptions) {
            if (!option.destructive()) {
                return option;
            }
        }
        // A recipe with only destructive choices must not preselect one. The
        // user has to pick it before confirmUninstall() can send anything.
        return null;
    }

    private UninstallOption findUninstallOption(String optionId) {
        if (optionId == null) {
            return null;
        }
        for (UninstallOption option : uninstallOptions) {
            if (optionId.equals(option.id())) {
                return option;
            }
        }
        return null;
    }

    private Snapshot snapshotLocked() {
        return new Snapshot(stage, preflightReport, status, runningCommand, lastCommand,
                lastResult, message, selectedUninstallId, uninstallOptions, consent,
                openAvailable, purgeAvailable, checking, commandRuns);
    }

    private void emit() {
        Snapshot snapshot = snapshotLocked();
        List<Listener> copy = new ArrayList<>(listeners);
        for (Listener listener : copy) {
            listener.onStateChanged(snapshot);
        }
    }

    private long now() {
        return time.nowEpochMillis();
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static String describe(RuntimeException failed) {
        String message = failed.getMessage();
        return message == null || message.trim().isEmpty()
                ? "Could not send the command: " + failed.getClass().getSimpleName()
                : message;
    }
}
