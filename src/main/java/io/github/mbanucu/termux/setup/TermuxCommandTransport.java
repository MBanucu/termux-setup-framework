/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import android.Manifest;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import io.github.mbanucu.termux.TermuxCommand;
import io.github.mbanucu.termux.TermuxContract;
import io.github.mbanucu.termux.TermuxIntentSpec;
import io.github.mbanucu.termux.TermuxResult;
import io.github.mbanucu.termux.TermuxResultDispatcher;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The Android implementation of {@link CommandTransport} on top of the pinned
 * {@code termux-run-command} and {@code termux-result} artifacts.
 *
 * <p>A command is sent to Termux's {@code RUN_COMMAND} service as a background
 * {@code app-shell} command. Termux's answer arrives through a one-shot
 * {@link PendingIntent} and a receiver registered only for the duration of that
 * command. The framework declares no service and posts no notification of its
 * own; Termux owns the notification for the command it runs.
 *
 * <p>Live output is optional and honest. Termux cannot hand another app a pipe,
 * so a running command's output can only be tailed over a socket. That socket
 * needs {@code android.permission.INTERNET}, which the framework deliberately
 * does not request. When the <em>host</em> holds the permission, this transport
 * opens a loopback listener and has Termux's shell tee the command's output to
 * it; otherwise the command still runs and its full output arrives in the
 * result bundle when it finishes. The library therefore works without INTERNET
 * and gains a live terminal when the host opts in.
 *
 * <p>The transport is safe to use from one thread at a time, like the flow. Its
 * callbacks may arrive on a background thread; the screens post them to the
 * main thread.
 */
public final class TermuxCommandTransport implements CommandTransport {

    /** Prefix of the process-local broadcast action used for one result. */
    private static final String ACTION_PREFIX =
            "io.github.mbanucu.termux.setup.action.RESULT.";

    private final Context context;
    private final boolean liveOutput;
    private final Map<Integer, Run> runs = new ConcurrentHashMap<>();
    private final AtomicInteger nextRequestCode = new AtomicInteger(1);
    private final ExecutorService finisher;
    private volatile boolean closed;

    /**
     * Creates a transport for a context.
     *
     * <p>Live output is enabled only when the host holds the INTERNET
     * permission, because the framework does not request it.
     *
     * @param context any context; the application context is retained
     */
    public TermuxCommandTransport(Context context) {
        this(context, true);
    }

    /**
     * Creates a transport.
     *
     * @param context any context; the application context is retained
     * @param liveOutput whether to request live output when the host holds
     *     INTERNET; {@code false} always uses the final result bundle
     */
    public TermuxCommandTransport(Context context, boolean liveOutput) {
        Objects.requireNonNull(context, "context");
        Context application = context.getApplicationContext();
        this.context = application == null ? context : application;
        this.liveOutput = liveOutput;
        ThreadFactory threads = runnable -> {
            Thread thread = new Thread(runnable, "setup-command-result");
            thread.setDaemon(true);
            return thread;
        };
        this.finisher = Executors.newSingleThreadExecutor(threads);
    }

    /**
     * Whether live output will be attempted for a command.
     *
     * @return {@code true} when the host holds INTERNET and live output is on
     */
    public boolean liveOutputAvailable() {
        return liveOutput && hasInternetPermission();
    }

    @Override
    public Handle send(Command command, Callback callback) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(callback, "callback");
        if (closed) {
            callback.onFinished(command,
                    CommandResult.failed("The transport is closed.", System.currentTimeMillis()));
            return new ClosedHandle();
        }

