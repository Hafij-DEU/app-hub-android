package com.hafij.apphub;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.text.util.Linkify;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The one screen, laid out by width:
 * under 600 dp (phones) a bottom bar and one column; from 600 dp (tablets) a side rail and as many
 * columns as fit; from 900 dp (landscape tablets, desktop windows) also a details pane.
 */
public final class MainActivity extends Activity implements InstallQueue.Listener {
    /** True while the activity is started; install confirmations open directly then. */
    static volatile boolean visible;
    /** Extra of a tapped notification: open the Updates section. */
    static final String OPEN_UPDATES = "updates";

    private static final int RAIL_FROM = 600, PANE_FROM = 900, PANE_WIDTH = 380, RAIL_WIDTH = 84;
    /** Narrowest app card; more columns are added while each stays at least this wide. */
    private static final int CARD_MIN = 270;
    private static final int APPS = 0, UPDATES = 1, SETTINGS = 2;
    private static final int ALL = 0, INSTALLED = 1, NOT_INSTALLED = 2;
    private static final String[] SECTIONS = {"Apps", "Updates", "Settings"};
    private static final int[] SECTION_ICONS =
            {R.drawable.ic_apps, R.drawable.ic_updates, R.drawable.ic_settings};
    private static final String[] FILTERS = {"All", "Installed", "Not installed"};

    // The list outlives the activity, so turning the screen does not check everything again.
    private static final ExecutorService bg = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static List<AppEntry> apps;
    private static boolean checking;
    /** The activity on screen; a check that ends after a rotation reports to the new one. */
    private static MainActivity current;

    private Ui ui;
    private int widthDp;
    private boolean pane;

    private int section = APPS, filter = ALL;
    private String query = "";
    private String selectedId;

    private TextView title;
    private ImageButton addButton;
    private View searchBox;
    private EditText searchField;
    private HorizontalScrollView chipScroll;
    private LinearLayout chips, content, nav, paneBox;
    private ScrollView scroll, paneScroll;

    private Dialog sheet;
    /** The details inside {@link #sheet}; null when the sheet shows something else. */
    private LinearLayout sheetDetails;
    private boolean whatsNewOpen, offerOpen;
    /** "Check now" was tapped: say what the check found. */
    private static boolean asked;
    /** The update to start once Android allows installs (its Settings screen is open). */
    private static Runnable afterPermission;

    /** Views showing an install's progress, updated in place while a download runs. */
    private static final class Progress {
        final TextView label;
        final ProgressBar bar;

        Progress(TextView label, ProgressBar bar) {
            this.label = label;
            this.bar = bar;
        }
    }

    private final Map<String, List<Progress>> progress = new HashMap<>();
    private String renderedQueue = "";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        current = this;
        ui = new Ui(this);
        widthDp = getResources().getConfiguration().screenWidthDp;
        pane = widthDp >= PANE_FROM;
        boolean showNews = WhatsNew.noteLaunch(this);
        DeviceCount.start(this);
        if (state != null) {
            section = state.getInt("section");
            filter = state.getInt("filter");
            query = state.getString("query", "");
            selectedId = state.getString("selected");
            showNews |= state.getBoolean("news");
        } else if (getIntent().getBooleanExtra(OPEN_UPDATES, false)) {
            section = UPDATES;
        }
        boolean first = apps == null;
        if (first) apps = Catalog.load(this);

        systemBars();
        setContentView(shell());
        UpdateJob.schedule(this);
        if (Build.VERSION.SDK_INT >= 33 && state == null
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        showSection(section);
        if (first) refresh();
        AppEntry open = find(selectedId);
        if (showNews) whatsNew();
        else if (state != null && state.getBoolean("offer")) offerUpdate(true);
        else if (state != null && state.getBoolean("details") && open != null) details(open);
    }

