/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import io.github.mbanucu.R;
import io.github.mbanucu.terminal.TerminalView;
import io.github.mbanucu.termux.TermuxContract;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The shared, unbranded setup screens.
 *
 * <p>A consuming app subclasses this activity, returns its {@link SetupAgent}
 * recipe and declares the subclass in its manifest with its own label, icon and
 * theme. The activity builds the home/status, consent, running, result and
 * uninstall screens from one {@link SetupFlow}; it contains no agent name, no
 * agent command and no product colour.
 *
 * <p>The HOME stage is a navigation shell with a top bar and one content page at
 * a time. The hamburger menu switches between Overview, Setup, Setup status,
 * the optional Tools page, Help and About; consent, running, result and uninstall stay
 * full-screen without navigation chrome. The menu footer shows the host app
 * version and the framework version and opens About.
 *
 * <p>One info button per card or action group opens a short platform dialog
 * from the {@link SetupHelp} registry; the Help page lists the same topics by
 * group. The registry is the only topic list, so inline help and the Help page
 * cannot drift apart. A dialog's <em>Learn more in Help</em> action opens the
 * matching Help row and Back returns to the page that opened it.
 *
 * <p>The framework's app label and icon are read from the host package, not
 * bundled here. The colours come from {@link SetupTheme#from(android.content.Context)},
 * which resolves the activity theme's standard attributes and a fixed night
 * palette when the system is in dark mode; a host can override
 * {@link #setupTheme()} for an accent or a complete palette. The status and
 * navigation bar follow the resolved palette so their icons stay legible.
 *
 * <p>The activity keeps no service, schedules no work and posts no notification.
 * A running command lives in Termux; the activity listens for its result only
 * while it exists, and says so when listening stops.
 */
public abstract class SetupActivity extends Activity {

    private static final int REQUEST_RUN_COMMAND = 41;
    private static final String TERMUX_FDROID = "https://f-droid.org/packages/com.termux/";
    private static final String STATE_DESTINATION = "setup_destination";
    private static final String STATE_CHECK_ORIGIN = "setup_check_origin";
    private static final String STATE_HELP_RETURN = "setup_help_return";
    private static final String STATE_HOST_CHECK_RETURN = "setup_host_check_return";

    private SetupFlow flow;
    private SetupAgent agent;
    private SetupTheme theme;
    private StringBuilder output = new StringBuilder();
    private SetupFlow.Stage previousStage = SetupFlow.Stage.IDLE;
    private TerminalView terminal;
    private Destination destination = Destination.OVERVIEW;
    /** The host check the HOST_CHECK page shows, and the label for its title. */
    private String hostCheckId;
    private String hostCheckTitle;
    private Destination checkOrigin = Destination.SETUP;
    private boolean autoCheckAttempted;
    // A rebuild replaces every view on the page, so one that arrives between a
    // touch's down and up removes the pressed view and the tap is lost. Such a
    // rebuild is held until the gesture ends.
    private boolean touchInProgress;
    private boolean renderPending;
    private FrameLayout menuOverlay;
    private boolean menuOpen;
    private View menuBackgroundView;
    private int menuBackgroundAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO;
    private AlertDialog stopListeningDialog;
    private LinearLayout homeRoot;
    private FrameLayout homeContent;
    private ScrollView homeScroll;
    private Destination homeScrollDestination;
    private final EnumMap<Destination, Integer> destinationScroll =
            new EnumMap<>(Destination.class);
    private TextView pageTitle;
    // Re-read and normalized on every HOME render; never reused across renders.
    private List<SetupHostAction> hostActionsForRender = Collections.emptyList();
    // Re-read and normalized on every HOME render; never reused across renders.
    private List<SetupHostCheck> hostChecksForRender = Collections.emptyList();
    // The Help page keeps one topic open at a time. The view references belong
    // to the current Help page and are cleared whenever that page is rebuilt.
    private SetupHelp expandedHelp;
    private View expandedHelpHeader;
    private TextView expandedHelpBody;
    private ImageView expandedHelpChevron;
    // Set when a dialog's Learn more action requests one Help row; consumed by
    // the next Help build. The return destination makes Back leave Help for the
    // page that opened the dialog.
    private SetupHelp pendingHelpTopic;
    private Destination helpReturnDestination;
    // The page a host check's card was opened from, so Back returns there
    // instead of always going to the Overview.
    private Destination hostCheckReturnDestination;

    /**
     * The recipe this activity drives.
     *
     * <p>Implementations should return a stable, immutable value. The flow
     * validates it before the first screen.
     *
     * @return the recipe, never {@code null}
     */
    protected abstract SetupAgent agent();

    /**
     * The device probes used for the preflight.
     *
     * @return the probes; the Android probes by default
     */
    protected TermuxPreflight.Probes probes() {
        return new AndroidTermuxProbes(this);
    }

    /**
     * The transport commands are sent through.
     *
     * <p>The default is the Termux-backed implementation. A host that already
     * owns a richer transport, such as one with a sized PTY and a control
     * channel, can return it here.
     *
     * @return the transport, never {@code null}
     */
    protected CommandTransport createTransport() {
        return new TermuxCommandTransport(this);
    }

    /**
     * The palette the screens draw with.
     *
     * @return the palette; resolved from the activity theme by default
     */
    protected SetupTheme setupTheme() {
        return SetupTheme.from(this);
    }

    /**
     * The app-specific shortcuts this host offers on the HOME stage.
     *
     * <p>The activity calls this on the UI thread each time a HOME page is
     * rendered, and reads the list again on the next render. The returned order
     * is preserved. A {@code null} return is treated as empty, {@code null}
     * entries are skipped, and when two actions share an id the first one wins;
     * ids are compared exactly. The list is copied, so a host may return a
     * mutable list and change it between renders.
     *
     * <p>An action runs on the UI thread when the user taps it on Overview or in
     * the hamburger menu. An action with an enabled predicate is rendered but
     * cannot be tapped while the predicate is false, so a host can gate an open
     * shortcut on a successful installed status. The host owns any activity
     * start or other side effect, and must not retain the activity beyond its
     * lifetime. This hook adds no permission and no dependency.
     *
     * @return the actions, or {@code null} for none
     */
    protected List<SetupHostAction> hostActions() {
        return Collections.emptyList();
    }

    /**
     * The readiness checks this host app adds to the Termux ones.
     *
     * <p>The activity calls this on the UI thread each time a HOME page is
     * rendered. The checks appear under the Termux rows in the Overview and
     * Setup readiness cards, and as their own tiles, with their actions, on the
     * readiness details page. The returned order is preserved. A {@code null}
     * return is treated as empty, {@code null} entries are skipped, and when two
     * checks share an id the first one wins; ids are compared exactly.
     *
     * @return the host checks, in the order they should be read
     */
    protected List<SetupHostCheck> hostChecks() {
        return Collections.emptyList();
    }

    /**
     * Extra actions this host adds to one of the framework's readiness checks.
     *
     * <p>The activity calls this on the UI thread while building the readiness
     * details page, once per Termux check. The actions appear in that check's
     * tile, after the framework's own remediation, whether or not the check
     * passed: a host action is an alternative way to settle the check, not a
     * second copy of the framework's fix. A {@code null} return is treated as
     * empty, {@code null} entries are skipped and the first action with an id
     * wins.
     *
     * @param result the check and its last state, so a host can keep a repair
     *     hidden while the check is already fine
     * @return the host actions for that tile, in the order they should be read
     */
    protected List<SetupHostAction> checkActions(TermuxPreflight.Result result) {
        return Collections.emptyList();
    }

    /**
     * Rebuilds the current page after a host check changed its result.
     *
     * <p>A host check usually finishes on a background thread, so this may be
     * called from any thread; the rebuild is posted to the UI thread. Nothing
     * happens while the activity is finishing, before the flow has started, or
     * while a full-screen flow stage is showing.
     */
    protected final void refreshHostChecks() {
        runOnUiThread(() -> {
            if (flow == null || isFinishing() || isDestroyed()) {
                return;
            }
            SetupFlow.Snapshot snapshot = flow.snapshot();
            if (snapshot == null || snapshot.stage() != SetupFlow.Stage.HOME) {
                return;
            }
            render(snapshot);
        });
    }

    /**
     * Whether Termux is currently known to accept a command.
     *
     * <p>It is false while a check is unknown or refused, so a host that has just
     * repaired something can tell whether the check has settled yet.
     *
     * @return whether the readiness card says commands can run
     */
    protected final boolean termuxReady() {
        if (flow == null) {
            return false;
        }
        SetupFlow.Snapshot snapshot = flow.snapshot();
        return snapshot != null && snapshot.preflight() != null
                && snapshot.preflight().canRunCommands();
    }

    /**
     * Runs the status check now, the same one the readiness tile fills itself from.
     *
     * <p>A host repair can change what Termux accepts, so the check that settles
     * the readiness card should run as soon as the repair reports success instead
     * of waiting for the next launch. Nothing happens while the activity is
     * finishing, before the flow has started, or while a full-screen stage is
     * showing.
     *
     * @return whether a check was started
     */
    protected final boolean checkTermuxNow() {
        if (flow == null || isFinishing() || isDestroyed()) {
            return false;
        }
        SetupFlow.Snapshot snapshot = flow.snapshot();
        if (snapshot == null || snapshot.stage() != SetupFlow.Stage.HOME) {
            return false;
        }
        return flow.checkInBackground();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        theme = setupTheme();
        if (theme == null) {
            theme = SetupTheme.from(this);
        }
        configureWindow();
        restoreDestination(savedInstanceState);

        Object retained = getLastNonConfigurationInstance();
        if (retained instanceof Retained) {
            Retained state = (Retained) retained;
            flow = state.flow;
            agent = state.agent;
            output = state.output;
            previousStage = flow.snapshot().stage();
        } else {
            try {
                agent = agent();
                flow = new SetupFlow(agent, new TermuxPreflight(probes()),
                        createTransport());
            } catch (SetupValidationException invalid) {
                showRecipeError(invalid);
                return;
            } catch (RuntimeException failed) {
                showRecipeError(failed);
                return;
            }
        }

        flow.addListener(listener);
        if (flow.snapshot().stage() == SetupFlow.Stage.IDLE) {
            flow.start();
        } else {
            render(flow.snapshot());
        }
        maybeAutoCheck();
    }

    @Override
    protected void onDestroy() {
        dismissMenu(false);
        if (stopListeningDialog != null) {
            stopListeningDialog.dismiss();
            stopListeningDialog = null;
        }
        if (flow != null) {
            flow.removeListener(listener);
            if (!isChangingConfigurations()) {
                flow.close();
            }
        }
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_DESTINATION, destination.name());
        outState.putString(STATE_CHECK_ORIGIN, checkOrigin.name());
        if (helpReturnDestination != null) {
            outState.putString(STATE_HELP_RETURN, helpReturnDestination.name());
        }
        if (hostCheckReturnDestination != null) {
            outState.putString(STATE_HOST_CHECK_RETURN, hostCheckReturnDestination.name());
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (menuOpen || menuOverlay != null) {
            dismissMenu(true);
            return;
        }
        if (stopListeningDialog != null && stopListeningDialog.isShowing()) {
            stopListeningDialog.dismiss();
            return;
        }
        SetupFlow.Snapshot snapshot = flow == null ? null : flow.snapshot();
        if (snapshot != null) {
            switch (snapshot.stage()) {
                case RESULT:
                    dismissResultToOrigin();
                    return;
                case CONSENT:
                    flow.cancelConsent();
                    return;
                case UNINSTALL_CHOICE:
                    flow.cancelUninstall();
                    return;
                case RUNNING:
                    confirmStopListening();
                    return;
                case HOME:
                    if (destination == Destination.HELP
                            && helpReturnDestination != null) {
                        Destination origin = helpReturnDestination;
                        helpReturnDestination = null;
                        selectDestination(origin);
                        return;
                    }
                    if (destination == Destination.HOST_CHECK
                            && hostCheckReturnDestination != null) {
                        Destination origin = hostCheckReturnDestination;
                        hostCheckReturnDestination = null;
                        selectDestination(origin);
                        return;
                    }
                    if (destination != Destination.OVERVIEW) {
                        selectDestination(Destination.OVERVIEW);
                        return;
                    }
                    break;
                default:
                    break;
            }
        }
        super.onBackPressed();
    }

    @Override
    @SuppressWarnings("deprecation")
    public Object onRetainNonConfigurationInstance() {
        return flow == null ? null : new Retained(flow, agent, output);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
            int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_RUN_COMMAND && flow != null) {
            flow.refreshPreflight();
        }
    }

    /**
     * Holds a page rebuild while a touch is down, then applies it.
     *
     * <p>Every state change rebuilds the whole page, and a background check can
     * land between a tap's down and up. The rebuild would remove the pressed
     * view, so the up reaches nothing and the user's tap is silently lost. The
     * flag lets {@link #render} defer such a rebuild until the gesture ends.
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            touchInProgress = true;
        }
        boolean handled = super.dispatchTouchEvent(event);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            touchInProgress = false;
            applyPendingRender();
        }
        return handled;
    }

    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(theme.background());
        window.setNavigationBarColor(theme.background());
        boolean lightBars = !theme.dark();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller =
                    window.getDecorView().getWindowInsetsController();
            if (controller != null) {
                int lightAppearance = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(lightBars ? lightAppearance : 0,
                        lightAppearance);
                return;
            }
        }
        int flags = window.getDecorView().getSystemUiVisibility();
        if (lightBars) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        } else {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        window.getDecorView().setSystemUiVisibility(flags);
    }

    private final SetupFlow.Listener listener = new SetupFlow.Listener() {
        @Override
        public void onStateChanged(SetupFlow.Snapshot snapshot) {
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    render(snapshot);
                }
            });
        }

        @Override
        public void onCommandOutput(Command command, String chunk) {
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                output.append(chunk);
                if (terminal != null) {
                    terminal.feed(TerminalText.forTerminal(chunk));
                }
            });
        }
    };

    private void render(SetupFlow.Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        if (touchInProgress) {
            renderPending = true;
            return;
        }
        renderPending = false;
        if (stopListeningDialog != null
                && snapshot.stage() != SetupFlow.Stage.RUNNING) {
            stopListeningDialog.dismiss();
            stopListeningDialog = null;
        }
        if (previousStage == SetupFlow.Stage.HOME) {
            rememberHomeScroll();
        }
        if (snapshot.stage() == SetupFlow.Stage.RUNNING
                && previousStage != SetupFlow.Stage.RUNNING) {
            output.setLength(0);
        }
        previousStage = snapshot.stage();
        terminal = null;

        switch (snapshot.stage()) {
            case HOME:
                buildHome(snapshot);
                break;
            case CONSENT:
                buildConsent(snapshot);
                break;
            case RUNNING:
                buildRun(snapshot);
                break;
            case RESULT:
                buildResult(snapshot);
                break;
            case UNINSTALL_CHOICE:
                buildUninstall(snapshot);
                break;
            case CLOSED:
                buildMessage(getString(R.string.setup_closed));
                break;
            case IDLE:
            default:
                buildMessage(getString(R.string.setup_idle));
                break;
        }
    }

    /**
     * Renders the newest state after the gesture that deferred it ended.
     *
     * <p>Posted rather than run inside the touch dispatch, so the rebuild starts
     * after the gesture has fully unwound. The snapshot is read at that point,
     * not the one that was deferred: the tap that just ended may itself have
     * moved the flow to another stage.
     */
    private void applyPendingRender() {
        if (!renderPending) {
            return;
        }
        getWindow().getDecorView().post(() -> {
            if (!renderPending || flow == null || isFinishing() || isDestroyed()) {
                return;
            }
            renderPending = false;
            render(flow.snapshot());
        });
    }

    // --- screens --------------------------------------------------------------

    private void buildHome(SetupFlow.Snapshot snapshot) {
        if (destination == Destination.TOOLS && !diagnosticsAvailable()) {
            destination = Destination.OVERVIEW;
        }
        if (homeRoot == null) {
            LinearLayout root = new LinearLayout(this);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(theme.background());
            root.setFitsSystemWindows(true);
            root.setId(R.id.setup_root);

            root.addView(buildTopBar(), new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            View divider = new View(this);
            divider.setBackgroundColor(theme.border());
            root.addView(divider, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

            homeContent = new FrameLayout(this);
            homeContent.setId(R.id.setup_content);
            root.addView(homeContent, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
            homeRoot = root;
            setContentView(homeRoot);
        } else if (homeRoot.getParent() == null) {
            // A flow stage replaced the HOME shell; reattach it instead of
            // rebuilding the top bar and scroll container.
            setContentView(homeRoot);
        }
        renderDestination(snapshot);
    }

    /**
     * The hamburger used by the home top bar and the result page.
     *
     * <p>Every navigation surface must use the same id and content description,
     * so a screen reader and the instrumentation suite see one menu button.
     */
    private Button menuButton() {
        Button menu = new Button(this);
        menu.setId(R.id.setup_menu);
        menu.setText(R.string.setup_menu_symbol);
        menu.setContentDescription(getString(R.string.setup_menu_open));
        menu.setAllCaps(false);
        menu.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        menu.setTextColor(theme.text());
        menu.setGravity(Gravity.CENTER);
        menu.setPadding(0, 0, 0, 0);
        menu.setMinWidth(dp(48));
        menu.setMinimumWidth(dp(48));
        menu.setMinHeight(dp(48));
        menu.setMinimumHeight(dp(48));
        menu.setBackgroundColor(Color.TRANSPARENT);
        menu.setOnClickListener(v -> showMenu(v));
        return menu;
    }

    private LinearLayout buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(4), dp(16), dp(4));
        bar.setBackgroundColor(theme.surface());

        bar.addView(menuButton(), new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(32), dp(32));
        iconParams.leftMargin = dp(4);
        bar.addView(appIcon(), iconParams);

        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView app = text(appLabel(), 12, theme.muted(), false);
        names.addView(app);
        pageTitle = text(destinationLabel(destination), 20, theme.text(), true);
        pageTitle.setId(R.id.setup_page_title);
        names.addView(pageTitle);
        LinearLayout.LayoutParams namesParams = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        namesParams.leftMargin = dp(8);
        bar.addView(names, namesParams);
        return bar;
    }

    private void renderDestination(SetupFlow.Snapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        if (destination == Destination.TOOLS && !diagnosticsAvailable()) {
            destination = Destination.OVERVIEW;
        }
        if (pageTitle != null) {
            pageTitle.setText(destinationLabel(destination));
        }
        if (homeContent == null) {
            buildHome(snapshot);
            return;
        }
        hostActionsForRender = readHostActions();
        hostChecksForRender = readHostChecks();

        ScrollView scroll = homeScroll;
        if (scroll == null) {
            scroll = new ScrollView(this);
            scroll.setId(R.id.setup_scroll);
            scroll.setBackgroundColor(theme.background());
            scroll.setFillViewport(true);
            homeScroll = scroll;
        }
        Integer remembered = destinationScroll.get(destination);
        // A Learn more navigation reveals one row itself; do not let an old
        // Help offset fight that scroll.
        boolean revealHelpRow = destination == Destination.HELP && pendingHelpTopic != null;
        int restoreY = revealHelpRow || remembered == null ? 0 : remembered;
        if (revealHelpRow) {
            destinationScroll.put(Destination.HELP, 0);
        }
        int focusId = destination == homeScrollDestination
                ? focusedHomeViewId() : View.NO_ID;

        if (scroll.getParent() != homeContent) {
            if (scroll.getParent() instanceof ViewGroup) {
                ((ViewGroup) scroll.getParent()).removeView(scroll);
            }
            homeContent.addView(scroll, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
        }

        scroll.removeAllViews();
        ContentColumn column = new ContentColumn(this);
        column.setId(R.id.setup_content_column);
        column.setPadding(dp(20), dp(16), dp(20), dp(24));
        ScrollView.LayoutParams columnParams = new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT);
        columnParams.gravity = Gravity.CENTER_HORIZONTAL;
        scroll.addView(column, columnParams);

        switch (destination) {
            case SETUP:
                buildSetupPage(column, snapshot);
                break;
            case READINESS_DETAILS:
                buildReadinessDetails(column, snapshot);
                break;
            case STATUS_DETAILS:
                buildStatusDetails(column, snapshot);
                break;
            case PIPELINE:
                buildPipelinePage(column, snapshot);
                break;
            case HOST_CHECK:
                buildHostCheckPage(column);
                break;
            case TOOLS:
                buildToolsPage(column, snapshot);
                break;
            case HELP:
                buildHelpPage(column);
                break;
            case ABOUT:
                buildAboutPage(column);
                break;
            case OVERVIEW:
            default:
                buildOverviewPage(column, snapshot);
                break;
        }
        homeScrollDestination = destination;
        restoreHomeScroll(scroll, column, restoreY);
        restoreHomeFocus(scroll, focusId, destination);
    }

    /**
     * Saves the live HOME offset for the page currently in the scroll view.
     *
     * <p>Called before the page is rebuilt and before flow stages replace the
     * HOME shell, so a check result and the preflight refresh that follows it
     * return to the offset the user left.
     */
    private void rememberHomeScroll() {
        if (homeScroll == null || homeScrollDestination == null) {
            return;
        }
        // A rebuild replaces the column before the new one is laid out. The
        // ScrollView briefly reports 0 then, which must not overwrite the
        // offset that rebuild is about to restore.
        if (homeScroll.getChildCount() == 0 || homeScroll.getChildAt(0).getHeight() == 0) {
            return;
        }
        destinationScroll.put(homeScrollDestination, homeScroll.getScrollY());
    }

    /**
     * Restores a page offset after the new column has been laid out.
     *
     * <p>The immediate {@code scrollTo} keeps the first draw at the restored
     * offset instead of flashing the top; the layout listener clamps it when
     * the refreshed page is shorter than the remembered one.
     */
    private void restoreHomeScroll(final ScrollView scroll, final View content, int offset) {
        final int target = Math.max(0, offset);
        final Destination built = destination;
        scroll.scrollTo(0, target);
        if (target == 0) {
            return;
        }
        content.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View view, int left, int top, int right, int bottom,
                    int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if (right - left <= 0 || bottom - top <= 0) {
                    return;
                }
                view.removeOnLayoutChangeListener(this);
                if (scroll != homeScroll || homeScrollDestination != built) {
                    return;
                }
                int max = Math.max(0, content.getHeight() - scroll.getHeight());
                int clamped = Math.min(target, max);
                scroll.scrollTo(0, clamped);
                destinationScroll.put(built, clamped);
            }
        });
    }

    /**
     * Returns focus to the action the user was on, when it is still on screen.
     *
     * <p>Focus is only captured for the same destination and only when the
     * focused view was visible, so restoring it cannot scroll a different page
     * away from its remembered offset.
     */
    private void restoreHomeFocus(final ScrollView scroll, int focusId,
            final Destination built) {
        if (focusId == View.NO_ID) {
            return;
        }
        scroll.post(() -> {
            if (isFinishing() || isDestroyed() || scroll != homeScroll
                    || homeScrollDestination != built) {
                return;
            }
            View focus = scroll.findViewById(focusId);
            if (focus == null || !focus.isFocusable()) {
                return;
            }
            Rect bounds = new Rect();
            focus.getDrawingRect(bounds);
            scroll.offsetDescendantRectToMyCoords(focus, bounds);
            if (bounds.bottom < 0 || bounds.top > scroll.getHeight()) {
                return;
            }
            focus.requestFocus();
        });
    }

    private int focusedHomeViewId() {
        View focus = getCurrentFocus();
        if (focus == null || homeScroll == null || focus.getId() == View.NO_ID) {
            return View.NO_ID;
        }
        View current = focus;
        while (current != null && current != homeScroll) {
            if (!(current.getParent() instanceof View)) {
                return View.NO_ID;
            }
            current = (View) current.getParent();
        }
        if (current == null) {
            return View.NO_ID;
        }
        Rect bounds = new Rect();
        focus.getDrawingRect(bounds);
        homeScroll.offsetDescendantRectToMyCoords(focus, bounds);
        if (bounds.bottom < 0 || bounds.top > homeScroll.getHeight()) {
            return View.NO_ID;
        }
        return focus.getId();
    }

    private void buildOverviewPage(LinearLayout column, SetupFlow.Snapshot snapshot) {
        addBody(column, getString(R.string.setup_tagline, agent.displayName()));

        TermuxPreflight.Report report = snapshot.preflight();
        LinearLayout readiness = card();
        readiness.setId(R.id.setup_readiness);
        addStateTitle(readiness, getString(R.string.setup_preflight_title),
                readinessMark(report), readinessColor(report), readinessStateText(report),
                R.id.setup_info_readiness, SetupHelp.HOW_READINESS_IS_CHECKED);
        // The hint earns its line only when something needs attention.
        if (report == null || !report.canRunCommands()) {
            addMuted(readiness, readinessDetail(report));
        }
        addHostCheckRows(readiness, true);
        readiness.setOnClickListener(v -> selectDestination(Destination.READINESS_DETAILS));
        column.addView(readiness);

        addHostCheckCards(column);
        addStatusCard(column, snapshot, true);
        addPipelineCard(column, snapshot);

        boolean canRun = report != null && report.canRunCommands();
        boolean installed = snapshot.status() != null && snapshot.status().installed();
        addSectionTitle(column, getString(R.string.setup_help_group_setup),
                R.id.setup_actions_title, R.id.setup_info_actions, SetupHelp.PRIMARY_ACTION);
        if (!installed) {
            Button install = actionButton(R.id.setup_install,
                    getString(R.string.setup_install, agent.displayName()),
                    true, flow::requestInstall);
            install.setEnabled(canRun);
            addAction(column, install);
        } else if (snapshot.openAvailable()) {
            Button open = actionButton(R.id.setup_open,
                    getString(R.string.setup_open, agent.displayName()),
                    true, flow::open);
            open.setEnabled(canRun);
            addAction(column, open);
            Button reinstall = actionButton(R.id.setup_install,
                    getString(R.string.setup_reinstall, agent.displayName()),
                    false, flow::requestInstall);
            reinstall.setEnabled(canRun);
            addAction(column, reinstall);
        } else {
            Button reinstall = actionButton(R.id.setup_install,
                    getString(R.string.setup_reinstall, agent.displayName()),
                    true, flow::requestInstall);
            reinstall.setEnabled(canRun);
            addAction(column, reinstall);
        }

        // The host-action API (#24) inserts app shortcuts into this container.
        LinearLayout hostActions = new LinearLayout(this);
        hostActions.setId(R.id.setup_host_actions);
        hostActions.setOrientation(LinearLayout.VERTICAL);
        addHostActionButtons(hostActions);
        column.addView(hostActions, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        Button details = actionButton(R.id.setup_nav_setup,
                getString(R.string.setup_setup_details), false,
                () -> selectDestination(Destination.SETUP));
        addAction(column, details);
    }

    private List<SetupHostAction> readHostActions() {
        List<SetupHostAction> declared = hostActions();
        if (declared == null || declared.isEmpty()) {
            return Collections.emptyList();
        }
        List<SetupHostAction> unique = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (SetupHostAction action : declared) {
            if (action == null || !ids.add(action.id())) {
                continue;
            }
            unique.add(action);
        }
        return unique.isEmpty()
                ? Collections.emptyList()
                : Collections.unmodifiableList(unique);
    }

    private void addHostActionButtons(LinearLayout parent) {
        SetupStatus status = flow == null ? null : flow.snapshot().status();
        for (SetupHostAction action : hostActionsForRender) {
            Button button = actionButton(0, action.label(), false, () -> {
                SetupStatus current = flow == null ? null : flow.snapshot().status();
                if (action.isEnabled(current)) {
                    action.action().run();
                }
            });
            button.setContentDescription(hostActionContentDescription(action));
            setActionEnabled(button, action.isEnabled(status));
            addAction(parent, button);
        }
    }

    private static String hostActionContentDescription(SetupHostAction action) {
        return action.description() == null ? action.label() : action.description();
    }

    private void buildSetupPage(LinearLayout column, SetupFlow.Snapshot snapshot) {
        TermuxPreflight.Report report = snapshot.preflight();
        LinearLayout preflight = card();
        preflight.setId(R.id.setup_preflight);
        addStateTitle(preflight, getString(R.string.setup_preflight_title),
                readinessMark(report), readinessColor(report), readinessStateText(report),
                R.id.setup_info_readiness, SetupHelp.HOW_READINESS_IS_CHECKED);
        if (report == null) {
            addMuted(preflight, getString(R.string.setup_status_not_checked));
        } else {
            for (TermuxPreflight.Result result : report.results()) {
                addCheckRow(preflight, result);
            }
            if (!report.canRunCommands()) {
                addMuted(preflight, getString(R.string.setup_cannot_run));
            }
        }
        addHostCheckRows(preflight, false);
        column.addView(preflight);

        addHostCheckCards(column);
        addFixTermuxGroup(column, report);
        addStatusCard(column, snapshot, false);

        if (snapshot.message() != null && !snapshot.message().trim().isEmpty()) {
            column.addView(messageCard(snapshot.message()));
        }

        boolean canRun = report != null && report.canRunCommands();
        boolean installed = snapshot.status() != null && snapshot.status().installed();
        addSectionTitle(column, getString(R.string.setup_help_group_setup),
                R.id.setup_actions_title, R.id.setup_info_actions, SetupHelp.PRIMARY_ACTION);

        Button install = actionButton(R.id.setup_install,
                getString(installed ? R.string.setup_reinstall : R.string.setup_install,
                        agent.displayName()),
                true, flow::requestInstall);
        install.setEnabled(canRun);
        addAction(column, install);

        Button check = actionButton(R.id.setup_check, getString(R.string.setup_check),
                false, this::startCheck);
        check.setEnabled(canRun);
        addAction(column, check);

        if (snapshot.uninstallAvailable()) {
            Button uninstall = actionButton(R.id.setup_uninstall,
                    getString(R.string.setup_uninstall), false, flow::requestUninstall);
            uninstall.setEnabled(canRun);
            addAction(column, uninstall);
        }

        Button refresh = actionButton(R.id.setup_refresh, getString(R.string.setup_refresh),
                false, flow::refreshPreflight);
        addAction(column, refresh);
    }

    /**
     * The compact pipeline gateway on Overview: the overall state, and a tap
     * that opens the step list. The details live on the page, in the same shape
     * as the readiness and agent-status cards.
     */
    private void addPipelineCard(LinearLayout column, SetupFlow.Snapshot snapshot) {
        SetupPipeline pipeline = SetupPipeline.from(snapshot.preflight(),
                snapshot.status(), snapshot.commandRuns());
        SetupPipeline.State overall = pipeline.overall();
        LinearLayout tile = card();
        tile.setId(R.id.setup_pipeline);
        addStateTitle(tile, getString(R.string.setup_page_status),
                pipelineMark(overall), pipelineColor(overall),
                pipelineStateLabel(overall), 0, null);
        tile.setFocusable(true);
        tile.setContentDescription(getString(
                R.string.setup_pipeline_card_description, pipelineStateLabel(overall)));
        tile.setOnClickListener(v -> selectDestination(Destination.PIPELINE));
        column.addView(tile);
    }

    /**
     * The setup status page: the overall run and one row per step, in the order
     * a CI run lists its jobs.
     *
     * <p>The rows are read-only facts from the preflight report, the parsed
     * status and this flow's command attempts. A step that ran shows its
     * duration; a step that has not run stays pending instead of guessing.
     */
    private void buildPipelinePage(LinearLayout column, SetupFlow.Snapshot snapshot) {
        addBody(column, getString(R.string.setup_pipeline_intro));
        SetupPipeline pipeline = SetupPipeline.from(snapshot.preflight(),
                snapshot.status(), snapshot.commandRuns());

        SetupPipeline.State overall = pipeline.overall();
        LinearLayout summary = card();
        summary.setId(R.id.setup_pipeline_summary);
        addStateTitle(summary, getString(R.string.setup_pipeline_summary_title),
                pipelineMark(overall), pipelineColor(overall),
                pipelineStateLabel(overall), 0, null);
        addMuted(summary, pipelineSummary(overall));
        if (pipeline.durationMillis() > 0L) {
            addMuted(summary, getString(R.string.setup_pipeline_total_duration,
                    pipelineDuration(pipeline.durationMillis())));
        }
        column.addView(summary);

        LinearLayout steps = card();
        steps.setId(R.id.setup_pipeline_steps);
        addSectionTitle(steps, getString(R.string.setup_pipeline_steps_title));
        List<SetupPipeline.Step> list = pipeline.steps();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                View divider = new View(this);
                divider.setBackgroundColor(theme.border());
                steps.addView(divider, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
            }
            addPipelineStep(steps, list.get(i));
        }
        column.addView(steps);
    }

    /**
     * One pipeline row: a state mark, the step label and state, its detail and
     * the duration of the command that ran it.
     *
     * <p>The row is one accessibility node, so TalkBack reads "Install: Failed"
     * once instead of walking the mark, the label and the state separately.
     */
    private void addPipelineStep(LinearLayout parent, SetupPipeline.Step step) {
        String label = pipelineStepLabel(step.id());
        String stateText = pipelineStateLabel(step.state());
        int stateColor = pipelineColor(step.state());

        LinearLayout row = new LinearLayout(this);
        row.setId(R.id.setup_pipeline_step);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setFocusable(true);
        row.setMinimumHeight(dp(48));
        row.setPadding(0, dp(8), 0, dp(8));
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        row.setContentDescription(getString(
                R.string.setup_pipeline_step_description, label, stateText));

        TextView mark = text(pipelineMark(step.state()), 16, stateColor, true);
        mark.setGravity(Gravity.CENTER);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(mark, new LinearLayout.LayoutParams(dp(28), dp(24)));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(label, 15, theme.text(), true);
        title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        body.addView(title);
        TextView state = text(stateText, 12, stateColor, true);
        state.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        body.addView(state);
        if (!isBlank(step.detail())) {
            TextView detail = text(step.detail(), 13, theme.muted(), false);
            detail.setPadding(0, dp(2), 0, 0);
            detail.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            body.addView(detail);
        }
        row.addView(body, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        if (step.durationMillis() >= 0L) {
            TextView duration = text(pipelineDuration(step.durationMillis()), 12,
                    theme.muted(), false);
            duration.setGravity(Gravity.END);
            duration.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            params.leftMargin = dp(8);
            row.addView(duration, params);
        }
        parent.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private String pipelineStepLabel(String id) {
        if (SetupPipeline.STEP_INSTALL.equals(id)) {
            return getString(R.string.setup_pipeline_step_install, agent.displayName());
        }
        if (SetupPipeline.STEP_VERIFY.equals(id)) {
            return getString(R.string.setup_pipeline_step_verify, agent.displayName());
        }
        if (SetupPipeline.STEP_PERMISSION.equals(id)) {
            return getString(R.string.setup_pipeline_step_permission);
        }
        if (SetupPipeline.STEP_ALLOW_EXTERNAL_APPS.equals(id)) {
            return getString(R.string.setup_pipeline_step_external);
        }
        return getString(R.string.setup_pipeline_step_termux);
    }

    private String pipelineMark(SetupPipeline.State state) {
        switch (state) {
            case SUCCESS:
                return "\u2713";
            case FAILURE:
                return "\u2717";
            case RUNNING:
                return "\u2026";
            case INTERRUPTED:
                return "!";
            case PENDING:
                return "\u25cb";
            case UNKNOWN:
            default:
                return "?";
        }
    }

    private int pipelineColor(SetupPipeline.State state) {
        switch (state) {
            case SUCCESS:
                return theme.ok();
            case FAILURE:
                return theme.error();
            case RUNNING:
                return theme.accent();
            case INTERRUPTED:
            case UNKNOWN:
                return theme.warning();
            case PENDING:
            default:
                return theme.muted();
        }
    }

    private String pipelineStateLabel(SetupPipeline.State state) {
        switch (state) {
            case SUCCESS:
                return getString(R.string.setup_pipeline_state_success);
            case FAILURE:
                return getString(R.string.setup_pipeline_state_failure);
            case RUNNING:
                return getString(R.string.setup_pipeline_state_running);
            case INTERRUPTED:
                return getString(R.string.setup_pipeline_state_interrupted);
            case PENDING:
                return getString(R.string.setup_pipeline_state_pending);
            case UNKNOWN:
            default:
                return getString(R.string.setup_pipeline_state_unknown);
        }
    }

    private String pipelineSummary(SetupPipeline.State state) {
        switch (state) {
            case SUCCESS:
                return getString(R.string.setup_pipeline_summary_success);
            case FAILURE:
                return getString(R.string.setup_pipeline_summary_failure);
            case RUNNING:
                return getString(R.string.setup_pipeline_summary_running);
            case INTERRUPTED:
                return getString(R.string.setup_pipeline_summary_interrupted);
            case PENDING:
                return getString(R.string.setup_pipeline_summary_pending);
            case UNKNOWN:
            default:
                return getString(R.string.setup_pipeline_summary_unknown);
        }
    }

    private String pipelineDuration(long millis) {
        long seconds = Math.max(1L, Math.round(millis / 1000.0));
        if (seconds < 60L) {
            return getString(R.string.setup_pipeline_duration_seconds, seconds);
        }
        return getString(R.string.setup_pipeline_duration_minutes,
                seconds / 60L, seconds % 60L);
    }

    /**
     * The one remediation group for a Termux readiness problem.
     *
     * <p>Only one of the cases can apply: a missing Termux is installed first,
     * otherwise a missing RUN_COMMAND permission gets the grant and settings
     * actions. The group has one info control; the individual buttons keep
     * their visible labels and no longer repeat the icon.
     */
    private void addFixTermuxGroup(LinearLayout column, TermuxPreflight.Report report) {
        if (report == null) {
            return;
        }
        SetupHelp topic;
        if (!report.isTermuxInstalled()) {
            topic = SetupHelp.INSTALL_TERMUX;
        } else if (permissionMissing(report)) {
            topic = SetupHelp.GRANT_TERMUX_PERMISSION;
        } else {
            return;
        }
        addSectionTitle(column, getString(R.string.setup_fix_termux_title),
                R.id.setup_fix_termux_title, R.id.setup_info_fix_termux, topic);
        if (!report.isTermuxInstalled()) {
            Button getTermux = actionButton(R.id.setup_install_termux,
                    getString(R.string.setup_install_termux), false, this::openTermuxPage);
            addAction(column, getTermux);
        } else {
            addPermissionActions(column);
        }
    }

    private boolean permissionMissing(TermuxPreflight.Report report) {
        for (TermuxPreflight.Result result : report.results()) {
            if (result.check() == TermuxPreflight.Check.RUN_COMMAND_PERMISSION) {
                return result.state() != TermuxPreflight.State.OK;
            }
        }
        return false;
    }

    private void buildToolsPage(LinearLayout column, SetupFlow.Snapshot snapshot) {
        addBody(column, getString(R.string.setup_tools_explanation));
        Button diagnostics = actionButton(R.id.setup_diagnostics,
                getString(R.string.setup_diagnostics), false,
                () -> showDiagnostics(snapshot));
        addActionWithInfo(column, diagnostics, R.id.setup_info_diagnostics,
                SetupHelp.DIAGNOSTICS);
    }

    private void buildHelpPage(LinearLayout column) {
        addBody(column, getString(R.string.setup_help_intro));
        expandedHelp = null;
        expandedHelpHeader = null;
        expandedHelpBody = null;
        expandedHelpChevron = null;
        for (SetupHelp.Group group : SetupHelp.Group.values()) {
            addHelpGroupTitle(column, group);
            LinearLayout card = helpCard();
            List<SetupHelp> topics = SetupHelp.forGroup(group);
            for (int i = 0; i < topics.size(); i++) {
                if (i > 0) {
                    card.addView(helpDivider(), new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            Math.max(1, dp(1))));
                }
                addHelpRow(card, topics.get(i));
            }
            column.addView(card);
        }
        if (pendingHelpTopic != null) {
            final int rowId = pendingHelpTopic.rowId();
            pendingHelpTopic = null;
            if (homeScroll != null) {
                homeScroll.post(() -> revealHelpRow(rowId));
            }
        }
    }

    /**
     * Scrolls one Help row to the top of the page after a dialog link.
     *
     * <p>The row is expanded before layout, so this only has to move the
     * scroll container. It also moves input focus to the row, which makes a
     * screen reader announce the explanation the user asked for.
     */
    private void revealHelpRow(int rowId) {
        if (homeScroll == null || destination != Destination.HELP) {
            return;
        }
        View row = homeScroll.findViewById(rowId);
        if (row == null) {
            return;
        }
        Rect bounds = new Rect();
        row.getDrawingRect(bounds);
        homeScroll.offsetDescendantRectToMyCoords(row, bounds);
        int target = homeScroll.getScrollY() + bounds.top - dp(12);
        homeScroll.scrollTo(0, Math.max(0, target));
        row.requestFocus();
    }

    private void buildAboutPage(LinearLayout column) {
        addBody(column, getString(R.string.setup_about_intro, agent.displayName()));

        PackageInfo info = packageInfo();

        LinearLayout app = card();
        addSectionTitle(app, getString(R.string.setup_about_app_section));
        addField(app, R.id.setup_about_app,
                getString(R.string.setup_about_app_name_label), appLabel());
        addField(app, R.id.setup_about_package,
                getString(R.string.setup_about_package_label), getPackageName());
        addAboutVersionField(app, SetupVersionText.appVersionWithBuild(
                versionName(info), versionCode(info)));
        column.addView(app);

        LinearLayout framework = card();
        addSectionTitle(framework, getString(R.string.setup_about_framework_section));
        addField(framework, R.id.setup_about_framework,
                getString(R.string.setup_about_framework_label), frameworkVersion());
        addField(framework, R.id.setup_about_license,
                getString(R.string.setup_about_license_label), SetupVersionText.LICENSE);
        addAboutSourceField(framework);
        column.addView(framework);

        LinearLayout recipe = card();
        addSectionTitle(recipe, getString(R.string.setup_about_recipe_section));
        addField(recipe, R.id.setup_about_recipe,
                getString(R.string.setup_about_agent_label), agent.displayName());
        addField(recipe, R.id.setup_about_capabilities,
                getString(R.string.setup_about_capabilities_label), aboutCapabilitiesText());
        column.addView(recipe);
    }

    /**
     * The App version row with the compact copy action beside its value.
     *
     * <p>The action keeps a 48dp touch target in the same row as the version,
     * so it no longer reads as the page's primary button. Its content
     * description is the visible action name for a screen reader.
     *
     * @param parent the App card
     * @param value the formatted app version
     */
    private void addAboutVersionField(LinearLayout parent, String value) {
        TextView labelView = text(getString(R.string.setup_about_version_label), 12,
                theme.muted(), true);
        labelView.setAllCaps(true);
        labelView.setPadding(0, dp(8), 0, 0);
        LinearLayout labelRow = new LinearLayout(this);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER_VERTICAL);
        labelRow.addView(labelView, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        labelRow.addView(infoButton(R.id.setup_info_about_version, SetupHelp.BUG_REPORT),
                new LinearLayout.LayoutParams(dp(48), dp(48)));
        parent.addView(labelRow);

        LinearLayout row = new LinearLayout(this);
        row.setId(R.id.setup_about_version_block);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView valueView = text(value, 15, theme.text(), false);
        valueView.setId(R.id.setup_about_version);
        valueView.setTextIsSelectable(true);
        valueView.setPadding(0, dp(2), dp(8), 0);
        row.addView(valueView, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        ImageButton copy = new ImageButton(this);
        copy.setId(R.id.setup_about_copy);
        copy.setImageResource(R.drawable.ic_copy);
        copy.setColorFilter(theme.accent());
        copy.setContentDescription(getString(R.string.setup_about_copy));
        copy.setBackground(shape(theme.background(), theme.border(), dp(10)));
        copy.setScaleType(ImageView.ScaleType.CENTER);
        copy.setPadding(dp(12), dp(12), dp(12), dp(12));
        copy.setMinimumWidth(dp(48));
        copy.setMinimumHeight(dp(48));
        copy.setOnClickListener(v -> copySupportInfo());
        row.addView(copy, new LinearLayout.LayoutParams(dp(48), dp(48)));
        parent.addView(row);
    }

    /**
     * A friendly source link with the full URL as secondary, selectable text.
     *
     * <p>The link is a plain clickable TextView so it keeps a normal 48dp touch
     * target; it is not selectable, because selection would swallow the tap.
     *
     * @param parent the Framework card
     */
    private void addAboutSourceField(LinearLayout parent) {
        TextView labelView = text(getString(R.string.setup_about_source_label), 12,
                theme.muted(), true);
        labelView.setAllCaps(true);
        labelView.setPadding(0, dp(8), 0, 0);
        parent.addView(labelView);

        TextView link = text(getString(R.string.setup_about_source_link), 15,
                theme.accent(), false);
        link.setId(R.id.setup_about_source);
        link.setPaintFlags(link.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        link.setTextIsSelectable(false);
        link.setFocusable(true);
        link.setClickable(true);
        link.setGravity(Gravity.CENTER_VERTICAL);
        link.setMinHeight(dp(48));
        link.setContentDescription(getString(R.string.setup_about_source_description));
        link.setOnClickListener(v -> openFrameworkSource());
        parent.addView(link);

        TextView url = text(SetupVersionText.SOURCE_URL, 12, theme.muted(), false);
        url.setId(R.id.setup_about_source_url);
        url.setTextIsSelectable(true);
        url.setPadding(0, dp(2), 0, dp(4));
        parent.addView(url);
    }

    private TextView addField(LinearLayout parent, int id, String label, String value) {
        TextView labelView = text(label, 12, theme.muted(), true);
        labelView.setAllCaps(true);
        labelView.setPadding(0, dp(8), 0, 0);
        parent.addView(labelView);
        TextView valueView = text(value, 15, theme.text(), false);
        valueView.setId(id);
        valueView.setTextIsSelectable(true);
        valueView.setPadding(0, dp(2), 0, 0);
        parent.addView(valueView);
        return valueView;
    }

    /** Opens the page for one host check. */
    private void selectHostCheck(String id, String label) {
        hostCheckId = id;
        hostCheckTitle = label;
        hostCheckReturnDestination = destination;
        destinationScroll.put(Destination.HOST_CHECK, 0);
        selectDestination(Destination.HOST_CHECK);
    }

    /**
     * One host check's page: its mark and label, its full detail and its
     * actions.
     *
     * <p>The Overview card is only a gateway, so this page is where a check
     * explains itself; a check the host removed between renders falls back to
     * the Overview.
     */
    private void buildHostCheckPage(LinearLayout column) {
        SetupHostCheck check = hostCheckById(hostCheckId);
        if (check == null) {
            SetupFlow.Snapshot snapshot = flow == null ? null : flow.snapshot();
            if (snapshot != null) {
                destination = Destination.OVERVIEW;
                buildOverviewPage(column, snapshot);
            }
            return;
        }
        LinearLayout tile = card();
        addStateTitle(tile, check.label(), hostMark(check.state()),
                hostStateColor(check.state()), hostStateLabel(check.state()), 0, null);
        if (!isBlank(check.detail())) {
            addMuted(tile, check.detail());
        }
        addHostCheckActions(tile, check);
        column.addView(tile);
    }

    private SetupHostCheck hostCheckById(String id) {
        if (id == null) {
            return null;
        }
        for (SetupHostCheck check : hostChecksForRender) {
            if (id.equals(check.id())) {
                return check;
            }
        }
        return null;
    }

    private void selectDestination(Destination target) {
        if (target == Destination.TOOLS && !diagnosticsAvailable()) {
            target = Destination.OVERVIEW;
        }
        if (target != Destination.HELP) {
            // Leaving Help, or choosing another page anywhere, ends the
            // dialog-origin link. A Learn more call sets the fields first and
            // then selects HELP, so this does not clear that request.
            helpReturnDestination = null;
            pendingHelpTopic = null;
        }
        if (target != Destination.HOST_CHECK) {
            // A host check sets its return destination just before selecting
            // its page; leaving that page by any other route ends the link.
            hostCheckReturnDestination = null;
        }
        if (flow != null && homeContent != null
                && flow.snapshot().stage() == SetupFlow.Stage.HOME) {
            rememberHomeScroll();
        }
        destination = target;
        if (flow == null) {
            return;
        }
        if (flow.snapshot().stage() == SetupFlow.Stage.RESULT) {
            // The menu works on the result page too: leave the result first,
            // then let the emitted HOME state build the chosen destination.
            if (flow.dismissResult()) {
                flow.refreshPreflight();
            }
            return;
        }
        if (flow.snapshot().stage() == SetupFlow.Stage.HOME && homeContent != null) {
            renderDestination(flow.snapshot());
        }
    }

    /**
     * Returns a dialog builder that follows the resolved palette.
     *
     * <p>The pages can be dark while the host activity keeps a light theme, so
     * a platform dialog would otherwise open as a white sheet in the night
     * palette. The night palette uses the dark platform dialog theme; day keeps
     * the host builder so the host's own dialog styling is unchanged.
     */
    private AlertDialog.Builder dialogBuilder() {
        return theme.dark()
                ? new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                : new AlertDialog.Builder(this);
    }

    private void showHelp(SetupHelp topic) {
        dismissMenu(false);
        if (topic == null || agent == null) {
            return;
        }
        dialogBuilder()
                .setTitle(topic.titleRes())
                .setMessage(getString(topic.bodyRes(), agent.displayName()))
                .setPositiveButton(R.string.setup_help_learn_more,
                        (dialog, which) -> openHelpTopic(topic))
                .setNegativeButton(R.string.setup_help_close, null)
                .show();
    }

    /**
     * Opens the Help page at one topic and remembers the page to return to.
     *
     * <p>The Help build expands the row and scrolls it into view. Back on Help
     * uses {@link #helpReturnDestination} instead of the usual Overview, so the
     * dialog behaves like a link into the manual and Back returns to the reader.
     */
    private void openHelpTopic(SetupHelp topic) {
        if (topic == null || flow == null
                || flow.snapshot().stage() != SetupFlow.Stage.HOME) {
            return;
        }
        helpReturnDestination = destination;
        pendingHelpTopic = topic;
        selectDestination(Destination.HELP);
    }

    private void showMenu(View anchor) {
        if (menuOpen) {
            dismissMenu(true);
            return;
        }
        if (menuOverlay != null) {
            clearMenuOverlay(menuOverlay);
        }
        if (anchor == null || anchor.getWindowToken() == null) {
            return;
        }

        DisplayMetrics metrics = getResources().getDisplayMetrics();
        View decor = getWindow().getDecorView();
        int windowWidth = decor.getWidth() > 0 ? decor.getWidth() : metrics.widthPixels;
        int windowHeight = decor.getHeight() > 0 ? decor.getHeight() : metrics.heightPixels;
        int width = SetupLayout.menuWidthPx(windowWidth,
                getResources().getConfiguration().smallestScreenWidthDp, metrics.density);
        if (width <= 0) {
            return;
        }
        int topMargin = menuTopMargin(anchor, decor);
        int maxHeight = Math.max(dp(96), windowHeight - topMargin - dp(16));

        LinearLayout content = new LinearLayout(this);
        content.setId(R.id.setup_menu_content);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(8), dp(12), dp(8), dp(8));

        TextView heading = text(getString(R.string.setup_menu_title), 16,
                theme.muted(), true);
        heading.setId(R.id.setup_menu_heading);
        heading.setPadding(dp(20), dp(4), dp(20), dp(12));
        content.addView(heading);

        addMenuRow(content, Destination.OVERVIEW, R.id.setup_menu_overview);
        addMenuRow(content, Destination.SETUP, R.id.setup_menu_setup);
        addMenuRow(content, Destination.PIPELINE, R.id.setup_menu_status);
        if (diagnosticsAvailable()) {
            addMenuRow(content, Destination.TOOLS, R.id.setup_menu_tools);
        }
        addMenuRow(content, Destination.HELP, R.id.setup_menu_help);
        addMenuRow(content, Destination.ABOUT, R.id.setup_menu_about);
        if (!hostActionsForRender.isEmpty()) {
            addHostActionMenuRows(content);
        }

        String versionText = menuVersionText();
        LinearLayout footer = new LinearLayout(this);
        footer.setId(R.id.setup_menu_footer);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(dp(20), dp(10), dp(20), dp(10));
        footer.setMinimumHeight(dp(48));
        footer.setFocusable(true);
        footer.setClickable(true);
        footer.setContentDescription(versionText);
        TextView version = text(versionText, 13, theme.muted(), false);
        version.setLineSpacing(0f, 1.15f);
        footer.addView(version);
        footer.setOnClickListener(v -> {
            dismissMenu(false);
            selectDestination(Destination.ABOUT);
        });
        content.addView(footer);

        content.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int panelHeight = Math.max(dp(48),
                Math.min(content.getMeasuredHeight(), maxHeight));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));

        FrameLayout panel = new FrameLayout(this);
        panel.setId(R.id.setup_menu_drawer);
        panel.setBackground(shape(theme.surface(), theme.border(), dp(16)));
        panel.setClipToOutline(true);
        panel.setElevation(dp(12));
        // Rows and the scroll view keep their own gestures; a tap on the
        // surface padding must not fall through to the dismissible scrim.
        panel.setOnTouchListener((view, event) -> true);
        panel.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        View scrim = new View(this);
        scrim.setId(R.id.setup_menu_scrim);
        scrim.setBackgroundColor(0x66000000);
        scrim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        scrim.setOnClickListener(v -> dismissMenu(true));

        FrameLayout overlay = new FrameLayout(this);
        overlay.setClipChildren(false);
        overlay.setClipToPadding(false);
        overlay.addView(scrim, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams panelParams =
                new FrameLayout.LayoutParams(width, panelHeight);
        panelParams.gravity = Gravity.TOP | Gravity.START;
        panelParams.leftMargin = dp(SetupLayout.MENU_SIDE_MARGIN_DP);
        panelParams.topMargin = topMargin;
        overlay.addView(panel, panelParams);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            overlay.setAccessibilityPaneTitle(getString(R.string.setup_menu_title));
        }

        menuBackgroundView = contentRootView();
        if (menuBackgroundView != null) {
            menuBackgroundAccessibility =
                    menuBackgroundView.getImportantForAccessibility();
            menuBackgroundView.setImportantForAccessibility(
                    View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }

        menuOverlay = overlay;
        menuOpen = true;
        ((ViewGroup) decor).addView(overlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        int duration = menuAnimationDuration(180);
        if (duration > 0) {
            scrim.setAlpha(0f);
            panel.setAlpha(0f);
            panel.setTranslationX(-dp(12));
            scrim.animate().alpha(1f).setDuration(duration).start();
            panel.animate().alpha(1f).translationX(0f).setDuration(duration).start();
        }
    }

    /**
     * The top of the menu surface, just below the app bar.
     *
     * <p>The bar and the decor are both measured in window coordinates, so
     * the result is independent of the stage that supplied the button.
     */
    private int menuTopMargin(View anchor, View decor) {
        View bar = anchor.getParent() instanceof View ? (View) anchor.getParent() : anchor;
        int[] barLocation = new int[2];
        int[] decorLocation = new int[2];
        bar.getLocationInWindow(barLocation);
        decor.getLocationInWindow(decorLocation);
        int barBottom = barLocation[1] - decorLocation[1] + bar.getHeight();
        return Math.max(0, barBottom + dp(4));
    }

    private View contentRootView() {
        ViewGroup content = findViewById(android.R.id.content);
        return content == null || content.getChildCount() == 0
                ? null : content.getChildAt(0);
    }

    /**
     * Closes the menu, optionally with the short slide-out animation.
     *
     * <p>The menu is not a {@code Dialog}, so it does not own a window and
     * Back never leaves the page while it is open. The scrim and the surface
     * animate independently, then the whole overlay is removed.
     */
    private void dismissMenu(boolean animate) {
        if (!menuOpen) {
            if (menuOverlay != null) {
                clearMenuOverlay(menuOverlay);
            }
            return;
        }
        menuOpen = false;
        FrameLayout overlay = menuOverlay;
        if (overlay == null) {
            restoreMenuBackgroundAccessibility();
            return;
        }
        FrameLayout panel = overlay.findViewById(R.id.setup_menu_drawer);
        View scrim = overlay.findViewById(R.id.setup_menu_scrim);
        int duration = animate ? menuAnimationDuration(140) : 0;
        if (duration <= 0 || panel == null) {
            clearMenuOverlay(overlay);
            return;
        }
        if (scrim != null) {
            scrim.animate().alpha(0f).setDuration(duration).start();
        }
        panel.animate().alpha(0f).translationX(-dp(12)).setDuration(duration)
                .withEndAction(() -> {
                    if (menuOverlay == overlay) {
                        clearMenuOverlay(overlay);
                    }
                })
                .start();
    }

    private void clearMenuOverlay(FrameLayout overlay) {
        if (overlay == null || menuOverlay != overlay) {
            return;
        }
        menuOverlay = null;
        ViewGroup parent = (ViewGroup) overlay.getParent();
        if (parent != null) {
            parent.removeView(overlay);
        }
        restoreMenuBackgroundAccessibility();
    }

    private void restoreMenuBackgroundAccessibility() {
        if (menuBackgroundView != null) {
            menuBackgroundView.setImportantForAccessibility(menuBackgroundAccessibility);
            menuBackgroundView = null;
        }
    }

    /**
     * The menu animation duration, or zero when animations are switched off.
     *
     * <p>The system animation scale is honoured explicitly: the emulator suite
     * disables animations, and a user who removes motion should not get a
     * delayed menu close.
     */
    private int menuAnimationDuration(int baseMillis) {
        float scale = Settings.Global.getFloat(getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        if (scale <= 0f) {
            return 0;
        }
        return Math.max(1, Math.round(baseMillis * Math.min(1f, scale)));
    }

    private void addMenuRow(LinearLayout parent, Destination target, int id) {
        // A result screen has no HOME page selected; do not label the
        // destination it was launched from as current there.
        boolean current = destination == target
                && (flow == null || flow.snapshot().stage() == SetupFlow.Stage.HOME);
        String label = destinationLabel(target);
        TextView row = text(current
                ? getString(R.string.setup_menu_current_label, label) : label,
                16, theme.text(), current);
        row.setId(id);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinHeight(dp(48));
        row.setMinimumHeight(dp(48));
        row.setPadding(dp(20), 0, dp(20), 0);
        row.setFocusable(true);
        row.setClickable(true);
        row.setContentDescription(current
                ? getString(R.string.setup_menu_current, label) : label);
        if (current) {
            row.setBackground(shape(theme.background(), theme.border(), dp(10)));
        }
        row.setOnClickListener(v -> {
            dismissMenu(false);
            // An explicit menu choice starts a fresh Help session; Back then
            // follows the normal HOME rule instead of an earlier dialog origin.
            helpReturnDestination = null;
            pendingHelpTopic = null;
            selectDestination(target);
        });
        parent.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private void addHostActionMenuRows(LinearLayout parent) {
        TextView heading = text(getString(R.string.setup_menu_app_actions), 14,
                theme.muted(), true);
        heading.setId(R.id.setup_menu_app_actions);
        heading.setPadding(dp(20), dp(16), dp(20), dp(4));
        parent.addView(heading);
        SetupStatus status = flow == null ? null : flow.snapshot().status();
        for (SetupHostAction action : hostActionsForRender) {
            TextView row = text(action.label(), 16, theme.text(), false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinHeight(dp(48));
            row.setMinimumHeight(dp(48));
            row.setPadding(dp(20), 0, dp(20), 0);
            row.setFocusable(true);
            row.setContentDescription(hostActionContentDescription(action));
            setActionEnabled(row, action.isEnabled(status));
            row.setOnClickListener(v -> {
                SetupStatus current = flow == null ? null : flow.snapshot().status();
                if (!action.isEnabled(current)) {
                    return;
                }
                dismissMenu(false);
                action.action().run();
            });
            parent.addView(row, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
    }

    private ImageButton infoButton(int id, SetupHelp topic) {
        ImageButton button = new ImageButton(this);
        button.setId(id);
        button.setImageResource(R.drawable.ic_info);
        button.setColorFilter(theme.muted());
        button.setContentDescription(getString(topic.contentDescriptionRes()));
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setScaleType(ImageView.ScaleType.CENTER);
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        button.setMinimumWidth(dp(48));
        button.setMinimumHeight(dp(48));
        button.setOnClickListener(v -> showHelp(topic));
        return button;
    }

    private void addHelpGroupTitle(LinearLayout parent, SetupHelp.Group group) {
        TextView view = text(getString(group.titleRes()), 14, theme.muted(), true);
        view.setId(helpGroupId(group));
        view.setAllCaps(true);
        view.setPadding(0, dp(12), 0, dp(6));
        parent.addView(view);
    }

    private LinearLayout helpCard() {
        LinearLayout card = card();
        card.setPadding(0, 0, 0, 0);
        return card;
    }

    private View helpDivider() {
        View divider = new View(this);
        divider.setBackgroundColor(theme.border());
        return divider;
    }

    /**
     * Adds one expandable Help row.
     *
     * <p>The header keeps the stable row id and the whole 48dp line is the
     * disclosure control. The explanation is a sibling below the header, so the
     * text is not part of the clickable node and can be navigated by TalkBack.
     */
    private void addHelpRow(LinearLayout parent, SetupHelp topic) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(this);
        header.setId(topic.rowId());
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(dp(48));
        header.setPaddingRelative(dp(16), dp(4), dp(12), dp(4));
        header.setFocusable(true);
        header.setClickable(true);

        TextView title = text(getString(topic.titleRes()), 16, theme.text(), false);
        // The header speaks the title; do not expose the child as a second stop.
        title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        header.addView(title, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        ImageView chevron = helpChevron();
        LinearLayout.LayoutParams chevronParams = new LinearLayout.LayoutParams(
                dp(24), dp(24));
        chevronParams.setMarginStart(dp(12));
        header.addView(chevron, chevronParams);

        item.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView body = text(getString(topic.bodyRes(), agent.displayName()),
                14, theme.muted(), false);
        body.setPaddingRelative(dp(16), 0, dp(40), dp(14));
        boolean expand = topic == pendingHelpTopic;
        body.setVisibility(expand ? View.VISIBLE : View.GONE);
        item.addView(body, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        updateHelpRowState(header, chevron, topic, expand);
        if (expand) {
            expandedHelp = topic;
            expandedHelpHeader = header;
            expandedHelpBody = body;
            expandedHelpChevron = chevron;
        }
        header.setOnClickListener(v -> toggleHelpRow(topic, header, body, chevron));
        parent.addView(item, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private ImageView helpChevron() {
        ImageView chevron = new ImageView(this);
        chevron.setImageResource(R.drawable.ic_chevron);
        chevron.setColorFilter(theme.muted());
        chevron.setScaleType(ImageView.ScaleType.CENTER);
        // The header already describes the action and state; the glyph is
        // decorative and must not become a second focus stop.
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return chevron;
    }

    private void toggleHelpRow(SetupHelp topic, View header, TextView body, ImageView chevron) {
        if (expandedHelp == topic) {
            collapseHelpRow();
            return;
        }
        collapseHelpRow();
        expandedHelp = topic;
        expandedHelpHeader = header;
        expandedHelpBody = body;
        expandedHelpChevron = chevron;
        body.setVisibility(View.VISIBLE);
        updateHelpRowState(header, chevron, topic, true);
    }

    private void collapseHelpRow() {
        if (expandedHelp == null) {
            return;
        }
        if (expandedHelpBody != null) {
            expandedHelpBody.setVisibility(View.GONE);
        }
        if (expandedHelpHeader != null && expandedHelpChevron != null) {
            updateHelpRowState(expandedHelpHeader, expandedHelpChevron, expandedHelp, false);
        }
        expandedHelp = null;
        expandedHelpHeader = null;
        expandedHelpBody = null;
        expandedHelpChevron = null;
    }

    private void updateHelpRowState(View header, ImageView chevron, SetupHelp topic,
            boolean expanded) {
        String state = getString(expanded
                ? R.string.setup_help_state_expanded
                : R.string.setup_help_state_collapsed);
        String description = getString(expanded
                ? R.string.setup_help_row_expanded
                : R.string.setup_help_row_collapsed, getString(topic.titleRes()));
        header.setContentDescription(description);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            header.setStateDescription(state);
        } else {
            // Older releases have no state-description API; fold the state into
            // the one description TalkBack reads.
            header.setContentDescription(getString(
                    R.string.setup_help_row_state, description, state));
        }
        boolean rtl = header.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        chevron.setRotation(expanded ? (rtl ? -90f : 90f) : 0f);
    }

    private int helpGroupId(SetupHelp.Group group) {
        switch (group) {
            case BEFORE_YOU_START:
                return R.id.setup_help_group_before;
            case SETUP_ACTIONS:
                return R.id.setup_help_group_setup;
            case IF_SOMETHING_FAILS:
                return R.id.setup_help_group_failures;
            case ABOUT_THIS_APP:
            default:
                return R.id.setup_help_group_about;
        }
    }

    /** The verdict mark in front of the readiness title. */
    private String readinessMark(TermuxPreflight.Report report) {
        if (report == null) {
            return "?";
        }
        if (!report.isTermuxInstalled()) {
            return "\u2717";
        }
        return report.canRunCommands() ? "\u2713" : "!";
    }

    private String readinessStateText(TermuxPreflight.Report report) {
        if (report == null) {
            return getString(R.string.setup_state_unknown);
        }
        if (!report.isTermuxInstalled()) {
            return getString(R.string.setup_state_missing);
        }
        return getString(report.canRunCommands()
                ? R.string.setup_state_ok
                : R.string.setup_state_attention);
    }

    private int readinessColor(TermuxPreflight.Report report) {
        if (report == null) {
            return theme.warning();
        }
        if (!report.isTermuxInstalled()) {
            return theme.error();
        }
        return report.canRunCommands() ? theme.ok() : theme.warning();
    }

    private String readinessDetail(TermuxPreflight.Report report) {
        if (report != null && report.canRunCommands()) {
            return getString(R.string.setup_readiness_ready_detail);
        }
        return getString(R.string.setup_readiness_setup_hint);
    }

    private String destinationLabel(Destination target) {
        switch (target) {
            case SETUP:
                return getString(R.string.setup_page_setup);
            case READINESS_DETAILS:
                return getString(R.string.setup_preflight_title);
            case STATUS_DETAILS:
                return getString(R.string.setup_agent_status);
            case PIPELINE:
                return getString(R.string.setup_page_status);
            case HOST_CHECK:
                return hostCheckTitle == null ? "" : hostCheckTitle;
            case TOOLS:
                return getString(R.string.setup_page_tools);
            case HELP:
                return getString(R.string.setup_page_help);
            case ABOUT:
                return getString(R.string.setup_page_about);
            case OVERVIEW:
            default:
                return getString(R.string.setup_page_overview);
        }
    }

    private void restoreDestination(Bundle savedInstanceState) {
        if (savedInstanceState == null) {
            return;
        }
        destination = parseDestination(savedInstanceState.getString(STATE_DESTINATION),
                Destination.OVERVIEW);
        checkOrigin = parseDestination(savedInstanceState.getString(STATE_CHECK_ORIGIN),
                Destination.SETUP);
        String helpReturn = savedInstanceState.getString(STATE_HELP_RETURN);
        if (helpReturn != null) {
            helpReturnDestination = parseDestination(helpReturn, null);
        }
        String hostCheckReturn = savedInstanceState.getString(STATE_HOST_CHECK_RETURN);
        if (hostCheckReturn != null) {
            hostCheckReturnDestination = parseDestination(hostCheckReturn, null);
        }
    }

    private static Destination parseDestination(String saved, Destination fallback) {
        if (saved == null) {
            return fallback;
        }
        try {
            return Destination.valueOf(saved);
        } catch (IllegalArgumentException unknown) {
            return fallback;
        }
    }

    private void buildConsent(SetupFlow.Snapshot snapshot) {
        FlowPage page = createFlowPage();
        addAppHeader(page.column, false);
        Consent consent = snapshot.consent();
        if (consent == null) {
            addBody(page.column, getString(R.string.setup_recipe_invalid));
            setContentView(page.root);
            return;
        }

        TextView title = text(consent.title(), 22, theme.text(), true);
        title.setId(R.id.setup_title);
        page.column.addView(title);
        if (!isBlank(consent.size())) {
            addBody(page.column, getString(R.string.setup_consent_size, consent.size()));
        }

        if (!consent.sources().isEmpty()) {
            addSectionTitle(page.column, getString(R.string.setup_consent_sources));
            addSources(page.column, consent.sources());
        }

        page.column.addView(commandPreviewCard(consent.commandPreview()));

        if (snapshot.message() != null && !snapshot.message().trim().isEmpty()) {
            page.column.addView(messageCard(snapshot.message()));
        }
        Button start = actionButton(R.id.setup_primary, getString(R.string.setup_start),
                true, flow::confirmInstall);
        start.setEnabled(snapshot.canRunCommands());
        addAction(page.actions, start);
        Button cancel = actionButton(R.id.setup_secondary, getString(R.string.setup_cancel),
                false, flow::cancelConsent);
        addAction(page.actions, cancel);
        setContentView(page.root);
    }

    private void buildRun(SetupFlow.Snapshot snapshot) {
        Command command = snapshot.runningCommand();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.background());
        root.setFitsSystemWindows(true);
        root.setId(R.id.setup_root);

        ContentColumn page = new ContentColumn(this);
        page.setId(R.id.setup_content_column);
        page.setBackgroundColor(theme.background());

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(20), dp(20), dp(8));
        addAppHeader(header, false);
        String label = command == null ? getString(R.string.setup_result) : command.label();
        TextView title = text(label, 20, theme.text(), true);
        title.setId(R.id.setup_title);
        header.addView(title);
        addMuted(header, command != null && command.interactive()
                ? getString(R.string.setup_running_interactive)
                : getString(R.string.setup_running));
        page.addView(header);

        TerminalView view = new TerminalView(this);
        view.setId(R.id.setup_terminal);
        view.setReadOnly(command == null || !command.interactive());
        view.setHistoryLimit(3000);
        if (command != null && command.interactive()) {
            view.setListener(line -> flow.writeInput(line + "\r"));
            view.setRawInput(text -> flow.writeInput(text));
            view.setReplySink(bytes -> flow.writeInput(bytes));
            view.setSizeListener((columns, rows) -> flow.resize(columns, rows));
        }
        LinearLayout.LayoutParams terminalParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        terminalParams.setMargins(dp(SetupLayout.RUN_TERMINAL_SIDE_INSET_DP), 0,
                dp(SetupLayout.RUN_TERMINAL_SIDE_INSET_DP), 0);
        page.addView(view, terminalParams);
        terminal = view;
        if (output.length() > 0) {
            view.feed(TerminalText.forTerminal(output.toString()));
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.setPadding(dp(20), dp(8), dp(20), dp(20));
        Button stop = actionButton(R.id.setup_secondary,
                getString(R.string.setup_stop_listening), false,
                this::confirmStopListening);
        addAction(actions, stop);
        page.addView(actions);

        LinearLayout.LayoutParams pageParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        pageParams.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(page, pageParams);
        setContentView(root);
    }

    private void buildResult(SetupFlow.Snapshot snapshot) {
        Page page = createResultPage();
        LinearLayout content = addPaddedSection(page.column);
        addAppHeader(content, false, true);
        Command last = snapshot.lastCommand();
        String title = last == null ? getString(R.string.setup_result) : last.label();
        TextView heading = text(title, 22, theme.text(), true);
        heading.setId(R.id.setup_title);
        content.addView(heading);

        CommandResult result = snapshot.lastResult();
        SetupStatus status = snapshot.status();
        boolean checkSummary = result != null && status != null
                && last != null && last.purpose() == Command.Purpose.CHECK;
        if (result != null) {
            String capturedOutput = ResultText.forDisplay(result, output);
            // A successful parse without captured text has nothing to reveal,
            // so the check omits the raw pane instead of showing an empty one.
            boolean statusOnly = checkSummary
                    && (isBlank(capturedOutput)
                            || SetupStatusParser.isStatusOnly(capturedOutput));
            if (isBlank(capturedOutput)) {
                capturedOutput = getString(R.string.setup_no_output);
            }
            final String outputText = capturedOutput;
            String copyOutput = ResultText.forCopy(result, output);
            final String copyText = isBlank(copyOutput)
                    ? getString(R.string.setup_no_output) : copyOutput;

            if (checkSummary) {
                addCheckSummary(content, result, status);
                if (!statusOnly) {
                    LinearLayout outputCard = resultOutputCard(copyText,
                            R.string.setup_raw_output);
                    outputCard.setVisibility(View.GONE);
                    TerminalView view = resultTerminal(outputText);
                    outputCard.addView(view, resultTerminalParams());
                    addAction(content, rawOutputToggle(outputCard));
                    page.column.addView(outputCard);
                    terminal = view;
                }
            } else {
                addResultSummary(content, result);
                LinearLayout outputCard = resultOutputCard(copyText,
                        R.string.setup_output);
                TerminalView view = resultTerminal(outputText);
                outputCard.addView(view, resultTerminalParams());
                page.column.addView(outputCard);
                terminal = view;
            }
        }

        LinearLayout footer = addPaddedSection(page.column);
        if (snapshot.message() != null && !snapshot.message().trim().isEmpty()
                && (result == null || result.error() == null)) {
            footer.addView(messageCard(snapshot.message()));
        }

        if (last != null && (last.purpose() == Command.Purpose.INSTALL
                || last.purpose() == Command.Purpose.CHECK)) {
            Button again = actionButton(R.id.setup_check,
                    getString(last.purpose() == Command.Purpose.CHECK
                            ? R.string.setup_check_again : R.string.setup_check_status),
                    false, this::startCheck);
            again.setEnabled(snapshot.canRunCommands());
            addAction(footer, again);
        }

        setContentView(page.root);
    }

    private void buildUninstall(SetupFlow.Snapshot snapshot) {
        FlowPage page = createFlowPage();
        addAppHeader(page.column, false);
        TextView title = text(getString(R.string.setup_uninstall_title, agent.displayName()),
                22, theme.text(), true);
        title.setId(R.id.setup_title);
        page.column.addView(title);
        addBody(page.column, getString(R.string.setup_uninstall_intro));

        RadioGroup group = new RadioGroup(this);
        group.setId(R.id.setup_uninstall_options);
        group.setOrientation(RadioGroup.VERTICAL);
        // The fixed night palette paints the page dark, but the platform radio
        // keeps the host light theme's control tint. The day palette keeps that
        // tint; only the night ring is tied back to the palette.
        ColorStateList ringTint = null;
        if (theme.dark()) {
            ringTint = new ColorStateList(
                    new int[][] {new int[] {android.R.attr.state_checked}, new int[0]},
                    new int[] {theme.accent(), theme.muted()});
        }
        for (UninstallOption option : snapshot.uninstallOptions()) {
            RadioButton choice = new RadioButton(this);
            choice.setId(View.generateViewId());
            choice.setTag(option.id());
            choice.setText(option.label());
            choice.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            choice.setTextColor(theme.text());
            if (ringTint != null) {
                choice.setButtonTintList(ringTint);
            }
            choice.setPadding(0, dp(8), 0, dp(2));
            choice.setChecked(option.id().equals(snapshot.selectedUninstallId()));
            group.addView(choice);

            TextView detail = text(option.description(), 13, theme.muted(), false);
            detail.setPadding(dp(32), 0, 0, dp(option.destructive() ? 2 : 12));
            group.addView(detail);
            if (option.destructive()) {
                TextView warning = text(getString(R.string.setup_destructive), 13,
                        theme.error(), true);
                warning.setPadding(dp(32), 0, 0, dp(12));
                group.addView(warning);
            }
        }
        group.setOnCheckedChangeListener((ignored, checkedId) -> {
            View checked = group.findViewById(checkedId);
            if (checked != null && checked.getTag() instanceof String) {
                String option = (String) checked.getTag();
                group.post(() -> flow.selectUninstall(option));
            }
        });
        page.column.addView(group);

        UninstallOption selected = snapshot.selectedUninstallOption();
        page.column.addView(commandPreviewCard(selected == null
                ? getString(R.string.setup_uninstall_none) : selected.command()));

        boolean destructive = selected != null && selected.destructive();
        Runnable confirmAction = destructive
                ? () -> confirmDestructiveUninstall(selected)
                : flow::confirmUninstall;
        Button confirm = actionButton(R.id.setup_primary,
                destructive ? selected.label() : getString(R.string.setup_uninstall_confirm),
                true, confirmAction);
        if (destructive) {
            confirm.setTextColor(theme.onError());
            confirm.setBackground(shape(theme.error(), theme.error(), dp(12)));
        }
        confirm.setEnabled(selected != null && snapshot.canRunCommands());
        addAction(page.actions, confirm);
        Button cancel = actionButton(R.id.setup_secondary, getString(R.string.setup_cancel),
                false, flow::cancelUninstall);
        addAction(page.actions, cancel);
        setContentView(page.root);
    }

    /**
     * Confirms a destructive uninstall before the flow dispatches it.
     *
     * <p>The dialog repeats the recipe's destructive detail, including the
     * directories it deletes, and the command stays in the preview above. A
     * positive result sends the option that was on screen when the dialog
     * opened; Back, Cancel and an outside tap send nothing.
     *
     * @param option the selected destructive option
     */
    private void confirmDestructiveUninstall(UninstallOption option) {
        AlertDialog dialog = dialogBuilder()
                .setTitle(getString(R.string.setup_uninstall_confirm_title, option.label()))
                .setMessage(getString(R.string.setup_uninstall_confirm_message,
                        option.description()))
                .setPositiveButton(option.label(),
                        (ignored, which) -> flow.confirmUninstall(option.id()))
                .setNegativeButton(R.string.setup_cancel, null)
                .create();
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
    }

    private void buildMessage(String message) {
        Page page = createPage(true);
        addAppHeader(page.column, false);
        addBody(page.column, message);
        setContentView(page.root);
    }

    private void confirmStopListening() {
        if (flow == null || flow.snapshot().stage() != SetupFlow.Stage.RUNNING) {
            return;
        }
        if (stopListeningDialog != null && stopListeningDialog.isShowing()) {
            return;
        }
        stopListeningDialog = dialogBuilder()
                .setTitle(R.string.setup_stop_listening_title)
                .setMessage(R.string.setup_stop_listening_body)
                .setPositiveButton(R.string.setup_stop_listening,
                        (dialog, which) -> flow.abandonRun())
                .setNegativeButton(R.string.setup_stop_listening_stay, null)
                .create();
        stopListeningDialog.setOnDismissListener(dialog -> stopListeningDialog = null);
        stopListeningDialog.show();
    }

    /**
     * Whether this screen fills the status tile when it first opens.
     *
     * <p>The check is what makes Overview useful without a manual tap, but a
     * host that wants to hand the screen its own status can turn it off and
     * start one itself. The default is on.
     */
    protected boolean autoCheckEnabled() {
        return true;
    }

    /** Fills the status tile once, on the first home screen of this flow. */
    private void maybeAutoCheck() {
        if (autoCheckAttempted || flow == null || !autoCheckEnabled()) {
            return;
        }
        SetupFlow.Snapshot snapshot = flow.snapshot();
        if (snapshot.stage() != SetupFlow.Stage.HOME) {
            return;
        }
        SetupStatus status = snapshot.status();
        if (status != null && !status.isStale(System.currentTimeMillis())) {
            return;
        }
        autoCheckAttempted = true;
        flow.checkInBackground();
    }

    /**
     * Starts a check and remembers the HOME page that offered it.
     *
     * <p>The result page keeps the destination it was opened from until it is
     * dismissed, so re-checking from a result keeps that origin.
     */
    private void startCheck() {
        checkOrigin = destination == Destination.OVERVIEW
                ? Destination.OVERVIEW : Destination.SETUP;
        flow.check();
    }

    /**
     * Leaves a result for the HOME page the command was started from.
     *
     * <p>A check returns to the page that offered it, so Check now on Overview
     * lands on Overview with the refreshed status card instead of Setup.
     * Install, uninstall and open results keep their existing Setup
     * destination. The result menu remains the explicit way to choose another
     * page.
     */
    private void dismissResultToOrigin() {
        SetupFlow.Snapshot snapshot = flow == null ? null : flow.snapshot();
        if (snapshot == null || snapshot.stage() != SetupFlow.Stage.RESULT) {
            return;
        }
        Command last = snapshot.lastCommand();
        destination = last != null && last.purpose() == Command.Purpose.CHECK
                ? checkOrigin : Destination.SETUP;
        if (flow.dismissResult()) {
            flow.refreshPreflight();
        }
    }

    private void showRecipeError(RuntimeException invalid) {
        Page page = createPage(true);
        TextView title = text(getString(R.string.setup_recipe_invalid), 20, theme.error(), true);
        title.setId(R.id.setup_title);
        page.column.addView(title);
        StringBuilder details = new StringBuilder();
        if (invalid instanceof SetupValidationException) {
            for (String violation : ((SetupValidationException) invalid).violations()) {
                if (details.length() > 0) {
                    details.append('\n');
                }
                details.append("• ").append(violation);
            }
        } else {
            details.append(invalid.getMessage() == null
                    ? invalid.getClass().getSimpleName() : invalid.getMessage());
        }
        addBody(page.column, details.toString());
        setContentView(page.root);
    }

    // --- pieces ---------------------------------------------------------------

    private Page createPage(boolean scrollable) {
        return createPage(scrollable, true);
    }

    /**
     * A page whose sections own their horizontal insets.
     *
     * <p>The result page keeps its cards on the standard 20dp page inset while
     * the output card can use the run terminal's 12dp inset inside the same
     * capped content column as the run stage.
     */
    private Page createResultPage() {
        return createPage(true, false);
    }

    /**
     * A full-screen flow page with its actions outside the scrolling content.
     *
     * <p>Consent and uninstall both use this shape: the command preview card
     * scrolls internally and the page scrolls above a fixed action bar. The two
     * actions stay on screen at any font scale, and the scroll content never
     * pushes them below the fold. Both the scroll content and the action bar use
     * the capped content column, so on a wide window the actions stay aligned
     * with the command card instead of stretching across the window.
     */
    private FlowPage createFlowPage() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.background());
        root.setFitsSystemWindows(true);
        root.setId(R.id.setup_root);

        ContentColumn column = new ContentColumn(this);
        column.setId(R.id.setup_content_column);
        int side = dp(SetupLayout.PAGE_SIDE_INSET_DP);
        column.setPadding(side, dp(20), side, dp(16));
        column.setBackgroundColor(theme.background());

        ScrollView scroll = new ScrollView(this);
        scroll.setId(R.id.setup_scroll);
        scroll.setBackgroundColor(theme.background());
        scroll.setFillViewport(true);
        ScrollView.LayoutParams columnParams = new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT);
        columnParams.gravity = Gravity.CENTER_HORIZONTAL;
        scroll.addView(column, columnParams);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        ContentColumn actions = new ContentColumn(this);
        actions.setId(R.id.setup_actions);
        actions.setPadding(side, dp(8), side, dp(12));
        actions.setBackgroundColor(theme.background());
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        actionParams.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(actions, actionParams);
        return new FlowPage(root, scroll, column, actions);
    }

    private Page createPage(boolean scrollable, boolean horizontalPageInset) {
        ContentColumn column = new ContentColumn(this);
        int side = horizontalPageInset ? dp(SetupLayout.PAGE_SIDE_INSET_DP) : 0;
        column.setPadding(side, dp(20), side, dp(24));
        column.setBackgroundColor(theme.background());
        if (!scrollable) {
            column.setFitsSystemWindows(true);
            column.setId(R.id.setup_root);
            return new Page(column, column);
        }
        column.setId(R.id.setup_content_column);
        ScrollView scroll = new ScrollView(this);
        scroll.setId(R.id.setup_root);
        scroll.setBackgroundColor(theme.background());
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        ScrollView.LayoutParams columnParams = new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT);
        columnParams.gravity = Gravity.CENTER_HORIZONTAL;
        scroll.addView(column, columnParams);
        return new Page(scroll, column);
    }

    private LinearLayout addPaddedSection(LinearLayout parent) {
        LinearLayout section = new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        section.setPadding(dp(SetupLayout.PAGE_SIDE_INSET_DP), 0,
                dp(SetupLayout.PAGE_SIDE_INSET_DP), 0);
        parent.addView(section, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return section;
    }

    /**
     * The readiness tile's page: the checks behind it, how they are read and
     * the actions that fix a problem.
     */
    private void buildReadinessDetails(LinearLayout column, SetupFlow.Snapshot snapshot) {
        TermuxPreflight.Report report = snapshot.preflight();
        addBody(column, getString(R.string.setup_details_readiness_intro));

        if (report == null) {
            LinearLayout checks = card();
            addSectionTitle(checks, getString(R.string.setup_preflight_title));
            addMuted(checks, getString(R.string.setup_status_not_checked));
            column.addView(checks);
        } else {
            // One tile per check, and the fix for a failing check lives in the
            // same tile instead of a separate group.
            for (TermuxPreflight.Result result : report.results()) {
                LinearLayout tile = card();
                addCheckRow(tile, result);
                addCheckActions(tile, result);
                column.addView(tile);
            }
        }

        LinearLayout source = card();
        addSectionTitle(source, getString(R.string.setup_details_check_command));
        addBody(source, getString(R.string.setup_details_probes_body));
        column.addView(source);

    }

    /**
     * The action that fixes one failing check, inside that check's tile.
     *
     * <p>Termux missing offers the install page, a missing permission offers the
     * grant and settings actions, and a missing allow-external-apps hands over
     * the command with a way into Termux.
     */
    private void addCheckActions(LinearLayout tile, TermuxPreflight.Result result) {
        if (result.state() != TermuxPreflight.State.OK) {
            switch (result.check()) {
                case TERMUX_INSTALLED:
                    addAction(tile, actionButton(R.id.setup_install_termux,
                            getString(R.string.setup_install_termux), true,
                            this::openTermuxPage));
                    break;
                case RUN_COMMAND_PERMISSION:
                    addPermissionActions(tile);
                    break;
                case ALLOW_EXTERNAL_APPS:
                    addAllowExternalActions(tile);
                    break;
                default:
                    break;
            }
        }
        addExtraCheckActions(tile, result);
    }

    /** The host's own actions for one Termux check, in the check's tile. */
    private void addExtraCheckActions(LinearLayout tile, TermuxPreflight.Result result) {
        List<SetupHostAction> declared = checkActions(result);
        if (declared == null || declared.isEmpty()) {
            return;
        }
        SetupStatus status = flow == null ? null : flow.snapshot().status();
        Set<String> ids = new HashSet<>();
        for (SetupHostAction action : declared) {
            if (action == null || !ids.add(action.id())) {
                continue;
            }
            Button button = actionButton(0, action.label(), false, () -> {
                SetupStatus current = flow == null ? null : flow.snapshot().status();
                if (action.isEnabled(current)) {
                    action.action().run();
                }
            });
            button.setContentDescription(hostActionContentDescription(action));
            setActionEnabled(button, action.isEnabled(status));
            addAction(tile, button);
        }
    }

    /**
     * The fix for Termux's allow-external-apps setting: the exact command in a
     * read-only terminal with a copy glyph, and a way into Termux to run it.
     *
     * <p>No app can write Termux's private properties file; the user has to run
     * the command inside Termux, so the card hands it over rather than trying.
     */
    private void addAllowExternalActions(LinearLayout tile) {
        addMuted(tile, getString(R.string.setup_details_allow_external_body));
        tile.addView(detailsHeading(getString(R.string.setup_details_run_in_termux),
                copyGlyph(R.id.setup_details_copy_allow_external,
                        getString(R.string.setup_details_copy_command),
                        TermuxContract.ALLOW_EXTERNAL_APPS_COMMAND)));
        String commandText = CommandText.script(TermuxContract.ALLOW_EXTERNAL_APPS_COMMAND);
        TerminalView command = detailsTerminal(R.id.setup_details_allow_external_command,
                commandText);
        tile.addView(command, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48)));
        tile.post(() -> setHeight(command,
                Math.min(dp(120), terminalContentHeight(commandText, command.getWidth()))));
        addAction(tile, actionButton(R.id.setup_open_termux,
                getString(R.string.setup_details_open_termux), true, this::openTermuxApp));
    }

    /** @return the state of the allow-external-apps check, or UNKNOWN */
    private static TermuxPreflight.State externalState(TermuxPreflight.Report report) {
        for (TermuxPreflight.Result result : report.results()) {
            if (result.check() == TermuxPreflight.Check.ALLOW_EXTERNAL_APPS) {
                return result.state();
            }
        }
        return TermuxPreflight.State.UNKNOWN;
    }

    /**
     * Opens Termux so the user can run the allow-external-apps command.
     *
     * <p>A third party cannot create a Termux session; Termux only offers its
     * own launcher, so this resumes the app and falls back to the install page
     * when Termux is gone.
     */
    private void openTermuxApp() {
        Intent launch = getPackageManager().getLaunchIntentForPackage(TermuxContract.PACKAGE);
        if (launch == null) {
            openTermuxPage();
            return;
        }
        try {
            startActivity(launch);
        } catch (ActivityNotFoundException missing) {
            openTermuxPage();
        }
    }

    /**
     * The status tile's page: the check command, its output and, when the agent
     * is missing, the install command behind the consent screen.
     */
    private void buildStatusDetails(LinearLayout column, SetupFlow.Snapshot snapshot) {
        // Landscape leaves little vertical room; keep the page scrollable
        // rather than squeezing the two panes away.
        column.setMinimumHeight(dp(360));
        SetupStatus status = snapshot.status();
        addBody(column, status == null
                ? getString(R.string.setup_status_not_checked)
                : getString(status.installed()
                        ? R.string.setup_status_installed
                        : R.string.setup_status_not_installed));

        LinearLayout command = card();
        command.addView(detailsHeading(getString(R.string.setup_details_check_command),
                copyGlyph(R.id.setup_details_copy,
                        getString(R.string.setup_details_copy_command),
                        agent.checkCommand())));
        // Both panes are fitted to their content and to the page once the
        // whole column is laid out, so the output and fix cards stay visible.
        String scriptText = CommandText.script(agent.checkCommand());
        TerminalView script = detailsTerminal(R.id.setup_details_command, scriptText);
        command.addView(script, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(200)));
        column.addView(command);

        LinearLayout output = card();
        TerminalView outputTerminal = null;
        String raw = status == null ? "" : status.rawOutput();
        ImageButton copyOutput = isBlank(raw) ? null
                : copyGlyph(R.id.setup_details_copy_output,
                        getString(R.string.setup_details_copy_output), raw);
        output.addView(detailsHeading(getString(R.string.setup_details_output),
                copyOutput));
        if (isBlank(raw)) {
            addMuted(output, getString(R.string.setup_details_no_output));
        } else {
            outputTerminal = detailsTerminal(R.id.setup_details_output, raw);
            output.addView(outputTerminal, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(48)));
        }
        column.addView(output);
        TerminalView outputPane = outputTerminal;
        column.post(() -> fitDetailPanes(column, script, scriptText, outputPane, raw));

        LinearLayout fix = card();
        addSectionTitle(fix, getString(R.string.setup_details_fix));
        if (status != null && status.installed()) {
            addMuted(fix, getString(R.string.setup_details_nothing_to_fix));
            column.addView(fix);
            return;
        }
        addMuted(fix, getString(R.string.setup_details_install_command));
        TextView installCommand = text(agent.installCommand(), 13, theme.text(), false);
        installCommand.setTypeface(Typeface.MONOSPACE);
        installCommand.setTextIsSelectable(true);
        fix.addView(installCommand);
        Button install = actionButton(R.id.setup_install,
                getString(R.string.setup_install, agent.displayName()),
                true, flow::requestInstall);
        install.setEnabled(snapshot.canRunCommands());
        addAction(fix, install);
        column.addView(fix);
    }

    /**
     * Fits the two detail terminals into the page.
     *
     * <p>{@code TerminalView} does not measure its content, so a wrap_content
     * height takes all the space. Each pane instead gets its content height,
     * capped so the remaining page stays on screen: the output keeps its few
     * rows and the command takes what is left of the viewport. In landscape
     * the panes fall back to a minimum height and the page scrolls.
     *
     * @param column the page column
     * @param script the check command pane
     * @param scriptText the formatted script
     * @param output the output pane, or {@code null} when there is no output
     * @param outputText the raw check output
     */
    private void fitDetailPanes(LinearLayout column, TerminalView script, String scriptText,
            TerminalView output, String outputText) {
        int[] location = new int[2];
        column.getLocationInWindow(location);
        int available = getWindow().getDecorView().getHeight() - location[1] - dp(8);
        int minPane = dp(120);
        int other = column.getHeight() - script.getHeight()
                - (output == null ? 0 : output.getHeight());

        int outputHeight = 0;
        if (output != null) {
            outputHeight = Math.min(terminalContentHeight(outputText, output.getWidth()),
                    Math.max(minPane, available - other - minPane));
            setHeight(output, outputHeight);
        }
        setHeight(script, Math.min(terminalContentHeight(scriptText, script.getWidth()),
                Math.max(minPane, available - other - outputHeight)));
    }

    /**
     * The height a read-only terminal needs to show {@code text}.
     *
     * <p>The terminal draws at the framework's 9sp monospace metrics; this
     * mirrors them, allows one spare row and a one-column margin.
     *
     * @param text the terminal text
     * @param widthPx the width available to the terminal, in pixels
     * @return the content height in pixels, at least one row
     */
    private int terminalContentHeight(String text, int widthPx) {
        Paint paint = new Paint();
        paint.setTypeface(Typeface.MONOSPACE);
        paint.setTextSize(9f * getResources().getDisplayMetrics().scaledDensity);
        float charWidth = Math.max(1f, paint.measureText("M"));
        int columns = Math.max(1, (int) ((widthPx - charWidth) / charWidth));
        int rows = 0;
        for (String line : text.split("\n", -1)) {
            rows += Math.max(1, (int) Math.ceil(line.length() / (float) columns));
        }
        return (rows + 1) * (int) Math.ceil(paint.getFontSpacing());
    }

    /** Sets a view's height, keeping its other layout parameters. */
    private static void setHeight(View view, int height) {
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params.height != height) {
            params.height = height;
            view.setLayoutParams(params);
        }
    }

    /**
     * A card title with an optional trailing action, such as a copy glyph.
     *
     * @param title the section title
     * @param action the trailing 48dp control, or {@code null} for none
     * @return the title row, not yet added to a card
     */
    private LinearLayout detailsHeading(String title, View action) {
        LinearLayout heading = new LinearLayout(this);
        heading.setOrientation(LinearLayout.HORIZONTAL);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView titleView = text(title, 14, theme.muted(), true);
        titleView.setAllCaps(true);
        heading.addView(titleView, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (action != null) {
            heading.addView(action, new LinearLayout.LayoutParams(dp(48), dp(48)));
        }
        return heading;
    }

    /**
     * A tinted copy glyph with a TalkBack label that copies {@code text}.
     *
     * @param id the view id used by tests
     * @param label the TalkBack description
     * @param text the exact text to copy
     * @return the 48dp glyph button rendered by the caller
     */
    private ImageButton copyGlyph(int id, CharSequence label, String text) {
        ImageButton copy = new ImageButton(this);
        copy.setId(id);
        copy.setImageResource(R.drawable.ic_copy);
        copy.setColorFilter(theme.accent());
        copy.setContentDescription(label);
        copy.setBackgroundColor(Color.TRANSPARENT);
        copy.setScaleType(ImageView.ScaleType.CENTER);
        copy.setPadding(dp(12), dp(12), dp(12), dp(12));
        copy.setOnClickListener(v -> copyToClipboard(label, text, R.string.setup_copied));
        return copy;
    }

    /**
     * A read-only terminal that shows its text from the first line.
     *
     * @param id the view id used by tests
     * @param text the text to show, already formatted
     * @return the terminal view, sized by the caller
     */
    private TerminalView detailsTerminal(int id, String text) {
        TerminalView view = new TerminalView(this);
        view.setId(id);
        view.setReadOnly(true);
        view.setFollowOutput(false);
        view.feed(TerminalText.forTerminal(text));
        return view;
    }

    /**
     * The app/agent header of a screen that has no top bar of its own.
     *
     * <p>The home pages get one header, the top bar, which carries the icon,
     * the package label and the page title. Only the screens outside that
     * shell (consent, running, result, uninstall, messages) draw this row.
     */
    private void addAppHeader(LinearLayout column, boolean markTitle) {
        addAppHeader(column, markTitle, false);
    }

    /**
     * The app/agent header; the result page also shows the navigation menu.
     *
     * <p>The result page has no home top bar, so the hamburger joins the header
     * row instead of adding a second, mostly empty bar above it.
     */
    private void addAppHeader(LinearLayout column, boolean markTitle, boolean withMenu) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        if (withMenu) {
            LinearLayout.LayoutParams menuParams =
                    new LinearLayout.LayoutParams(dp(48), dp(48));
            menuParams.rightMargin = dp(8);
            row.addView(menuButton(), menuParams);
        }

        ImageView icon = appIcon();
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(44), dp(44));
        iconParams.setMargins(0, 0, dp(12), 0);
        row.addView(icon, iconParams);

        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.addView(text(appLabel(), 12, theme.muted(), false));
        TextView name = text(agent.displayName(), 24, theme.text(), true);
        if (markTitle) {
            name.setId(R.id.setup_title);
        }
        names.addView(name);
        row.addView(names, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.bottomMargin = dp(16);
        column.addView(row, rowParams);
    }

    /** The package icon, or a hidden view when the package cannot be read. */
    private ImageView appIcon() {
        ImageView icon = new ImageView(this);
        try {
            ApplicationInfo info = getPackageManager().getApplicationInfo(getPackageName(), 0);
            icon.setImageDrawable(info.loadIcon(getPackageManager()));
            icon.setContentDescription(info.loadLabel(getPackageManager()));
        } catch (PackageManager.NameNotFoundException missing) {
            icon.setVisibility(View.GONE);
        }
        return icon;
    }

    private String appLabel() {
        try {
            ApplicationInfo info = getPackageManager().getApplicationInfo(getPackageName(), 0);
            CharSequence label = info.loadLabel(getPackageManager());
            return label == null || label.length() == 0
                    ? getString(R.string.setup_app_fallback) : label.toString();
        } catch (PackageManager.NameNotFoundException missing) {
            return getString(R.string.setup_app_fallback);
        }
    }

    private PackageInfo packageInfo() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0);
        } catch (PackageManager.NameNotFoundException missing) {
            return null;
        }
    }

    private static String versionName(PackageInfo info) {
        return info == null ? null : info.versionName;
    }

    @SuppressWarnings("deprecation")
    private static long versionCode(PackageInfo info) {
        if (info == null) {
            return -1L;
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            return info.getLongVersionCode();
        }
        return info.versionCode;
    }

    private String frameworkVersion() {
        return SetupVersionText.frameworkVersion(getString(R.string.setup_framework_version));
    }

    private String menuVersionText() {
        PackageInfo info = packageInfo();
        return getString(R.string.setup_menu_version, appLabel(),
                SetupVersionText.appVersion(versionName(info), versionCode(info)),
                frameworkVersion());
    }

    private String aboutCapabilitiesText() {
        Set<Capability> capabilities = agent == null ? null : agent.capabilities();
        if (capabilities == null || capabilities.isEmpty()) {
            return getString(R.string.setup_about_capabilities_none);
        }
        StringBuilder text = new StringBuilder();
        for (Capability capability : Capability.values()) {
            if (capability == null || !capabilities.contains(capability)) {
                continue;
            }
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(capabilityLabel(capability));
        }
        return text.length() == 0
                ? getString(R.string.setup_about_capabilities_none) : text.toString();
    }

    private String capabilityLabel(Capability capability) {
        switch (capability) {
            case OPEN_AGENT:
                return getString(R.string.setup_about_capability_open_agent);
            case PURGE:
                return getString(R.string.setup_about_capability_purge);
            case DIAGNOSTICS:
                return getString(R.string.setup_about_capability_diagnostics);
            case ADB_COMMAND:
                return getString(R.string.setup_about_capability_adb_command);
            default:
                return capability.name();
        }
    }

    /**
     * One readiness row: label on the left, state on the right.
     *
     * <p>The row is a single accessibility node with both values, so TalkBack
     * still hears "Termux: Ready" after the per-row info buttons are gone. The
     * details and remediation below stay separate, readable text.
     */
    private void addCheckRow(LinearLayout parent, TermuxPreflight.Result result) {
        LinearLayout row = new LinearLayout(this);
        row.setId(checkRowId(result.check()));
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setFocusable(true);
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        String label = checkLabel(result.check());
        String stateText = stateLabel(result.state());
        row.setContentDescription(getString(
                R.string.setup_readiness_row_description, label, stateText));
        TextView name = text(label, 14, theme.text(), false);
        name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(name, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView state = text(stateText, 13, stateColor(result.state()), true);
        state.setGravity(Gravity.END);
        state.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(state);
        parent.addView(row);
        if (result.state() != TermuxPreflight.State.OK) {
            if (!isBlank(result.detail())) {
                addMuted(parent, result.detail());
            }
            if (!isBlank(result.remediation())) {
                addMuted(parent, result.remediation());
            }
        }
    }

    /** Returns the host checks, dropping null entries and duplicate ids. */
    private List<SetupHostCheck> readHostChecks() {
        List<SetupHostCheck> declared = hostChecks();
        if (declared == null || declared.isEmpty()) {
            return Collections.emptyList();
        }
        List<SetupHostCheck> unique = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (SetupHostCheck check : declared) {
            if (check == null || !ids.add(check.id())) {
                continue;
            }
            unique.add(check);
        }
        return unique.isEmpty()
                ? Collections.emptyList()
                : Collections.unmodifiableList(unique);
    }

    /**
     * Adds the host checks to a readiness card, under the Termux rows.
     *
     * @param compact {@code true} on the Overview card, where only the first
     *     line of a detail is shown; false on Setup and the details page
     */
    /**
     * A card header that carries the verdict itself: a coloured mark, the
     * all-caps title and the help icon.
     *
     * <p>The mark replaces the coloured headline the cards used to print under
     * their title, which is what made them tall. Its content description names
     * the state, so the mark is not the only carrier of the verdict.
     */
    private void addStateTitle(LinearLayout parent, String title, String mark,
            int markColor, String stateText, int infoId, SetupHelp topic) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView icon = text(mark, 16, markColor, true);
        icon.setContentDescription(stateText);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        iconParams.rightMargin = dp(6);
        row.addView(icon, iconParams);
        TextView view = text(title, 14, theme.muted(), true);
        view.setAllCaps(true);
        row.addView(view, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (topic != null) {
            row.addView(infoButton(infoId, topic), new LinearLayout.LayoutParams(
                    dp(48), dp(48)));
        }
        // A fixed height, so a header with a help icon and one without measure
        // the same and every card keeps the same padding.
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        parent.addView(row, params);
    }

    /**
     * A card per host check that asked for one, under the readiness card.
     *
     * <p>The card is a gateway, not a panel: the mark and the label, and a tap
     * opens the check's own page with the full detail and the actions. The
     * readiness card's rows are text, so this is also where a host check gets a
     * tappable surface of its own. Both the Overview and Setup draw the cards,
     * so a host check is never mixed into the Termux readiness card.
     */
    private void addHostCheckCards(LinearLayout column) {
        for (final SetupHostCheck check : hostChecksForRender) {
            if (!check.showsTile()) {
                continue;
            }
            LinearLayout tile = card();
            tile.setId(R.id.setup_host_check);
            addStateTitle(tile, check.label(), hostMark(check.state()),
                    hostStateColor(check.state()), hostStateLabel(check.state()), 0, null);
            tile.setOnClickListener(v -> selectHostCheck(check.id(), check.label()));
            column.addView(tile);
        }
    }

    private void addHostCheckRows(LinearLayout parent, boolean compact) {
        if (hostChecksForRender.isEmpty()) {
            return;
        }
        LinearLayout group = new LinearLayout(this);
        group.setId(R.id.setup_host_checks);
        group.setOrientation(LinearLayout.VERTICAL);
        for (SetupHostCheck check : hostChecksForRender) {
            // A check with its own card is drawn there instead of twice, on
            // every page the readiness card appears.
            if (check.showsTile()) {
                continue;
            }
            addHostCheckRow(group, check, compact);
        }
        if (group.getChildCount() > 0) {
            parent.addView(group);
        }
    }

    /**
     * One host check row, in the same shape as a Termux readiness row.
     *
     * <p>The row is one accessibility node, so TalkBack reads "ADB: Ready"
     * instead of two unrelated texts, and the detail stays a separate line.
     */
    private void addHostCheckRow(LinearLayout parent, SetupHostCheck check,
            boolean compact) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setFocusable(true);
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        String stateText = hostStateLabel(check.state());
        row.setContentDescription(getString(
                R.string.setup_readiness_row_description, check.label(), stateText));
        TextView name = text(check.label(), 14, theme.text(), false);
        name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(name, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView state = text(stateText, 13, hostStateColor(check.state()), true);
        state.setGravity(Gravity.END);
        state.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(state);
        parent.addView(row);
        String detail = compact ? firstLine(check.detail()) : check.detail();
        if (!isBlank(detail)) {
            addMuted(parent, detail);
        }
    }

    /** The first non-empty line of a host check's detail. */
    private static String firstLine(String value) {
        if (value == null) {
            return null;
        }
        int newline = value.indexOf('\n');
        return newline < 0 ? value : value.substring(0, newline).trim();
    }

    /** The host check's actions, as buttons in its own readiness tile. */
    private void addHostCheckActions(LinearLayout tile, SetupHostCheck check) {
        if (check.actions().isEmpty()) {
            return;
        }
        SetupStatus status = flow == null ? null : flow.snapshot().status();
        boolean primary = true;
        for (SetupHostAction action : check.actions()) {
            Button button = actionButton(0, action.label(), primary, () -> {
                SetupStatus current = flow == null ? null : flow.snapshot().status();
                if (action.isEnabled(current)) {
                    action.action().run();
                }
            });
            button.setContentDescription(hostActionContentDescription(action));
            setActionEnabled(button, action.isEnabled(status));
            addAction(tile, button);
            primary = false;
        }
    }

    /** The verdict mark in front of a host check's label. */
    private String hostMark(SetupHostCheck.State state) {
        switch (state) {
            case OK:
                return "\u2713";
            case ATTENTION:
                return "\u2717";
            case UNKNOWN:
            default:
                return "?";
        }
    }

    private String hostStateLabel(SetupHostCheck.State state) {
        switch (state) {
            case OK:
                return getString(R.string.setup_state_ok);
            case ATTENTION:
                return getString(R.string.setup_state_attention);
            case UNKNOWN:
            default:
                return getString(R.string.setup_state_unknown);
        }
    }

    private int hostStateColor(SetupHostCheck.State state) {
        switch (state) {
            case OK:
                return theme.ok();
            case ATTENTION:
                return theme.warning();
            case UNKNOWN:
            default:
                return theme.muted();
        }
    }

    private int checkRowId(TermuxPreflight.Check check) {
        switch (check) {
            case TERMUX_INSTALLED:
                return R.id.setup_readiness_row_termux;
            case RUN_COMMAND_PERMISSION:
                return R.id.setup_readiness_row_permission;
            case ALLOW_EXTERNAL_APPS:
                return R.id.setup_readiness_row_external;
            default:
                return View.NO_ID;
        }
    }

    private void addPermissionActions(LinearLayout parent) {
        Button grant = actionButton(R.id.setup_grant, getString(R.string.setup_grant),
                true, this::requestRunCommandPermission);
        addAction(parent, grant);
        Button settings = actionButton(R.id.setup_open_settings,
                getString(R.string.setup_open_settings), false, this::openAppSettings);
        addAction(parent, settings);
    }

    private String checkLabel(TermuxPreflight.Check check) {
        switch (check) {
            case TERMUX_INSTALLED:
                return getString(R.string.setup_check_termux);
            case RUN_COMMAND_PERMISSION:
                return getString(R.string.setup_check_permission);
            case ALLOW_EXTERNAL_APPS:
                return getString(R.string.setup_check_external);
            default:
                return check.name();
        }
    }

    private String stateLabel(TermuxPreflight.State state) {
        switch (state) {
            case OK:
                return getString(R.string.setup_state_ok);
            case MISSING:
                return getString(R.string.setup_state_missing);
            case UNKNOWN:
            default:
                return getString(R.string.setup_state_unknown);
        }
    }

    private int stateColor(TermuxPreflight.State state) {
        switch (state) {
            case OK:
                return theme.ok();
            case MISSING:
                return theme.error();
            case UNKNOWN:
            default:
                return theme.warning();
        }
    }

    /**
     * The status card; {@code compact} is the Overview tile.
     *
     * <p>The Overview card is one line in the common case: the check action
     * replaces the "Not checked yet" text, and the version, package, runtime
     * and timestamp lines are saved for the Setup page or shown only when the
     * check found a problem.
     */
    private void addStatusCard(LinearLayout column, SetupFlow.Snapshot snapshot,
            boolean compact) {
        LinearLayout status = card();
        status.setId(R.id.setup_status);
        addStatusRow(status, snapshot, compact);
        SetupStatus parsed = snapshot.status();
        if (!compact && parsed != null && parsed.checkedAtEpochMillis() > 0L) {
            addMuted(status, statusCheckedText(parsed));
        }
        if (compact) {
            status.setOnClickListener(v -> selectDestination(Destination.STATUS_DETAILS));
        }
        if (statusNeedsCheck(snapshot.status())) {
            Button checkNow = textActionButton(R.id.setup_check_now,
                    getString(R.string.setup_check_now), this::startCheck);
            checkNow.setContentDescription(getString(
                    R.string.setup_check_now_description, agent.displayName()));
            setActionEnabled(checkNow, snapshot.canRunCommands());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            params.gravity = Gravity.END;
            params.topMargin = dp(4);
            status.addView(checkNow, params);
        }
        column.addView(status);
    }

    /**
     * The status card's row: the agent's name, its state and the error.
     *
     * <p>It uses the same shape as a readiness row so the cards on the Overview
     * read alike: a label, a coloured state and the detail muted underneath.
     */
    private void addStatusRow(LinearLayout parent, SetupFlow.Snapshot snapshot,
            boolean compact) {
        String title = getString(R.string.setup_agent_status);
        if (snapshot.checking()) {
            addStateTitle(parent, title, "?", theme.muted(),
                    getString(R.string.setup_status_checking),
                    R.id.setup_info_status, SetupHelp.STATUS);
            return;
        }
        SetupStatus status = snapshot.status();
        if (status == null) {
            addStateTitle(parent, title, "?", theme.warning(),
                    getString(R.string.setup_state_unknown),
                    R.id.setup_info_status, SetupHelp.STATUS);
            addMuted(parent, getString(R.string.setup_status_not_checked));
            return;
        }
        addStateTitle(parent, title, status.installed() ? "\u2713" : "\u2717",
                status.installed() ? theme.ok() : theme.error(),
                getString(status.installed()
                        ? R.string.setup_status_installed : R.string.setup_status_not_installed),
                R.id.setup_info_status, SetupHelp.STATUS);
        // The compact tile keeps a problem's detail, because that detail is the
        // hint the Setup page and the readiness card point at.
        if (!compact || !status.installed()) {
            addStatusDetails(parent, status);
        }
    }

    private boolean statusNeedsCheck(SetupStatus status) {
        return status == null || status.isStale(System.currentTimeMillis());
    }

    private void addStatusDetails(LinearLayout parent, SetupStatus status) {
        if (!isBlank(status.version())) {
            addMuted(parent, getString(R.string.setup_status_version, status.version()));
        }
        if (!isBlank(status.packageState())) {
            addMuted(parent, getString(R.string.setup_status_package, status.packageState()));
        }
        if (!isBlank(status.runtimeState())) {
            addMuted(parent, getString(R.string.setup_status_runtime, status.runtimeState()));
        }
        if (!isBlank(status.lastError())) {
            addMuted(parent, getString(R.string.setup_status_error, status.lastError()));
        }
    }

    private String statusCheckedText(SetupStatus status) {
        long now = System.currentTimeMillis();
        long age = now - status.checkedAtEpochMillis();
        if (age < DateUtils.MINUTE_IN_MILLIS) {
            return getString(R.string.setup_status_checked_just_now);
        }
        CharSequence relative = DateUtils.getRelativeTimeSpanString(
                status.checkedAtEpochMillis(), now, DateUtils.MINUTE_IN_MILLIS);
        return getString(R.string.setup_status_checked, relative.toString());
    }

    private void copyToClipboard(String text) {
        copyToClipboard(getString(R.string.setup_result), text, R.string.setup_copied);
    }

    private void copyToClipboard(CharSequence label, String text, int toast) {
        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text));
            Toast.makeText(this, toast, Toast.LENGTH_SHORT).show();
        }
    }

    private void copySupportInfo() {
        PackageInfo info = packageInfo();
        String support = SetupVersionText.supportBlock(appLabel(),
                versionName(info), versionCode(info), frameworkVersion(),
                agent.id(), android.os.Build.VERSION.SDK_INT);
        copyToClipboard(getString(R.string.setup_about_copy), support,
                R.string.setup_about_copied);
    }

    private void openFrameworkSource() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse(SetupVersionText.SOURCE_URL)));
        } catch (ActivityNotFoundException noBrowser) {
            Toast.makeText(this, SetupVersionText.SOURCE_URL, Toast.LENGTH_LONG).show();
        }
    }

    private void requestRunCommandPermission() {
        requestPermissions(new String[] {TermuxContract.PERMISSION_RUN_COMMAND},
                REQUEST_RUN_COMMAND);
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException missing) {
            Toast.makeText(this, R.string.setup_open_settings_failed,
                    Toast.LENGTH_LONG).show();
        }
    }

    private void openTermuxPage() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(TERMUX_FDROID)));
        } catch (ActivityNotFoundException noBrowser) {
            Toast.makeText(this, TERMUX_FDROID, Toast.LENGTH_LONG).show();
        }
    }

    private boolean diagnosticsAvailable() {
        Set<Capability> capabilities = agent == null ? null : agent.capabilities();
        return capabilities != null && capabilities.contains(Capability.DIAGNOSTICS);
    }

    private void showDiagnostics(SetupFlow.Snapshot snapshot) {
        Command last = snapshot.lastCommand();
        CommandResult result = snapshot.lastResult();
        SetupStatus status = snapshot.status();
        boolean checkIsLastResult = last != null
                && last.purpose() == Command.Purpose.CHECK && result != null;
        String checkOutput = status == null || checkIsLastResult
                ? "" : status.rawOutput();
        String commandOutput = result == null
                ? "" : ResultText.forDisplay(result, output);
        String outputText = DiagnosticsText.forTerminal(checkOutput, commandOutput,
                getString(R.string.setup_diagnostics_check_output),
                getString(R.string.setup_diagnostics_command_output));
        DiagnosticsReport report = diagnosticsReport(snapshot, outputText);

        DisplayMetrics metrics = getResources().getDisplayMetrics();
        int dialogWidth = Math.max(dp(240),
                Math.min(metrics.widthPixels - dp(32), dp(560)));
        int dialogHeightCap = SetupLayout.diagnosticsHeightCap(
                metrics.heightPixels, metrics.density);
        int terminalHeight = SetupLayout.diagnosticsTerminalHeight(
                dialogHeightCap, metrics.density);

        LinearLayout content = new LinearLayout(this);
        content.setId(R.id.setup_diagnostics_content);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackground(shape(theme.surface(), theme.border(), dp(14)));
        content.setPadding(dp(20), dp(16), dp(20), dp(8));

        TextView title = text(getString(R.string.setup_diagnostics_title), 20,
                theme.text(), true);
        content.addView(title);

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < report.sections().size(); i++) {
            addReportSection(details, report.sections().get(i), i == 0);
        }
        ScrollView detailsScroll = new ScrollView(this);
        detailsScroll.setId(R.id.setup_diagnostics_details);
        detailsScroll.addView(details);
        LinearLayout.LayoutParams detailsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        content.addView(detailsScroll, detailsParams);

        if (!isBlank(outputText)) {
            TextView outputTitle = text(report.outputTitle(),
                    14, theme.muted(), true);
            outputTitle.setAllCaps(true);
            outputTitle.setPadding(0, dp(10), 0, dp(8));
            content.addView(outputTitle);

            TerminalView outputView = new TerminalView(this);
            outputView.setId(R.id.setup_diagnostics_terminal);
            outputView.setReadOnly(true);
            outputView.setHistoryLimit(3000);
            outputView.feed(outputText);
            content.addView(outputView, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, terminalHeight));
        }

        Dialog dialog = new Dialog(this);
        Button copy = actionButton(R.id.setup_diagnostics_copy,
                getString(R.string.setup_diagnostics_copy), true,
                () -> copyDiagnostics(report));
        copy.setContentDescription(getString(R.string.setup_diagnostics_copy));
        addAction(content, copy);

        LinearLayout secondary = new LinearLayout(this);
        secondary.setOrientation(LinearLayout.HORIZONTAL);
        Button share = actionButton(R.id.setup_diagnostics_share,
                getString(R.string.setup_diagnostics_share), false,
                () -> shareDiagnostics(report));
        share.setContentDescription(getString(R.string.setup_diagnostics_share));
        LinearLayout.LayoutParams shareParams = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        shareParams.rightMargin = dp(4);
        secondary.addView(share, shareParams);

        Button close = actionButton(R.id.setup_diagnostics_close,
                getString(R.string.setup_diagnostics_close), false, dialog::dismiss);
        close.setContentDescription(getString(R.string.setup_diagnostics_close));
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        closeParams.leftMargin = dp(4);
        secondary.addView(close, closeParams);
        LinearLayout.LayoutParams secondaryParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        secondaryParams.bottomMargin = dp(8);
        content.addView(secondary, secondaryParams);

        // Measure the unconstrained content, then use that height up to the
        // existing cap. A report taller than the cap gives the metadata the
        // remaining space and its own scrollbar; the terminal keeps its fixed
        // bounded height either way.
        dialog.setContentView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        dialog.setCanceledOnTouchOutside(true);
        content.measure(View.MeasureSpec.makeMeasureSpec(
                        dialogWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(
                        0, View.MeasureSpec.UNSPECIFIED));
        int naturalHeight = content.getMeasuredHeight();
        if (naturalHeight > dialogHeightCap) {
            detailsParams.height = 0;
            detailsParams.weight = 1f;
            detailsScroll.setLayoutParams(detailsParams);
        }
        int dialogHeight = Math.max(dp(200),
                Math.min(naturalHeight, dialogHeightCap));

        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(dialogWidth, dialogHeight);
        }
    }

    private DiagnosticsReport diagnosticsReport(SetupFlow.Snapshot snapshot,
            String outputText) {
        PackageInfo info = packageInfo();

        List<DiagnosticsReport.Field> app = new ArrayList<>();
        app.add(new DiagnosticsReport.Field(
                getString(R.string.setup_about_app_label), appLabel()));
        app.add(new DiagnosticsReport.Field(
                getString(R.string.setup_about_version_label),
                SetupVersionText.appVersion(versionName(info), versionCode(info))));
        app.add(new DiagnosticsReport.Field(
                getString(R.string.setup_about_package_label), getPackageName()));
        app.add(new DiagnosticsReport.Field(
                getString(R.string.setup_diagnostics_android_api),
                Integer.toString(android.os.Build.VERSION.SDK_INT)));

        List<DiagnosticsReport.Field> framework = new ArrayList<>();
        framework.add(new DiagnosticsReport.Field(
                getString(R.string.setup_about_framework_label), frameworkVersion()));
        framework.add(new DiagnosticsReport.Field(
                getString(R.string.setup_about_recipe_label),
                getString(R.string.setup_about_recipe_value,
                        agent.id(), agent.displayName())));
        framework.add(new DiagnosticsReport.Field(
                getString(R.string.setup_about_capabilities_label),
                aboutCapabilitiesText()));

        List<DiagnosticsReport.Field> readiness = new ArrayList<>();
        String readinessSummary = "";
        if (snapshot.preflight() == null) {
            readinessSummary = getString(R.string.setup_status_not_checked);
        } else {
            for (TermuxPreflight.Result preflight : snapshot.preflight().results()) {
                readiness.add(new DiagnosticsReport.Field(
                        checkLabel(preflight.check()),
                        readinessReportValue(preflight)));
            }
        }

        List<DiagnosticsReport.Field> statusFields = new ArrayList<>();
        String statusSummary = "";
        SetupStatus status = snapshot.status();
        if (status == null) {
            statusSummary = getString(R.string.setup_status_not_checked);
        } else {
            statusFields.add(new DiagnosticsReport.Field(
                    getString(R.string.setup_diagnostics_installed_label),
                    getString(status.installed()
                            ? R.string.setup_diagnostics_yes
                            : R.string.setup_diagnostics_no)));
            if (!isBlank(status.version())) {
                statusFields.add(new DiagnosticsReport.Field(
                        getString(R.string.setup_diagnostics_version_label),
                        status.version()));
            }
            if (!isBlank(status.packageState())) {
                statusFields.add(new DiagnosticsReport.Field(
                        getString(R.string.setup_about_package_label),
                        status.packageState()));
            }
            if (!isBlank(status.runtimeState())) {
                statusFields.add(new DiagnosticsReport.Field(
                        getString(R.string.setup_diagnostics_runtime_label),
                        status.runtimeState()));
            }
            if (!isBlank(status.lastError())) {
                statusFields.add(new DiagnosticsReport.Field(
                        getString(R.string.setup_diagnostics_error_label),
                        status.lastError()));
            }
        }

        List<DiagnosticsReport.Field> lastFields = new ArrayList<>();
        String lastSummary = "";
        Command last = snapshot.lastCommand();
        CommandResult result = snapshot.lastResult();
        if (last == null) {
            lastSummary = getString(R.string.setup_diagnostics_no_command);
        } else {
            lastFields.add(new DiagnosticsReport.Field(
                    getString(R.string.setup_diagnostics_purpose_label),
                    purposeLabel(last.purpose())));
            if (!isBlank(last.label())) {
                lastFields.add(new DiagnosticsReport.Field(
                        getString(R.string.setup_diagnostics_label_label),
                        last.label()));
            }
            lastFields.add(new DiagnosticsReport.Field(
                    getString(R.string.setup_diagnostics_interactive_label),
                    getString(last.interactive()
                            ? R.string.setup_diagnostics_yes
                            : R.string.setup_diagnostics_no)));
            if (result != null) {
                if (result.exitCode() >= 0) {
                    lastFields.add(new DiagnosticsReport.Field(
                            getString(R.string.setup_diagnostics_exit_label),
                            Integer.toString(result.exitCode())));
                }
                lastFields.add(new DiagnosticsReport.Field(
                        getString(R.string.setup_diagnostics_result_label),
                        getString(result.success()
                                ? R.string.setup_success
                                : R.string.setup_failure)));
                if (!isBlank(result.error())) {
                    lastFields.add(new DiagnosticsReport.Field(
                            getString(R.string.setup_diagnostics_error_label),
                            result.error()));
                }
            }
        }

        List<DiagnosticsReport.Section> sections = new ArrayList<>();
        sections.add(new DiagnosticsReport.Section(
                getString(R.string.setup_about_app_section), "", app));
        sections.add(new DiagnosticsReport.Section(
                getString(R.string.setup_about_framework_section), "", framework));
        sections.add(new DiagnosticsReport.Section(
                getString(R.string.setup_diagnostics_readiness),
                readinessSummary, readiness));
        sections.add(new DiagnosticsReport.Section(
                getString(R.string.setup_diagnostics_status),
                statusSummary, statusFields));
        sections.add(new DiagnosticsReport.Section(
                getString(R.string.setup_diagnostics_last),
                lastSummary, lastFields));
        return new DiagnosticsReport(getString(R.string.setup_diagnostics_title),
                sections, getString(R.string.setup_diagnostics_output), outputText);
    }

    private void addReportSection(LinearLayout parent, DiagnosticsReport.Section section,
            boolean first) {
        TextView heading = text(section.title(), 12, theme.muted(), true);
        heading.setAllCaps(true);
        heading.setPadding(0, first ? 0 : dp(10), 0, dp(2));
        parent.addView(heading);
        String body = section.body();
        if (body.isEmpty()) {
            return;
        }
        TextView values = text(body, 13, theme.text(), false);
        values.setTextIsSelectable(true);
        values.setLineSpacing(0f, 1.15f);
        values.setPadding(0, 0, 0, dp(2));
        parent.addView(values);
    }

    private String readinessReportValue(TermuxPreflight.Result result) {
        StringBuilder value = new StringBuilder(stateLabel(result.state()));
        if (!result.ok()) {
            if (!isBlank(result.detail())) {
                value.append(" - ").append(result.detail());
            }
            if (!isBlank(result.remediation())) {
                value.append(' ').append(result.remediation());
            }
        }
        return value.toString();
    }

    private String purposeLabel(Command.Purpose purpose) {
        switch (purpose) {
            case INSTALL:
                return getString(R.string.setup_diagnostics_purpose_install);
            case CHECK:
                return getString(R.string.setup_diagnostics_purpose_check);
            case OPEN:
                return getString(R.string.setup_diagnostics_purpose_open);
            case UNINSTALL:
                return getString(R.string.setup_diagnostics_purpose_uninstall);
            default:
                return purpose.name();
        }
    }

    private void copyDiagnostics(DiagnosticsReport report) {
        copyToClipboard(getString(R.string.setup_diagnostics_title), report.text(),
                R.string.setup_diagnostics_copied);
    }

    private void shareDiagnostics(DiagnosticsReport report) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, report.text());
        try {
            startActivity(Intent.createChooser(send,
                    getString(R.string.setup_diagnostics_share_title)));
        } catch (ActivityNotFoundException missing) {
            Toast.makeText(this, R.string.setup_diagnostics_share_failed,
                    Toast.LENGTH_LONG).show();
        }
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.setBackground(shape(theme.surface(), theme.border(), dp(14)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(12);
        card.setLayoutParams(params);
        return card;
    }

    /**
     * The result card for a command that does not carry a parsed status.
     *
     * <p>Install, uninstall and open results keep the verdict and exit code
     * here, while a check folds both into its status card.
     */
    private void addResultSummary(LinearLayout parent, CommandResult result) {
        LinearLayout summary = card();
        addSectionTitle(summary, getString(R.string.setup_result));
        String verdictText = result.success()
                ? getString(R.string.setup_success)
                : result.error() != null
                        ? getString(R.string.setup_status_error, result.error())
                        : getString(R.string.setup_failure);
        TextView verdict = text(verdictText, 15,
                result.success() ? theme.ok() : theme.error(), true);
        summary.addView(verdict);
        if (result.exitCode() >= 0) {
            addMuted(summary, getString(R.string.setup_exit, result.exitCode()));
        }
        parent.addView(summary);
    }

    /**
     * One card for a check's parsed status and its verdict.
     *
     * <p>The status is the useful outcome of a check, so its installed state
     * replaces the generic "finished successfully" line. The version, package,
     * runtime, error and a failed exit code stay next to it instead of in a
     * second card. The card keeps the status id; the Help entry stays on the
     * persistent status cards rather than repeating its icon on the result.
     */
    private void addCheckSummary(LinearLayout parent, CommandResult result,
            SetupStatus status) {
        LinearLayout summary = card();
        summary.setId(R.id.setup_status);
        addSectionTitle(summary, getString(R.string.setup_result));

        String verdictText;
        int verdictColor;
        if (!result.success()) {
            verdictText = getString(R.string.setup_failure);
            verdictColor = theme.error();
        } else if (status.installed()) {
            verdictText = getString(R.string.setup_status_installed);
            verdictColor = theme.ok();
        } else {
            verdictText = getString(R.string.setup_status_not_installed);
            verdictColor = theme.error();
        }
        summary.addView(text(verdictText, 15, verdictColor, true));

        if (!isBlank(status.version())) {
            addMuted(summary, getString(R.string.setup_status_version, status.version()));
        }
        if (!isBlank(status.packageState())) {
            addMuted(summary, getString(R.string.setup_status_package,
                    status.packageState()));
        }
        if (!isBlank(status.runtimeState())) {
            addMuted(summary, getString(R.string.setup_status_runtime,
                    status.runtimeState()));
        }
        String error = !isBlank(status.lastError())
                ? status.lastError() : result.error();
        if (!isBlank(error)) {
            addMuted(summary, getString(R.string.setup_status_error, error));
        }
        if (!result.success() && result.exitCode() >= 0) {
            addMuted(summary, getString(R.string.setup_exit, result.exitCode()));
        }
        parent.addView(summary);
    }

    /**
     * A read-only terminal for the result page.
     *
     * <p>The replay waits for the final grid, and the caller adds it to a card
     * before that card becomes visible, so a hidden raw pane fits and wraps
     * when the toggle reveals it.
     */
    private TerminalView resultTerminal(String text) {
        TerminalView view = new TerminalView(this);
        view.setId(R.id.setup_terminal);
        view.setReadOnly(true);
        view.setHistoryLimit(3000);
        feedAfterLayout(view, text);
        return view;
    }

    private LinearLayout.LayoutParams resultTerminalParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(240));
        params.setMargins(dp(SetupLayout.RESULT_TERMINAL_SIDE_INSET_DP), 0,
                dp(SetupLayout.RESULT_TERMINAL_SIDE_INSET_DP), 0);
        return params;
    }

    /**
     * The disclosure that reveals a check's captured output.
     *
     * <p>It starts collapsed because the parsed status already answers the
     * question; the raw text is still one tap away, and Copy on the revealed
     * pane keeps using the logical result bundle.
     */
    private Button rawOutputToggle(final LinearLayout outputCard) {
        final Button toggle = actionButton(R.id.setup_raw_toggle,
                getString(R.string.setup_show_raw_output), false, () -> { });
        toggle.setOnClickListener(v -> {
            boolean reveal = outputCard.getVisibility() != View.VISIBLE;
            outputCard.setVisibility(reveal ? View.VISIBLE : View.GONE);
            toggle.setText(reveal ? R.string.setup_hide_raw_output
                    : R.string.setup_show_raw_output);
        });
        return toggle;
    }

    /**
     * The full-bleed result output card inside the capped content column.
     *
     * <p>The card spans the column while its terminal keeps the run page's 12dp
     * side margins, so both terminals get the same grid width. The title keeps
     * the readable 16dp card padding and names whether the pane holds the
     * command output or a check's raw output.
     */
    private LinearLayout resultOutputCard(final String copyText, int titleRes) {
        LinearLayout card = card();
        card.setPadding(0, dp(14), 0, dp(16));

        LinearLayout title = new LinearLayout(this);
        title.setOrientation(LinearLayout.HORIZONTAL);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(dp(16), 0, dp(8), 0);
        TextView label = text(getString(titleRes), 14, theme.muted(), true);
        label.setAllCaps(true);
        title.addView(label, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        title.addView(copyButton(copyText), new LinearLayout.LayoutParams(dp(48), dp(48)));
        card.addView(title, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return card;
    }

    /**
     * The small copy action in the OUTPUT title row.
     *
     * <p>It keeps the 48dp touch target of the old full-width button while
     * taking only the icon's width; the toast remains the confirmation, so the
     * result page does not need a status line of its own.
     */
    private ImageButton copyButton(final String text) {
        ImageButton button = new ImageButton(this);
        button.setId(R.id.setup_copy);
        button.setImageResource(R.drawable.ic_copy);
        button.setColorFilter(theme.muted());
        button.setContentDescription(getString(R.string.setup_copy_output));
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setScaleType(ImageView.ScaleType.CENTER);
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        button.setMinimumWidth(dp(48));
        button.setMinimumHeight(dp(48));
        button.setOnClickListener(v -> copyToClipboard(text));
        return button;
    }

    /**
     * Feeds a read-only terminal once it has its final grid.
     *
     * <p>{@code TerminalView} starts as an 80-column screen and a later resize
     * copies cells instead of reflowing them. Feeding the replay before layout
     * would therefore pin it to 80 columns even when the view is wider. The
     * listener runs after the size change, so the replay wraps at the same
     * columns as the live run.
     */
    private void feedAfterLayout(TerminalView view, String text) {
        view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View ignored, int left, int top, int right, int bottom,
                    int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if (right - left <= 0 || bottom - top <= 0) {
                    return;
                }
                view.removeOnLayoutChangeListener(this);
                // The first layout shrinks the initial 80x24 screen to the
                // card's row count and moves its blank top rows into history.
                // Drop them before the replay so the text starts at the real
                // first row.
                replayResult(view, text);
            }
        });
    }

    /**
     * Replays a result, then trims the pane to the rows it actually uses.
     *
     * <p>The replay runs at the 240dp maximum so the text wraps at the live
     * grid width. If the content fits in fewer rows, the shorter grid moves
     * the rows that no longer fit into history; clearing and replaying once
     * more starts the output at the real first row of the shorter pane. The
     * second replay cannot shrink it further, so this runs at most twice.
     */
    private void replayResult(final TerminalView view, final String text) {
        final String fittedText = TerminalText.trimTrailingLineBreaks(text);
        view.clear();
        view.feed(fittedText);
        fitResultHeight(view, fittedText, 3);
    }

    /**
     * Fits the pane, then replays once the shorter grid is final.
     *
     * <p>A shrink moves the rows that no longer fit into history, so the caller
     * must feed its text again after the next layout. That replay can reveal a
     * shorter content row (the first fit ran on the taller grid); repeat the fit
     * a bounded number of times so the pane settles without an unbounded layout
     * loop.
     */
    private void fitResultHeight(final TerminalView view, final String text,
            final int attemptsLeft) {
        if (attemptsLeft <= 0) {
            return;
        }
        if (!view.fitContentHeight(dp(240))) {
            // The fit API also answers false while the view has not measured
            // its cell height or layout params yet. Retry on the next
            // traversal; once the pane is right the retry is a no-op.
            view.post(() -> fitResultHeight(view, text, attemptsLeft - 1));
            return;
        }
        // setLayoutParams from this layout-change callback can be swallowed by
        // the traversal that is already finishing: the params change, but the
        // view keeps its old height and no new layout is requested. Ask for
        // one more traversal so the listener below sees the shorter grid and
        // replays the text on it.
        view.post(view::requestLayout);
        view.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View ignored, int left, int top, int right, int bottom,
                    int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if (right - left <= 0 || bottom - top <= 0) {
                    return;
                }
                view.removeOnLayoutChangeListener(this);
                view.clear();
                view.feed(text);
                fitResultHeight(view, text, attemptsLeft - 1);
            }
        });
    }

    private LinearLayout messageCard(String message) {
        LinearLayout card = card();
        TextView view = text(message, 14, theme.error(), false);
        card.addView(view);
        return card;
    }

    /**
     * The shared exact-command card used by consent and uninstall.
     *
     * <p>The command keeps its original string in a selectable monospace block
     * that scrolls inside a fixed-height window, so a 500-character installer
     * is complete without pushing the actions away. The title row carries the
     * copy action and a polite live region for its confirmation; the SHA-256 is
     * repeated on its own selectable line instead of being read out of the
     * wrapped command.
     */
    private LinearLayout commandPreviewCard(String command) {
        String value = command == null ? "" : command;
        LinearLayout card = card();
        card.setId(R.id.setup_command_card);

        LinearLayout title = new LinearLayout(this);
        title.setOrientation(LinearLayout.HORIZONTAL);
        title.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = text(getString(R.string.setup_consent_command), 14,
                theme.muted(), true);
        label.setAllCaps(true);
        title.addView(label, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView status = text(getString(R.string.setup_command_copied_status), 12,
                theme.ok(), true);
        status.setId(R.id.setup_command_copy_status);
        status.setVisibility(View.GONE);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        title.addView(status, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        ImageButton copy = commandCopyButton(value, status);
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(
                dp(48), dp(48));
        copyParams.leftMargin = dp(4);
        title.addView(copy, copyParams);
        card.addView(title, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setId(R.id.setup_command_scroll);
        scroll.setBackground(shape(theme.background(), theme.border(), dp(10)));
        scroll.setFillViewport(true);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setVerticalScrollBarEnabled(true);

        TextView commandView = mono(value);
        commandView.setId(R.id.setup_consent_command);
        commandView.setBackgroundColor(Color.TRANSPARENT);
        scroll.addView(commandView, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(SetupLayout.COMMAND_PREVIEW_HEIGHT_DP));
        scrollParams.topMargin = dp(2);
        scrollParams.bottomMargin = dp(10);
        card.addView(scroll, scrollParams);

        String sha = CommandText.sha256(value);
        if (sha != null) {
            LinearLayout checksum = new LinearLayout(this);
            checksum.setOrientation(LinearLayout.VERTICAL);
            TextView shaLabel = text(getString(R.string.setup_command_sha_label), 12,
                    theme.muted(), true);
            shaLabel.setId(R.id.setup_command_sha_label);
            shaLabel.setContentDescription(
                    getString(R.string.setup_command_sha_description));
            checksum.addView(shaLabel);
            TextView shaValue = text(sha, 13, theme.text(), false);
            shaValue.setTypeface(Typeface.MONOSPACE);
            shaValue.setTextIsSelectable(true);
            shaValue.setId(R.id.setup_command_sha);
            shaValue.setPadding(0, dp(2), 0, 0);
            checksum.addView(shaValue);
            card.addView(checksum);
        }
        return card;
    }

    /**
     * The copy icon in the command card's title row.
     *
     * <p>The toast confirms the copy visually, while the status label is a
     * polite live region so TalkBack announces the same state.
     */
    private ImageButton commandCopyButton(final String command, final TextView status) {
        ImageButton button = new ImageButton(this);
        button.setId(R.id.setup_command_copy);
        button.setImageResource(R.drawable.ic_copy);
        button.setColorFilter(theme.muted());
        button.setContentDescription(getString(R.string.setup_command_copy));
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setScaleType(ImageView.ScaleType.CENTER);
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        button.setMinimumWidth(dp(48));
        button.setMinimumHeight(dp(48));
        button.setOnClickListener(v -> {
            copyToClipboard(getString(R.string.setup_consent_command), command,
                    R.string.setup_command_copied);
            status.setVisibility(View.VISIBLE);
            status.announceForAccessibility(getString(R.string.setup_command_copied));
        });
        return button;
    }

    /**
     * Renders each source as a repository link with the URL as secondary text.
     *
     * <p>The row itself is the 48dp target. A source without a URL stays plain
     * text, because some recipes use the source list for a short disclosure.
     */
    private void addSources(LinearLayout parent, List<String> sources) {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setId(R.id.setup_sources);
        for (String value : sources) {
            CommandText.Source source = CommandText.source(value);
            if (!source.hasUrl()) {
                TextView plain = text(source.text(), 13, theme.muted(), false);
                plain.setPadding(0, dp(4), 0, dp(8));
                list.addView(plain);
                continue;
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setId(R.id.setup_source_link);
            row.setPadding(0, dp(4), 0, dp(10));
            row.setMinimumHeight(dp(48));
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(sourceDescription(source));
            row.setOnClickListener(v -> openSource(source.url()));

            TextView label = text(source.label(), 15, theme.accent(), true);
            label.setPaintFlags(label.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
            label.setPadding(0, dp(4), 0, dp(2));
            row.addView(label);

            TextView url = text(source.url(), 12, theme.muted(), false);
            url.setId(R.id.setup_source_url);
            row.addView(url);

            if (!isBlank(source.detail())) {
                TextView detail = text(source.detail(), 12, theme.muted(), false);
                detail.setPadding(0, dp(4), 0, 0);
                row.addView(detail);
            }
            list.addView(row, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        parent.addView(list, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private String sourceDescription(CommandText.Source source) {
        String description = getString(R.string.setup_source_open,
                source.label(), source.url());
        return isBlank(source.detail()) ? description
                : description + ". " + source.detail();
    }

    private void openSource(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException noBrowser) {
            Toast.makeText(this, url, Toast.LENGTH_LONG).show();
        }
    }

    private void addSectionTitle(LinearLayout parent, String title) {
        TextView view = text(title, 14, theme.muted(), true);
        view.setAllCaps(true);
        view.setPadding(0, 0, 0, dp(8));
        parent.addView(view);
    }

    private void addSectionTitle(LinearLayout parent, String title, int infoId,
            SetupHelp topic) {
        addSectionTitle(parent, title, 0, infoId, topic);
    }

    private void addSectionTitle(LinearLayout parent, String title, int titleId,
            int infoId, SetupHelp topic) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView view = text(title, 14, theme.muted(), true);
        view.setAllCaps(true);
        if (titleId != 0) {
            view.setId(titleId);
        }
        row.addView(view, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(infoButton(infoId, topic), new LinearLayout.LayoutParams(
                dp(48), dp(48)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        parent.addView(row, params);
    }

    private void addBody(LinearLayout parent, String body) {
        TextView view = text(body, 15, theme.muted(), false);
        view.setPadding(0, dp(2), 0, dp(14));
        parent.addView(view);
    }

    private void addMuted(LinearLayout parent, String text) {
        TextView view = text(text, 13, theme.muted(), false);
        view.setPadding(0, dp(4), 0, 0);
        parent.addView(view);
    }

    private TextView mono(String value) {
        TextView view = new TextView(this);
        view.setText(value == null ? "" : value);
        view.setTypeface(Typeface.MONOSPACE);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        view.setTextColor(theme.text());
        view.setTextIsSelectable(true);
        view.setPadding(dp(12), dp(10), dp(12), dp(10));
        view.setLineSpacing(0f, 1.15f);
        return view;
    }

    private TextView text(String value, float sizeSp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value == null ? "" : value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT_BOLD);
        }
        view.setLineSpacing(0f, 1.12f);
        return view;
    }

    private Button actionButton(int id, String label, boolean primary, Runnable action) {
        Button button = new Button(this);
        if (id != 0) {
            button.setId(id);
        }
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        button.setTextColor(primary ? theme.onAccent() : theme.text());
        button.setBackground(shape(primary ? theme.accent() : theme.surface(),
                primary ? theme.accent() : theme.border(), dp(12)));
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setPadding(dp(16), dp(10), dp(16), dp(10));
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private Button textActionButton(int id, String label, Runnable action) {
        Button button = new Button(this);
        if (id != 0) {
            button.setId(id);
        }
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        button.setTextColor(theme.accent());
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setPadding(dp(8), 0, dp(8), 0);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private void setActionEnabled(View view, boolean enabled) {
        view.setEnabled(enabled);
        view.setClickable(enabled);
        view.setAlpha(enabled ? 1f : 0.5f);
    }

    private void addAction(LinearLayout parent, Button button) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        parent.addView(button, params);
    }

    /**
     * A single action and its group info.
     *
     * <p>Only pages with one action group use this helper, for example Tools;
     * Setup groups the info on their section title instead.
     */
    private void addActionWithInfo(LinearLayout parent, Button button, int infoId,
            SetupHelp topic) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(button, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(
                dp(48), dp(48));
        infoParams.leftMargin = dp(8);
        row.addView(infoButton(infoId, topic), infoParams);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        parent.addView(row, params);
    }

    private GradientDrawable shape(int fill, int stroke, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(radius);
        if (Color.alpha(stroke) != 0) {
            shape.setStroke(Math.max(1, dp(1)), stroke);
        }
        return shape;
    }

    private int dp(int value) {
        return SetupLayout.px(value, getResources().getDisplayMetrics().density);
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private enum Destination {
        OVERVIEW,
        SETUP,
        PIPELINE,
        READINESS_DETAILS,
        STATUS_DETAILS,
        HOST_CHECK,
        TOOLS,
        HELP,
        ABOUT
    }

    private static final class Page {
        final View root;
        final LinearLayout column;

        Page(View root, LinearLayout column) {
            this.root = root;
            this.column = column;
        }
    }

    /** A full-screen flow page whose action bar sits outside the page scroll. */
    private static final class FlowPage {
        final LinearLayout root;
        final ScrollView scroll;
        final LinearLayout column;
        final LinearLayout actions;

        FlowPage(LinearLayout root, ScrollView scroll, LinearLayout column,
                LinearLayout actions) {
            this.root = root;
            this.scroll = scroll;
            this.column = column;
            this.actions = actions;
        }
    }

    private static final class Retained {
        final SetupFlow flow;
        final SetupAgent agent;
        final StringBuilder output;

        Retained(SetupFlow flow, SetupAgent agent, StringBuilder output) {
            this.flow = flow;
            this.agent = agent;
            this.output = output;
        }
    }
}