        int requestCode = nextRequestCode.getAndIncrement();
        Run run = new Run(requestCode, command, callback);
        runs.put(requestCode, run);
        try {
            run.start();
        } catch (RuntimeException failed) {
            run.fail(failed);
        }
        return run;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        for (Run run : runs.values()) {
            run.closeQuietly();
        }
        runs.clear();
        finisher.shutdownNow();
    }

    private boolean hasInternetPermission() {
        return context.checkSelfPermission(Manifest.permission.INTERNET)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * The shell wrapper that gives the command a PTY and, when a port was
     * opened, copies its output to the app while Termux keeps its own copy for
     * the result bundle.
     *
     * <p>Package-private for the JVM-side wrapper test; it contains no Android
     * calls.
     */
    static String wrap(String command, int port, boolean interactive) {
        String quoted = shellQuote(command);
        String inner = "bash -lc " + quoted;
        String scripted = "if command -v script >/dev/null 2>&1; then "
                + "TERM=xterm-256color script -q -f -e -c " + shellQuote(inner)
                + " /dev/null; "
                + "else bash -lc " + quoted + "; fi";
        if (port <= 0) {
            return scripted;
        }
        String feed = interactive ? " <&3" : " < /dev/null";
        String tee = "if command -v stdbuf >/dev/null 2>&1; then "
                + "stdbuf -oL tee >(cat >&3); "
                + "else tee >(cat >&3); fi";
        return "exec 3<>/dev/tcp/127.0.0.1/" + port + " 2>/dev/null "
                + "|| exec 3<>/dev/null; "
                + "{ " + scripted + " ; }" + feed + " 2>&1 | " + tee
                + "; exit ${PIPESTATUS[0]}";
    }

    private static String shellQuote(String text) {
        return "'" + text.replace("'", "'\\''") + "'";
    }

    private static String describe(RuntimeException failed) {
        String message = failed.getMessage();
        return message == null || message.trim().isEmpty()
                ? "Could not start the command: " + failed.getClass().getSimpleName()
                : message;
    }

    /** One command's receiver, optional loopback listener and handle. */
    private final class Run implements Handle {

        private final int requestCode;
        private final Command command;
        private final Callback callback;
        private final String action;
        private final AtomicBoolean finished = new AtomicBoolean();
        private final AtomicBoolean closed = new AtomicBoolean();
        private final AtomicBoolean sawOutput = new AtomicBoolean();
        private final Object inputLock = new Object();
        private final StringBuilder pendingInput = new StringBuilder();

        private BroadcastReceiver receiver;
        private volatile ServerSocket server;
        private Socket client;
        private Thread reader;
        private volatile boolean receiverRegistered;
        private volatile boolean interactive;

        Run(int requestCode, Command command, Callback callback) {
            this.requestCode = requestCode;
            this.command = command;
            this.callback = callback;
            this.action = ACTION_PREFIX + UUID.randomUUID();
        }

        void start() {
            registerReceiver();
            int port = 0;
            if (liveOutputAvailable()) {
                port = openServer();
            }
            interactive = command.interactive() && port > 0;
            String wrapper = wrap(command.command(), port, interactive);
            TermuxCommand termux = TermuxCommand.builder(context)
                    .script(TermuxContract.DEFAULT_BASH)
                    .args("-lc", wrapper)
                    .workdir(TermuxContract.DEFAULT_HOME)
                    .runner("app-shell")
                    .background(true)
                    .label(command.label())
                    .description(command.description())
                    .build();
            Intent intent = termux.build();
            int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Termux fills the result bundle into this PendingIntent, so it
                // must stay mutable. Below API 31 that is the default.
                pendingFlags |= PendingIntent.FLAG_MUTABLE;
            }
            PendingIntent result = PendingIntent.getBroadcast(context, requestCode,
                    new Intent(action).setPackage(context.getPackageName()), pendingFlags);
            intent.putExtra(TermuxIntentSpec.EXTRA_PENDING_INTENT, result);
            ComponentName started = context.startService(intent);
            if (started == null) {
                throw new IllegalStateException(
                        "Termux did not accept the command; RUN_COMMAND is unavailable.");
            }
            callback.onStarted(command);
        }

        private void registerReceiver() {
            receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context from, Intent intent) {
                    if (!finished.compareAndSet(false, true)) {
                        return;
                    }
                    runs.remove(requestCode, Run.this);
                    unregisterReceiver();
                    final TermuxResult result = TermuxResultDispatcher.parse(intent);
                    try {
                        finisher.execute(() -> finish(result));
                    } catch (RejectedExecutionException stopped) {
                        // The transport closed after the receiver ran. There is
                        // no listener left to tell, and the command has ended.
                    }
                }
            };
            IntentFilter filter = new IntentFilter(action);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                context.registerReceiver(receiver, filter);
            }
            receiverRegistered = true;
        }

        private void unregisterReceiver() {
            if (!receiverRegistered) {
                return;
            }
            receiverRegistered = false;
            try {
                context.unregisterReceiver(receiver);
            } catch (IllegalArgumentException alreadyGone) {
                // The receiver was never registered or Android already removed it.
            }
        }

        /**
         * Opens a loopback listener and starts reading it.
         *
         * @return the port, or {@code 0} when a socket cannot be used
         */
        private int openServer() {
            try {
                ServerSocket socket = new ServerSocket(0, 1,
                        InetAddress.getByName("127.0.0.1"));
                server = socket;
                reader = new Thread(this::readOutput, "setup-command-output");
                reader.setDaemon(true);
                reader.start();
                return socket.getLocalPort();
            } catch (IOException | SecurityException unavailable) {
                closeServer();
                return 0;
            }
        }

        private void readOutput() {
            try {
                ServerSocket listener = server;
                if (listener == null) {
                    return;
                }
                Socket accepted = listener.accept();
                synchronized (inputLock) {
                    if (closed.get() || server == null) {
                        try {
                            accepted.close();
                        } catch (IOException ignored) {
                            // Closing is best effort.
                        }
                        return;
                    }
                    client = accepted;
                    flushPendingInputLocked();
                }
                try (InputStream input = accepted.getInputStream();
                        InputStreamReader text = new InputStreamReader(input,
                                StandardCharsets.UTF_8)) {
                    char[] buffer = new char[4096];
                    int read;
                    while ((read = text.read(buffer)) != -1) {
                        if (closed.get()) {
                            return;
                        }
                        String chunk = new String(buffer, 0, read);
                        sawOutput.set(true);
                        try {
                            callback.onOutput(command, chunk);
                        } catch (RuntimeException ignored) {
                            // A listener must not stop the socket and lose the result.
                        }
                    }
                }
            } catch (IOException stopped) {
                // The command finished, the app moved on, or the host has no
                // INTERNET. The result bundle remains the authoritative output.
            }
        }

        private void feedInput(String text) {
            synchronized (inputLock) {
                if (closed.get() || text == null || text.isEmpty()) {
                    return;
                }
                OutputStream output = outputStream();
                if (output == null) {
                    if (pendingInput.length() + text.length() <= 64 * 1024) {
                        pendingInput.append(text);
                    }
                    return;
                }
                try {
                    output.write(text.getBytes(StandardCharsets.UTF_8));
                    output.flush();
                } catch (IOException ignored) {
                    // The command side closed the socket; the result still arrives.
                }
            }
        }

        private OutputStream outputStream() {
            if (client == null || client.isClosed()) {
                return null;
            }
            try {
                return client.getOutputStream();
            } catch (IOException unavailable) {
                return null;
            }
        }

        private void flushPendingInputLocked() {
            if (pendingInput.length() == 0) {
                return;
            }
            OutputStream output = outputStream();
            if (output == null) {
                return;
            }
            try {
                output.write(pendingInput.toString().getBytes(StandardCharsets.UTF_8));
                output.flush();
                pendingInput.setLength(0);
            } catch (IOException ignored) {
                // The command side closed the socket; the result still arrives.
            }
        }

        private void finish(TermuxResult termuxResult) {
            closeServer();
            joinReader(2_000);
            closeClient();
            joinReader(500);
            CommandResult result = TermuxResultAdapter.adapt(termuxResult,
                    sawOutput.get(), System.currentTimeMillis());
            try {
                callback.onFinished(command, result);
            } catch (RuntimeException ignored) {
                // The flow's listener must not take the transport down.
            }
            closed.set(true);
        }

        private void joinReader(long millis) {
            Thread thread = reader;
            if (thread == null || thread == Thread.currentThread()) {
                return;
            }
            try {
                thread.join(millis);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }

        private void closeServer() {
            ServerSocket socket = server;
            server = null;
            if (socket != null) {
                try {
                    socket.close();
                } catch (IOException ignored) {
                    // Closing is best effort.
                }
            }
        }

        private void closeClient() {
            synchronized (inputLock) {
                Socket socket = client;
                client = null;
                if (socket != null) {
                    try {
                        socket.close();
                    } catch (IOException ignored) {
                        // Closing is best effort.
                    }
                }
            }
        }

        void fail(RuntimeException failed) {
            if (!finished.compareAndSet(false, true)) {
                return;
            }
            runs.remove(requestCode, this);
            closeQuietly();
            try {
                callback.onFinished(command, CommandResult.failed(describe(failed),
                        System.currentTimeMillis()));
            } catch (RuntimeException ignored) {
                // The flow's listener must not take the transport down.
            }
        }

        @Override
        public void write(String text) {
            if (!command.interactive() || !interactive) {
                return;
            }
            feedInput(text);
        }

        @Override
        public void resize(int columns, int rows) {
            // A background RUN_COMMAND has no external window to resize. The
            // wrapper uses script's 80x24 PTY; a host that needs a sized PTY can
            // supply its own CommandTransport with the control channel.
        }

        @Override
        public void close() {
            closeQuietly();
        }

        void closeQuietly() {
            if (!closed.compareAndSet(false, true)) {
                return;
            }
            runs.remove(requestCode, this);
            unregisterReceiver();
            closeServer();
            closeClient();
        }
    }

    /** A handle for a transport that was already closed. */
    private static final class ClosedHandle implements Handle {
    }
}