    /** Also when a sheet or dialog over this screen closed: the pop-up for a new version waits for that. */
    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) offerUpdate(false);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("section", section);
        out.putInt("filter", filter);
        out.putString("query", query);
        out.putString("selected", selectedId);
        out.putBoolean("details", sheetDetails != null);
        out.putBoolean("news", whatsNewOpen);
        out.putBoolean("offer", offerOpen);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra(OPEN_UPDATES, false)) showSection(UPDATES);
    }

    @Override
    protected void onStart() {
        super.onStart();
        visible = true;
        InstallQueue.setListener(this);
        render();
        if (afterPermission != null) {
            Runnable update = afterPermission;
            afterPermission = null;
            UpdateOffer.waiting(this, null);
            if (getPackageManager().canRequestPackageInstalls()) update.run();
            render();
        }
        if (!checking && System.currentTimeMillis() - Settings.lastCheck(this) > 10 * 60 * 1000L) refresh();
    }

    @Override
    protected void onStop() {
        // After a rotation the new activity has already started; leave its registration alone.
        if (current == this) {
            visible = false;
            InstallQueue.setListener(null);
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (sheet != null) {
            sheet.setOnDismissListener(null);
            sheet.dismiss();
        }
        if (current == this) current = null;
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (section != APPS) showSection(APPS);
        else if (!query.isEmpty()) clearSearch();
        else super.onBackPressed();
    }

    @Override
    public void onQueueChanged() {
        // A download reports every percent: only rebuild when an install starts, ends or fails.
        if (queueState().equals(renderedQueue)) {
            for (Map.Entry<String, List<Progress>> p : progress.entrySet()) {
                InstallQueue.Status st = InstallQueue.status.get(p.getKey());
                if (st == null) continue;
                for (Progress v : p.getValue()) show(v, st);
            }
            return;
        }
        render();
    }

    private static String queueState() {
        StringBuilder b = new StringBuilder();
        for (AppEntry e : apps) {
            InstallQueue.Status st = InstallQueue.status.get(e.id);
            if (st != null) b.append(e.id).append(st.active ? "+" : "-").append(';');
        }
        return b.toString();
    }

    private void refresh() {
        if (checking) return;
        checking = true;
        render();
        Context app = getApplicationContext();
        bg.execute(() -> {
            List<AppEntry> fresh = Catalog.load(app);
            Updates.checkAll(app, fresh);
            List<AppEntry> pending = new ArrayList<>();
            for (AppEntry e : fresh) if (e.hasUpdate()) pending.add(e);
            Notify.updates(app, pending);
            main.post(() -> {
                InstallQueue.status.values().removeIf(st -> !st.active);
                apps = fresh;
                checking = false;
                if (current == null) return;
                current.render();
                if (current.resumeUpdate()) return;
                if (asked) current.checkedNow();
                else current.offerUpdate(false);
            });
        });
    }

    // ---- a new version of Reefora Hub itself --------------------------------------------------

    private static AppEntry self() {
        for (AppEntry e : apps) if (e.self) return e;
        return null;
    }

    private void checkNow() {
        asked = true;
        toast("Checking…");
        refresh();
    }

    private void checkedNow() {
        asked = false;
        AppEntry e = self();
        if (e != null && e.hasUpdate()) offerUpdate(true);
        else if (e == null || e.release == null || e.staleNote != null) toast("The check failed. Try again later.");
        else toast("Reefora Hub is up to date");
    }

    /** Goes on with an update when Android ended the app while its install permission was given. */
    private boolean resumeUpdate() {
        if (afterPermission != null) return false; // this process still has it: see onStart
        AppEntry e = self();
        boolean waited = UpdateOffer.takeWaiting(this, e == null || !e.hasUpdate() ? null : e.release.version);
        if (!waited || !getPackageManager().canRequestPackageInstalls()
                || !UpdateOffer.canInstall(e.repo, e.asset.url, e.asset.sha256)) return false;
        asked = false;
        showSection(UPDATES);
        InstallQueue.enqueue(this, e);
        return true;
    }

    /** The pop-up for a new version: by itself once a day while nothing else is open, or when asked for. */
    private void offerUpdate(boolean now) {
        AppEntry e = self();
        if (e == null || !e.hasUpdate() || InstallQueue.queued(e.id)) return;
        // The version shown is the one installed, also when a check runs meanwhile.
        AppEntry.Asset asset = e.asset, sums = e.sums;
        String version = e.release.version, tag = e.release.tag;
        if (!now && (checking || sheet != null || !hasWindowFocus() || !UpdateOffer.enabled(this) || !UpdateOffer.due(this, version))) return;
        UpdateOffer.shown(this, version);

        LinearLayout box = ui.column();
        box.setPadding(ui.dp(24), ui.dp(4), ui.dp(24), ui.dp(24));
        box.addView(ui.text("You have " + e.installedVersion + ".", 15, ui.sub));
        for (String line : UpdateOffer.notes(e.release.body)) {
            box.addView(ui.text("•  " + line, 15, ui.text), ui.below(Ui.MATCH, Ui.WRAP, 8));
        }
        boolean direct = UpdateOffer.canInstall(e.repo, asset.url, asset.sha256);
        Button go = ui.button(direct ? "Update" : "Open download page", true);
        go.setOnClickListener(v -> {
            sheet.dismiss();
            if (!direct) {
                browse(UpdateOffer.page(e.repo, tag));
                return;
            }
            showSection(UPDATES); // shows the download
            // Without Android's permission its screen opens first; the update goes on after it.
            Context app = getApplicationContext();
            Runnable update = () -> InstallQueue.enqueue(app, e, asset, sums);
            if (canInstall()) update.run();
            else {
                afterPermission = update;
                UpdateOffer.waiting(this, version);
            }
        });
        box.addView(go, ui.below(Ui.MATCH, Ui.WRAP, 20));
        LinearLayout more = new LinearLayout(this);
        Button skip = ui.button("Skip this version", false);
        skip.setOnClickListener(v -> {
            UpdateOffer.skip(this, version);
            sheet.dismiss();
        });
        more.addView(skip, Ui.fill());
        Button later = ui.button("Later", false);
        later.setOnClickListener(v -> sheet.dismiss());
        LinearLayout.LayoutParams lp = Ui.fill();
        lp.setMarginStart(ui.dp(10));
        more.addView(later, lp);
        box.addView(more, ui.below(Ui.MATCH, Ui.WRAP, 10));
        sheetDetails = null;
        openSheet("Reefora Hub " + version + " is available", box);
        offerOpen = true;
    }

    private static AppEntry find(String id) {
        if (id != null) for (AppEntry e : apps) if (e.id.equals(id)) return e;
        return null;
    }

    private static List<AppEntry> pending() {
        List<AppEntry> list = new ArrayList<>();
        for (AppEntry e : apps) if (e.hasUpdate()) list.add(e);
        return list;
    }

    // ---- frame: top bar, navigation, list, details pane ---------------------------------------

    @SuppressWarnings("deprecation")
    private void systemBars() {
        boolean rail = widthDp >= RAIL_FROM;
        if (Build.VERSION.SDK_INT >= 27) getWindow().setNavigationBarColor(rail ? ui.bg : ui.card);
        if (ui.night) return;
        if (Build.VERSION.SDK_INT >= 30) {
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getDecorView().post(() -> {
                WindowInsetsController c = getWindow().getInsetsController();
                if (c != null) c.setSystemBarsAppearance(light, light);
            });
        } else {
            int f = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 27) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            getWindow().getDecorView().setSystemUiVisibility(f);
        }
    }

    private View shell() {
        boolean rail = widthDp >= RAIL_FROM;
        int side = ui.dp(rail ? 20 : 14);

        LinearLayout top = ui.row();
        top.setPadding(side + ui.dp(4), ui.dp(8), side - ui.dp(6), 0);
        title = ui.heading("Reefora Hub", rail ? 28 : 24);
        top.addView(title, Ui.fill());
        addButton = ui.iconButton(R.drawable.ic_add, "Add app");
        addButton.setOnClickListener(v -> addApp());
        top.addView(addButton);
        ImageButton check = ui.iconButton(R.drawable.ic_refresh, "Check for updates");
        check.setOnClickListener(v -> refresh());
        top.addView(check);

        LinearLayout tools = ui.column();
        tools.setPadding(side, ui.dp(4), side, 0);
        searchBox = searchBox();
        LinearLayout.LayoutParams sp = Ui.lp(rail ? ui.dp(Math.min(520, widthDp - RAIL_WIDTH - 48)) : Ui.MATCH, Ui.WRAP);
        if (pane) sp.width = Ui.MATCH;
        tools.addView(searchBox, sp);
        chips = ui.row();
        chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.addView(chips);
        tools.addView(chipScroll, ui.below(Ui.MATCH, Ui.WRAP, 4));

        content = ui.column();
        content.setPadding(side, ui.dp(4), side, ui.dp(24));
        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.addView(content);

        LinearLayout body = ui.column();
        body.addView(top);
        body.addView(tools);
        body.addView(scroll, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));

        nav = new LinearLayout(this);
        nav.setOrientation(rail ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);

        LinearLayout root = new LinearLayout(this);
        root.setBackgroundColor(ui.bg);
        root.setFitsSystemWindows(true);
        // Keeps the keyboard closed until the search box is tapped.
        root.setFocusableInTouchMode(true);
        if (rail) {
            nav.setPadding(ui.dp(8), ui.dp(12), ui.dp(8), ui.dp(12));
            ScrollView navScroll = new ScrollView(this); // short landscape phones
            navScroll.addView(nav);
            root.addView(navScroll, Ui.lp(ui.dp(RAIL_WIDTH), Ui.MATCH));
            root.addView(body, new LinearLayout.LayoutParams(0, Ui.MATCH, 1));
        } else {
            root.setOrientation(LinearLayout.VERTICAL);
            nav.setBackgroundColor(ui.card);
            nav.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6));
            root.addView(body, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
            root.addView(nav, Ui.lp(Ui.MATCH, Ui.WRAP));
        }
        if (pane) {
            paneBox = ui.column();
            paneBox.setPadding(ui.dp(24), ui.dp(24), ui.dp(24), ui.dp(24));
            ScrollView ps = paneScroll = new ScrollView(this);
            ps.setFillViewport(true);
            ps.setBackground(ui.shape(ui.card, 28));
            ps.setClipToOutline(true);
            ps.addView(paneBox);
            LinearLayout.LayoutParams pp = Ui.lp(ui.dp(PANE_WIDTH), Ui.MATCH);
            pp.setMargins(0, ui.dp(12), ui.dp(16), ui.dp(16));
            root.addView(ps, pp);
        }
        return root;
    }

    private View searchBox() {
        LinearLayout box = ui.row();
        box.setBackground(ui.shape(ui.card, 24));
        box.setPadding(ui.dp(16), 0, 0, 0);
        box.setMinimumHeight(ui.dp(Ui.TOUCH));
        ImageView glass = new ImageView(this);
        glass.setImageResource(R.drawable.ic_search);
        glass.setImageTintList(ColorStateList.valueOf(ui.sub));
        box.addView(glass, Ui.lp(ui.dp(22), ui.dp(22)));

        searchField = new EditText(this);
        searchField.setHint("Search apps");
        searchField.setHintTextColor(ui.sub);
        searchField.setTextColor(ui.text);
        searchField.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        searchField.setSingleLine(true);
        searchField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchField.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        searchField.setBackground(null);
        searchField.setPadding(ui.dp(12), 0, ui.dp(8), 0);
        searchField.setMinHeight(ui.dp(Ui.TOUCH));
        searchField.setText(query);
        ImageButton clear = ui.iconButton(R.drawable.ic_close, "Clear search");
        clear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
        clear.setOnClickListener(v -> clearSearch());
        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int n) {}

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int n) {}

            @Override
            public void afterTextChanged(Editable s) {
                String q = s.toString();
                if (q.equals(query)) return;
                query = q;
                clear.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
                render();
            }
        });
        // The text is saved as part of our own state.
        searchField.setSaveEnabled(false);
        box.addView(searchField, Ui.fill());
        box.addView(clear);
        return box;
    }

    private void clearSearch() {
        searchField.setText("");
    }

    private void showSection(int s) {
        section = s;
        title.setText(s == APPS ? "Reefora Hub" : SECTIONS[s]);
        int tools = s == APPS ? View.VISIBLE : View.GONE;
        searchBox.setVisibility(tools);
        chipScroll.setVisibility(tools);
        addButton.setVisibility(tools);
        if (pane) paneScroll.setVisibility(s == SETTINGS ? View.GONE : View.VISIBLE);
        content.removeAllViews();
        if (s == SETTINGS) settings();
        render();
        scroll.scrollTo(0, 0);
    }

    private void renderNav() {
        int updates = pending().size();
        nav.removeAllViews();
        boolean rail = widthDp >= RAIL_FROM;
        for (int i = 0; i < SECTIONS.length; i++) {
            int target = i;
            boolean on = i == section;
            LinearLayout item = ui.column();
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(ui.dp(60));
            item.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
            item.setBackground(ui.pressable(ui.shape(Color.TRANSPARENT, 18), 18));

            FrameLayout pill = new FrameLayout(this);
            if (on) pill.setBackground(ui.shape(ui.accentSoft, 16));
            ImageView icon = new ImageView(this);
            icon.setImageResource(SECTION_ICONS[i]);
            icon.setImageTintList(ColorStateList.valueOf(on ? ui.accent : ui.sub));
            pill.addView(icon, new FrameLayout.LayoutParams(ui.dp(24), ui.dp(24), Gravity.CENTER));
            if (i == UPDATES && updates > 0) {
                TextView badge = ui.text(String.valueOf(updates), 11, Color.WHITE, true);
                badge.setGravity(Gravity.CENTER);
                badge.setMinWidth(ui.dp(18));
                badge.setPadding(ui.dp(5), 0, ui.dp(5), 0);
                badge.setBackground(ui.shape(0xFFD32F2F, 10));
                pill.addView(badge, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.TOP | Gravity.END));
            }
            item.addView(pill, Ui.lp(ui.dp(60), ui.dp(32)));
            TextView label = ui.text(SECTIONS[i], 13, on ? ui.accent : ui.sub, on);
            label.setSingleLine(true);
            label.setGravity(Gravity.CENTER);
            item.addView(label, ui.below(Ui.MATCH, Ui.WRAP, 2));

            item.setSelected(on);
            item.setContentDescription(SECTIONS[i] + (i == UPDATES && updates > 0 ? ", " + updates + " available" : ""));
            item.setOnClickListener(v -> {
                if (section != target) showSection(target);
                else scroll.smoothScrollTo(0, 0);
            });
            LinearLayout.LayoutParams lp = rail ? Ui.lp(Ui.MATCH, Ui.WRAP) : Ui.fill();
            if (rail) lp.bottomMargin = ui.dp(8);
            nav.addView(item, lp);
        }
    }

    // ---- lists --------------------------------------------------------------------------------

    private void render() {
        for (AppEntry e : apps) Updates.refreshInstalled(this, e);
        progress.clear();
        renderedQueue = queueState();
        renderNav();
        // Settings holds a text field; it is built once when opened.
        if (section != SETTINGS) {
            content.removeAllViews();
            if (!getPackageManager().canRequestPackageInstalls()) add(permissionCard());
            if (section == UPDATES) updatesPage();
            else appsPage();
        }
        renderDetails();
    }

    private void add(View v) {
        content.addView(v, ui.below(Ui.MATCH, Ui.WRAP, 10));
    }

    private void appsPage() {
        renderChips();
        if (checking || !pending().isEmpty()) add(banner());
        List<AppEntry> shown = new ArrayList<>();
        String q = query.trim().toLowerCase(Locale.ROOT);
        for (AppEntry e : apps) {
            if (filter == INSTALLED && !e.installed() || filter == NOT_INSTALLED && e.installed()) continue;
            // The id holds the name an app had before, so searching for that still works.
            if (!q.isEmpty() && !(e.name + " " + e.id + " " + e.repo).toLowerCase(Locale.ROOT).contains(q)) continue;
            shown.add(e);
        }
        if (shown.isEmpty()) {
            empty(q.isEmpty() ? "No apps here" : "No app matches \"" + query.trim() + "\"",
                    q.isEmpty() ? "Try another filter." : "Check the spelling, or add an app with +.");
        } else {
            grid(shown);
        }
        TextView foot = ui.text("Updates of apps installed through Reefora Hub go through without a dialog on Android 12+. "
                + "The first install of each app asks once.", 13, ui.sub);
        foot.setPadding(ui.dp(8), ui.dp(10), ui.dp(8), 0);
        add(foot);
    }

    private void updatesPage() {
        add(banner());
        List<AppEntry> shown = new ArrayList<>();
        for (AppEntry e : apps) {
            if (e.hasUpdate() || InstallQueue.status.containsKey(e.id)) shown.add(e);
        }
        if (!shown.isEmpty()) grid(shown);
        List<String> failed = new ArrayList<>();
        for (AppEntry e : apps) if (e.error != null && e.release == null) failed.add(e.name + ": " + e.error);
        if (!checking && !failed.isEmpty()) {
            LinearLayout card = ui.card();
            card.addView(ui.heading("Could not check", 16));
            TextView t = ui.text(TextUtils.join("\n", failed), 14, ui.sub);
            t.setPadding(0, ui.dp(4), 0, 0);
            card.addView(t);
            add(card);
        }
    }

    private void empty(String head, String text) {
        LinearLayout box = ui.column();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(ui.dp(24), ui.dp(48), ui.dp(24), ui.dp(48));
        TextView h = ui.heading(head, 18);
        h.setGravity(Gravity.CENTER);
        box.addView(h);
        TextView t = ui.text(text, 14, ui.sub);
        t.setGravity(Gravity.CENTER);
        box.addView(t, ui.below(Ui.WRAP, Ui.WRAP, 4));
        add(box);
    }

    private void renderChips() {
        chips.removeAllViews();
        int installed = 0;
        for (AppEntry e : apps) if (e.installed()) installed++;
        int[] counts = {apps.size(), installed, apps.size() - installed};
        for (int i = 0; i < FILTERS.length; i++) {
            int target = i;
            boolean on = i == filter;
            TextView chip = ui.text(FILTERS[i] + "  " + counts[i], 14, on ? ui.onAccent : ui.text, on);
            chip.setGravity(Gravity.CENTER);
            chip.setMinHeight(ui.dp(40));
            chip.setPadding(ui.dp(16), 0, ui.dp(16), 0);
            GradientDrawable g = ui.shape(on ? ui.accent : ui.card, 20);
            chip.setBackground(ui.pressable(g, 20));
            chip.setSelected(on);
            chip.setContentDescription(FILTERS[i] + ", " + counts[i] + " apps");
            chip.setOnClickListener(v -> {
                filter = target;
                render();
            });
            LinearLayout.LayoutParams lp = Ui.lp(Ui.WRAP, Ui.WRAP);
            lp.setMarginEnd(ui.dp(8));
            lp.topMargin = lp.bottomMargin = ui.dp(4);
            chips.addView(chip, lp);
        }
    }

    /** Cards in as many equal columns as fit; larger text means fewer columns. */
    private void grid(List<AppEntry> list) {
        int width = widthDp - (widthDp >= RAIL_FROM ? RAIL_WIDTH + 40 : 28) - (pane ? PANE_WIDTH + 16 : 0);
        float scale = Math.max(1, getResources().getConfiguration().fontScale);
        int cols = Math.max(1, (int) ((width + 12) / (CARD_MIN * scale + 12)));
        for (int i = 0; i < list.size(); i += cols) {
            LinearLayout row = new LinearLayout(this);
            row.setBaselineAligned(false);
            for (int k = 0; k < cols; k++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.MATCH, 1);
                if (k > 0) lp.setMarginStart(ui.dp(12));
                row.addView(i + k < list.size() ? appCard(list.get(i + k), cols > 1) : new View(this), lp);
            }
            add(row);
        }
    }

    private View permissionCard() {
        LinearLayout card = ui.card();
        card.addView(ui.heading("Allow Reefora Hub to install apps", 17));
        card.addView(ui.text("Android asks for this once. Without it Reefora Hub can only download.", 14, ui.sub),
                ui.below(Ui.MATCH, Ui.WRAP, 4));
        Button b = ui.button("Allow", true);
        b.setOnClickListener(v -> openInstallPermission());
        card.addView(b, ui.below(Ui.WRAP, Ui.WRAP, 10));
        return card;
    }

    private View banner() {
        List<AppEntry> pending = pending();
        LinearLayout card = ui.card();
        card.setBackground(ui.shape(ui.accentSoft, 20));
        LinearLayout row = ui.row();
        card.addView(row);
        String head, sub;
        if (checking) {
            head = "Checking for updates…";
            sub = apps.size() + " apps";
            row.addView(new ProgressBar(this), Ui.lp(ui.dp(32), ui.dp(32)));
        } else {
            boolean none = pending.isEmpty();
            ImageView icon = new ImageView(this);
            icon.setImageResource(none ? R.drawable.ic_check : R.drawable.ic_updates);
            icon.setImageTintList(ColorStateList.valueOf(ui.accent));
            row.addView(icon, Ui.lp(ui.dp(32), ui.dp(32)));
            if (none) {
                head = "Everything is up to date";
                long last = Settings.lastCheck(this);
                sub = last == 0 ? "" : "Checked " + DateUtils.getRelativeTimeSpanString(last,
                        System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
            } else {
                head = pending.size() == 1 ? "1 update available" : pending.size() + " updates available";
                List<String> names = new ArrayList<>();
                for (AppEntry e : pending) names.add(e.name);
                sub = TextUtils.join(", ", names);
            }
        }
        LinearLayout texts = ui.column();
        texts.setPadding(ui.dp(14), 0, ui.dp(8), 0);
        texts.addView(ui.heading(head, 18));
        if (!sub.isEmpty()) texts.addView(ui.text(sub, 14, ui.sub));
        row.addView(texts, Ui.fill());
        if (!checking) {
            Button b = ui.button(pending.isEmpty() ? "Check now" : "Update all", true);
            if (pending.isEmpty()) {
                b.setOnClickListener(v -> refresh());
            } else {
                b.setEnabled(!InstallQueue.busy());
                b.setAlpha(b.isEnabled() ? 1 : 0.5f);
                b.setOnClickListener(v -> updateAll(pending));
            }
            placeAction(card, row, b);
        }
        return card;
    }

    /** Beside the text, or below it across the full width when large text needs the room. */
    private void placeAction(LinearLayout card, LinearLayout row, Button b) {
        Configuration conf = getResources().getConfiguration();
        if (conf.fontScale > 1.25f || widthDp < 340) card.addView(b, ui.below(Ui.MATCH, Ui.WRAP, 10));
        else row.addView(b, Ui.lp(Ui.WRAP, Ui.WRAP));
    }

    /** {@code tight}: beside other cards, so save width for the name. */
    private View appCard(AppEntry e, boolean tight) {
        InstallQueue.Status st = InstallQueue.status.get(e.id);
        LinearLayout card = ui.card();
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setMinimumHeight(ui.dp(88));
        GradientDrawable g = ui.shape(ui.card, 20);
        if (pane && e.id.equals(selectedId)) g.setStroke(ui.dp(2), ui.accent);
        card.setBackground(ui.pressable(g, 20));

        LinearLayout row = ui.row();
        card.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP));
        int size = ui.dp(tight ? 46 : 52);
        row.addView(icon(e, 24), Ui.lp(size, size));
        if (tight) card.setPadding(ui.dp(14), ui.dp(14), ui.dp(12), ui.dp(14));

        LinearLayout texts = ui.column();
        texts.setPadding(ui.dp(tight ? 12 : 14), 0, ui.dp(tight ? 6 : 8), 0);
        TextView name = ui.text(e.name, 17, ui.text, true);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(name);
        TextView status = status(e, st, 14);
        status.setMaxLines(3);
        status.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(status, ui.below(Ui.MATCH, Ui.WRAP, 2));
        if (e.staleNote != null && st == null) texts.addView(ui.text(e.staleNote, 12, ui.sub));
        row.addView(texts, Ui.fill());

        Button action = actionButton(e, st);
        if (action != null && tight) {
            action.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
            action.setMinWidth(ui.dp(76));
            action.setMinimumWidth(ui.dp(76));
        }
        if (action != null) placeAction(card, row, action);
        if (st != null && st.active) card.addView(progressBar(e, st, status), ui.below(Ui.MATCH, ui.dp(6), 10));

        card.setContentDescription(e.name + ", " + status.getText());
        card.setOnClickListener(v -> details(e));
        return card;
    }

    private TextView status(AppEntry e, InstallQueue.Status st, int sp) {
        String latest = e.release != null ? e.release.version : null;
        if (st != null && st.active) return ui.text(st.text, sp, ui.accent);
        if (st != null && st.error != null) return ui.text(st.error, sp, ui.bad);
        if (e.error != null && e.release == null) {
            return ui.text(e.installed() ? e.installedVersion + " · " + e.error : e.error, sp, ui.bad);
        }
        if (e.hasUpdate()) return ui.text(e.installedVersion + "  →  " + latest, sp, ui.accent);
        if (e.installed()) return ui.text(e.installedVersion + (latest != null ? " · Up to date" : ""), sp, ui.good);
        return ui.text(latest != null ? "Not installed · " + latest : "Not installed", sp, ui.sub);
    }

    private ProgressBar progressBar(AppEntry e, InstallQueue.Status st, TextView label) {
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        Progress p = new Progress(label, bar);
        show(p, st);
        progress.computeIfAbsent(e.id, k -> new ArrayList<>()).add(p);
        return bar;
    }

    private static void show(Progress p, InstallQueue.Status st) {
        p.label.setText(st.text);
        p.bar.setIndeterminate(st.percent < 0);
        p.bar.setProgress(Math.max(0, st.percent));
    }

    private Button actionButton(AppEntry e, InstallQueue.Status st) {
        if (st != null && st.active) return null;
        Button b;
        if (e.asset != null && (e.hasUpdate() || !e.installed())) {
            b = ui.button(e.installed() ? "Update" : "Install", true);
            b.setOnClickListener(v -> install(e));
        } else if (e.installed() && !e.self) {
            Intent launch = getPackageManager().getLaunchIntentForPackage(e.pkg);
            if (launch == null) return null;
            b = ui.button("Open", false);
            b.setOnClickListener(v -> startActivity(launch));
        } else {
            return null;
        }
        b.setContentDescription(b.getText() + " " + e.name);
        return b;
    }

    private View icon(AppEntry e, int letterSp) {
        Drawable d = null;
        if (e.installed()) {
            try {
                d = getPackageManager().getApplicationIcon(e.pkg);
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        if (d == null && e.icon != null) {
            int res = getResources().getIdentifier(e.icon, "drawable", getPackageName());
            if (res != 0) d = getDrawable(res);
        }
        if (d != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(d);
            return iv;
        }
        TextView letter = ui.text(e.name.substring(0, 1).toUpperCase(Locale.ROOT), letterSp, Color.WHITE, true);
        letter.setGravity(Gravity.CENTER);
        float[] hsv = {Math.abs(e.id.hashCode() % 360), 0.55f, 0.65f};
        letter.setBackground(ui.shape(Color.HSVToColor(hsv), 16));
        return letter;
    }

    // ---- details ------------------------------------------------------------------------------

    private void details(AppEntry e) {
        selectedId = e.id;
        if (pane) {
            render();
            return;
        }
        sheetDetails = ui.column();
        sheetDetails.setPadding(ui.dp(24), 0, ui.dp(24), ui.dp(24));
        fillDetails(sheetDetails, e);
        openSheet("App details", sheetDetails);
    }

    private void openSheet(String head, View body) {
        if (sheet != null) {
            sheet.setOnDismissListener(null);
            sheet.dismiss();
        }
        whatsNewOpen = offerOpen = false;
        sheet = ui.sheet(head, body);
        sheet.setOnDismissListener(d -> {
            sheet = null;
            sheetDetails = null;
            whatsNewOpen = false;
            offerOpen = false;
        });
        sheet.show();
    }

    private void renderDetails() {
        AppEntry e = find(selectedId);
        if (sheetDetails != null) {
            if (e == null) sheet.dismiss();
            else fillDetails(sheetDetails, e);
        }
        if (!pane) return;
        if (e != null) {
            fillDetails(paneBox, e);
            return;
        }
        paneBox.removeAllViews();
        paneBox.setGravity(Gravity.CENTER);
        TextView t = ui.text("Choose an app to see its details and release notes", 16, ui.sub);
        t.setGravity(Gravity.CENTER);
        paneBox.addView(t);
    }

    private void fillDetails(LinearLayout box, AppEntry e) {
        InstallQueue.Status st = InstallQueue.status.get(e.id);
        box.removeAllViews();
        box.setGravity(Gravity.TOP);

        LinearLayout head = ui.row();
        head.addView(icon(e, 30), Ui.lp(ui.dp(68), ui.dp(68)));
        LinearLayout names = ui.column();
        names.setPadding(ui.dp(16), 0, 0, 0);
        names.addView(ui.heading(e.name, 22));
        TextView status = status(e, st, 15);
        names.addView(status, ui.below(Ui.MATCH, Ui.WRAP, 2));
        head.addView(names, Ui.fill());
        box.addView(head);
        if (st != null && st.active) box.addView(progressBar(e, st, status), ui.below(Ui.MATCH, ui.dp(6), 16));

        Button primary = actionButton(e, st);
        if (primary != null) box.addView(primary, ui.below(Ui.MATCH, Ui.WRAP, 16));
        LinearLayout more = new LinearLayout(this);
        Button web = ui.button("GitHub", false);
        web.setOnClickListener(v -> browse(e.release != null ? e.release.htmlUrl : "https://github.com/" + e.repo));
        more.addView(web, Ui.fill());
        if (e.installed() && !e.self) {
            Button un = ui.button("Uninstall", false);
            un.setTextColor(ui.bad);
            un.setOnClickListener(v -> startActivity(
                    new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + e.pkg))));
            LinearLayout.LayoutParams lp = Ui.fill();
            lp.setMarginStart(ui.dp(10));
            more.addView(un, lp);
        }
        box.addView(more, ui.below(Ui.MATCH, Ui.WRAP, 10));
        if (e.custom) {
            Button rm = ui.button("Remove from list", false);
            rm.setOnClickListener(v -> {
                apps.remove(e);
                saveCustom();
                render();
            });
            box.addView(rm, ui.below(Ui.MATCH, Ui.WRAP, 10));
        }

        if (e.installed()) fact(box, "Installed", e.installedVersion);
        if (e.release != null) {
            String date = e.release.published.length() >= 10 ? "  (" + e.release.published.substring(0, 10) + ")" : "";
            fact(box, "Latest", e.release.version + date);
            if (e.asset != null) {
                fact(box, "Download", e.asset.name + " · " + Formatter.formatShortFileSize(this, e.asset.size));
            }
        }
        fact(box, "Source", e.repo);
        if (e.pkg != null) fact(box, "Package", e.pkg);
        if (e.staleNote != null) fact(box, "Note", e.staleNote);

        if (e.release != null && !e.release.body.trim().isEmpty()) {
            box.addView(ui.heading("Release notes", 17), ui.below(Ui.MATCH, Ui.WRAP, 22));
            TextView notes = ui.text(Ui.markdown(e.release.body, ui.dp(14)), 15, ui.text);
            notes.setLineSpacing(0, 1.15f);
            notes.setTextIsSelectable(true);
            box.addView(notes, ui.below(Ui.MATCH, Ui.WRAP, 6));
        }
    }

    private void fact(LinearLayout box, String label, String value) {
        LinearLayout l = ui.column();
        l.addView(ui.text(label, 13, ui.sub));
        l.addView(ui.text(value, 15, ui.text));
        box.addView(l, ui.below(Ui.MATCH, Ui.WRAP, 14));
    }

    // ---- actions ------------------------------------------------------------------------------

    private void browse(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (android.content.ActivityNotFoundException ex) {
            toast("No browser found");
        }
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private void openInstallPermission() {
        startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + getPackageName())));
    }

    private boolean canInstall() {
        if (getPackageManager().canRequestPackageInstalls()) return true;
        toast("Allow Reefora Hub to install apps first");
        openInstallPermission();
        return false;
    }

    private void install(AppEntry e) {
        if (!canInstall()) return;
        InstallQueue.enqueue(this, e);
        render();
    }

    private void updateAll(List<AppEntry> pending) {
        if (!canInstall()) return;
        AppEntry self = null;
        for (AppEntry e : pending) {
            if (e.self) self = e;
            else InstallQueue.enqueue(this, e);
        }
        if (self != null) InstallQueue.enqueue(this, self); // last: it restarts App Hub
        render();
    }

    private void addApp() {
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0);
        EditText repo = new EditText(this);
        repo.setHint("owner/repo or GitHub link");
        repo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        repo.setMinHeight(ui.dp(Ui.TOUCH));
        EditText name = new EditText(this);
        name.setHint("Name (optional)");
        name.setMinHeight(ui.dp(Ui.TOUCH));
        CheckBox pre = new CheckBox(this);
        pre.setText("Include pre-releases");
        pre.setMinHeight(ui.dp(Ui.TOUCH));
        box.addView(repo);
        box.addView(name);
        box.addView(pre);
        new AlertDialog.Builder(this)
                .setTitle("Add app")
                .setMessage("Any GitHub repo whose releases carry an .apk.")
                .setView(box)
                .setPositiveButton("Add", (d, w) -> {
                    String r = Catalog.parseRepo(repo.getText().toString());
                    if (r == null) {
                        toast("Not a GitHub repo");
                        return;
                    }
                    for (AppEntry x : apps) {
                        if (x.repo.equalsIgnoreCase(r)) {
                            toast("Already in the list");
                            return;
                        }
                    }
                    AppEntry e = new AppEntry();
                    e.repo = r;
                    e.id = "custom-" + r.toLowerCase(Locale.ROOT).replace('/', '-');
                    String n = name.getText().toString().trim();
                    e.name = n.isEmpty() ? r.substring(r.indexOf('/') + 1) : n;
                    e.prerelease = pre.isChecked();
                    e.custom = true;
                    apps.add(e);
                    saveCustom();
                    Context app = getApplicationContext();
                    bg.execute(() -> {
                        Updates.check(app, e);
                        main.post(() -> {
                            if (current != null) current.render();
                        });
                    });
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void saveCustom() {
        try {
            Catalog.saveCustom(this, apps);
        } catch (java.io.IOException ex) {
            toast("Could not save: " + ex.getMessage());
        }
    }

    // ---- settings -----------------------------------------------------------------------------

    private void settings() {
        LinearLayout updates = group("Updates");
        updates.addView(link("Update notifications", Notify.allowed(this)
                ? "On. Checked after the phone starts and every few hours."
                : "Off. Tap to allow them, or you will not hear about updates.", this::notificationSettings));
        updates.addView(toggle("Install updates automatically",
                "In the background, on Wi-Fi only. Needs Android 12 or newer.",
                Settings.autoInstall(this), on -> save("auto_install", on)));
        updates.addView(toggle("Include pre-releases", "Offer test versions of every app.",
                Settings.includePrerelease(this), on -> {
                    save("prerelease", on);
                    refresh();
                }));
        updates.addView(toggle("Check for new versions",
                "Of Reefora Hub, once a day; a new version installs only when you press Update.",
                UpdateOffer.enabled(this), on -> save(UpdateOffer.CHECK, on)));
        updates.addView(link("Check now", "You have Reefora Hub " + BuildConfig.VERSION_NAME, this::checkNow));

        LinearLayout github = group("GitHub token (optional)");
        String saved = Settings.token(this);
        github.addView(ui.text("Not needed for the apps in Reefora Hub. For other GitHub apps that you add, all devices on your "
                + "network share GitHub's limit of 60 checks per hour. A token raises it to 5,000. "
                + "A fine-grained token with no permissions is enough.",
                14, ui.sub), ui.below(Ui.MATCH, Ui.WRAP, 4));
        EditText token = new EditText(this);
        token.setHint("Paste a token");
        token.setContentDescription("GitHub token");
        token.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        // A password field defaults to monospace; keep the hint in the app's font.
        token.setTypeface(Typeface.DEFAULT);
        token.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        token.setMinHeight(ui.dp(52));
        token.setSaveEnabled(false);
        token.setText(saved);
        github.addView(token, ui.below(Ui.MATCH, Ui.WRAP, 8));
        LinearLayout buttons = new LinearLayout(this);
        Button keep = ui.button("Save", true);
        keep.setOnClickListener(v -> saveToken(token.getText().toString().trim()));
        buttons.addView(keep, Ui.fill());
        Button create = ui.button("Create one", false);
        create.setOnClickListener(v -> browse("https://github.com/settings/personal-access-tokens/new"));
        LinearLayout.LayoutParams lp = Ui.fill();
        lp.setMarginStart(ui.dp(10));
        buttons.addView(create, lp);
        github.addView(buttons, ui.below(Ui.MATCH, Ui.WRAP, 8));

        LinearLayout privacy = group("Privacy");
        privacy.addView(toggle(DeviceCount.SETTING, DeviceCount.SETTING_HINT,
                DeviceCount.enabled(this), on -> DeviceCount.setEnabled(this, on)));

        LinearLayout about = group("About");
        about.addView(link("What's new", "Changes in the last releases", this::whatsNew));
        about.addView(link("Reefora Hub " + BuildConfig.VERSION_NAME, "Developer, licence and source code", this::about));
    }

    private void notificationSettings() {
        startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName()));
    }

    private LinearLayout group(String name) {
        LinearLayout card = ui.card();
        card.addView(ui.heading(name, 17));
        // Long lines are hard to read; keep the cards narrow on wide screens.
        int max = widthDp >= RAIL_FROM ? Math.min(ui.dp(640), ui.dp(widthDp - RAIL_WIDTH - 40)) : Ui.MATCH;
        content.addView(card, ui.below(max, Ui.WRAP, 10));
        return card;
    }

    private interface OnToggle {
        void set(boolean on);
    }

    /** The whole row is the switch, so it is easy to hit. */
    private View toggle(String name, String note, boolean on, OnToggle listener) {
        Switch s = new Switch(this);
        android.text.SpannableStringBuilder label = new android.text.SpannableStringBuilder(name + "\n" + note);
        int from = name.length() + 1;
        label.setSpan(new android.text.style.RelativeSizeSpan(0.875f), from, label.length(), 0);
        label.setSpan(new android.text.style.ForegroundColorSpan(ui.sub), from, label.length(), 0);
        s.setText(label);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        s.setTextColor(ui.text);
        s.setSwitchPadding(ui.dp(16));
        s.setMinHeight(ui.dp(64));
        s.setPadding(0, ui.dp(8), 0, ui.dp(8));
        s.setChecked(on);
        s.setOnCheckedChangeListener((v, checked) -> listener.set(checked));
        s.setLayoutParams(Ui.lp(Ui.MATCH, Ui.WRAP));
        return s;
    }

    private View link(String name, String note, Runnable open) {
        LinearLayout l = ui.column();
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setMinimumHeight(ui.dp(60));
        l.setBackground(ui.pressable(ui.shape(Color.TRANSPARENT, 12), 12));
        l.addView(ui.text(name, 16, ui.text));
        l.addView(ui.text(note, 14, ui.sub));
        l.setOnClickListener(v -> open.run());
        l.setLayoutParams(Ui.lp(Ui.MATCH, Ui.WRAP));
        return l;
    }

    private void save(String key, boolean on) {
        Settings.prefs(this).edit().putBoolean(key, on).apply();
    }

    private void saveToken(String t) {
        if (t.equals(Settings.token(this))) {
            toast(t.isEmpty() ? "No token to save" : "Token already saved");
            return;
        }
        Settings.prefs(this).edit().putString("token", t).apply();
        GitHub.resetLimit();
        if (t.isEmpty()) toast("Token removed");
        else testToken(t);
        refresh();
    }

    /** Tells the user whether GitHub accepts the new token and what limit it gets. */
    private void testToken(String t) {
        new Thread(() -> {
            String msg;
            try {
                msg = "Token works: " + GitHub.tokenLimit(t) + " checks per hour";
            } catch (GitHub.HttpError ex) {
                msg = ex.code == 401 ? "GitHub does not accept this token" : "Token test: " + ex.getMessage();
            } catch (java.io.IOException ex) {
                msg = "Could not test the token: " + ex.getMessage();
            }
            String m = msg;
            runOnUiThread(() -> toast(m));
        }).start();
    }

    private void about() {
        TextView body = ui.text("Developed by Md. Hafijur Rahman\n\n"
                + "GitHub: https://github.com/Hafij-DEU/app-hub-android\n"
                + "License: MIT (see LICENSE in the repository)\n\n"
                + "Open-source licenses: Reefora Hub uses only the Android platform; it bundles no third-party libraries.\n\n"
                + "This app was generated with AI. Developer support may not be available.", 15, ui.text);
        body.setAutoLinkMask(Linkify.WEB_URLS);
        body.setText(body.getText());
        body.setPadding(ui.dp(24), ui.dp(4), ui.dp(24), ui.dp(28));
        openSheet("Reefora Hub " + BuildConfig.VERSION_NAME, body);
    }

    // ---- what's new ---------------------------------------------------------------------------

    private void whatsNew() {
        LinearLayout list = ui.column();
        list.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(24));
        List<WhatsNew.Release> releases = WhatsNew.load(this);
        boolean tags = WhatsNew.tagsVisible(this);
        for (int i = 0; i < releases.size(); i++) {
            list.addView(releaseCard(releases.get(i), i == 0, i == 0 && tags), ui.below(Ui.MATCH, Ui.WRAP, 10));
        }
        openSheet("What's new", list);
        whatsNewOpen = true;
    }

    private View releaseCard(WhatsNew.Release r, boolean open, boolean tags) {
        LinearLayout card = ui.card();
        card.setBackground(ui.pressable(ui.shape(ui.card, 20), 20));
        LinearLayout head = ui.row();
        head.setMinimumHeight(ui.dp(32));
        head.addView(ui.heading("Version " + r.version, 17), Ui.fill());
        head.addView(ui.text(r.date, 13, ui.sub));
        TextView arrow = ui.text(open ? "▴" : "▾", 18, ui.sub);
        arrow.setPadding(ui.dp(10), 0, 0, 0);
        head.addView(arrow);
        card.addView(head);

        LinearLayout body = ui.column();
        for (WhatsNew.Change ch : r.changes) {
            LinearLayout labels = ui.row();
            int color = "Fixed".equals(ch.kind) ? ui.good : "Removed".equals(ch.kind) ? ui.sub : ui.accent;
            labels.addView(ui.tag(ch.kind, (color & 0x00FFFFFF) | 0x22000000, color));
            if (tags) {
                LinearLayout.LayoutParams lp = Ui.lp(Ui.WRAP, Ui.WRAP);
                lp.setMarginStart(ui.dp(6));
                labels.addView(ui.tag("NEW", 0xFFD32F2F, Color.WHITE), lp);
            }
            body.addView(labels, ui.below(Ui.MATCH, Ui.WRAP, 12));
            body.addView(ui.text(ch.text, 15, ui.text), ui.below(Ui.MATCH, Ui.WRAP, 4));
        }
        body.setVisibility(open ? View.VISIBLE : View.GONE);
        card.addView(body);
        card.setOnClickListener(v -> {
            boolean show = body.getVisibility() != View.VISIBLE;
            body.setVisibility(show ? View.VISIBLE : View.GONE);
            arrow.setText(show ? "▴" : "▾");
        });
        return card;
    }
}
