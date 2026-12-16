package local.fold.squarebridge;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.Dialog;
import android.app.StatusBarManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.CheckBox;
import android.widget.TextView;
import android.widget.Toast;
import java.text.NumberFormat;
import java.util.Map;

public final class Panel extends Activity {
    private static final int GOLD = 0xFFFFE485, BONE = 0xFFFF994F, MUTED = 0xFFE3BC7E;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private LinearLayout vault;
    private SharedPreferences prefs;
    private Typeface pixel;
    private boolean compact;
    private boolean showingControls;
    private Dialog launcherPicker;
    private final AccessibilityManager.AccessibilityServicesStateChangeListener servicesChanged = manager -> {
        if (connected() != showingControls) renderControls();
    };
    private final Runnable expire = this::renderControls;

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private LinearLayout box(boolean row) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        return b;
    }

    private void lettering(TextView t, int size, int color) {
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(pixel);
        t.setIncludeFontPadding(false);
        t.setShadowLayer(1, dp(1), dp(2), Color.BLACK);
    }

    private TextView text(String label, int size, int color) {
        TextView t = new TextView(this);
        t.setText(label);
        lettering(t, size, color);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private Drawable sprite(int id) {
        Drawable drawable = getDrawable(id).mutate();
        drawable.setFilterBitmap(false);
        return drawable;
    }

    private ImageView art(int id) {
        ImageView v = new ImageView(this);
        v.setImageDrawable(sprite(id));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return v;
    }

    private LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0, WRAP, 1f);
    }

    private void rule(LinearLayout parent) {
        View line = new View(this);
        line.setBackgroundColor(0xFF201305);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, dp(2));
        p.setMargins(0, dp(3), 0, dp(3));
        parent.addView(line, p);
    }

    private void caption(LinearLayout parent, String s) {
        TextView t = text(s, 19, MUTED);
        t.setPadding(dp(3), dp(4), dp(3), dp(6));
        parent.addView(t, MATCH, WRAP);
    }

    private Button action(String s, int icon, boolean primary, Runnable run) {
        Button b = new Button(this, null, 0);
        b.setText(s);
        b.setGravity(Gravity.CENTER);
        b.setAllCaps(false);
        lettering(b, primary ? 28 : (compact ? 20 : 22), primary ? GOLD : BONE);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x66FFC866),
                sprite(primary ? R.drawable.crimson : R.drawable.iron), null));
        b.setMinimumHeight(dp(primary ? 57 : 54));
        b.setPadding(dp(9), dp(8), dp(9), dp(8));
        if (icon != 0) {
            Drawable glyph = sprite(icon);
            if (icon == R.drawable.tile) glyph.setTint(GOLD);
            glyph.setBounds(0, 0, dp(23), dp(23));
            b.setCompoundDrawablesRelative(glyph, null, null, null);
            b.setCompoundDrawablePadding(dp(5));
        }
        b.setOnClickListener(v -> run.run());
        return b;
    }

    private void pair(LinearLayout parent, Button first, Button second) {
        LinearLayout row = box(true);
        row.setBaselineAligned(false);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, MATCH, 1f);
        a.setMarginEnd(dp(3));
        row.addView(first, a);
        row.addView(second, new LinearLayout.LayoutParams(0, MATCH, 1f));
        parent.addView(row, MATCH, WRAP);
    }

    private void toggle(String label, int glyph, String key, boolean initial, View detail) {
        CheckBox sw = new CheckBox(this);
        sw.setText(label);
        lettering(sw, compact ? 23 : 25, BONE);
        sw.setMinHeight(dp(54));
        sw.setButtonDrawable(null);
        sw.setBackground(new RippleDrawable(ColorStateList.valueOf(0x66FFC866), sprite(R.drawable.well), null));
        Drawable icon = sprite(glyph);
        int inset = (dp(54) - icon.getIntrinsicWidth()) / 2;
        sw.setPadding(inset, dp(7), dp(9), dp(7));
        StateListDrawable check = new StateListDrawable();
        check.addState(new int[]{android.R.attr.state_checked}, sprite(R.drawable.checked));
        check.addState(new int[]{}, sprite(R.drawable.unchecked));
        sw.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, check, null);
        sw.setCompoundDrawablePadding(inset + dp(2));
        sw.setChecked(prefs.getBoolean(key, initial));
        vault.addView(sw, MATCH, WRAP);
        if (detail != null) {
            detail.setVisibility(sw.isChecked() ? View.VISIBLE : View.GONE);
            vault.addView(detail, MATCH, WRAP);
        }
        sw.setOnCheckedChangeListener((button, enabled) -> {
            if (ShizukuMode.KEY.equals(key) && enabled) {
                ShizukuMode.enable(this);
                if (!prefs.getBoolean(key, false)) button.setChecked(false);
                return;
            }
            prefs.edit().putBoolean(key, enabled).apply();
            if (detail != null) detail.setVisibility(enabled ? View.VISIBLE : View.GONE);
        });
    }

    private void timing(LinearLayout controls, String label, String key, int initial, int max) {
        LinearLayout row = box(true);
        TextView name = text(label, 21, MUTED);
        name.setGravity(Gravity.START);
        row.addView(name, weighted());
        TextView value = text("", 21, GOLD);
        value.setBackground(sprite(R.drawable.well));
        value.setMinWidth(dp(79));
        value.setPadding(dp(8), dp(3), dp(8), dp(3));
        row.addView(value);
        controls.addView(row, MATCH, WRAP);
        SeekBar slider = new SeekBar(this);
        slider.setMax(max / 25);
        slider.setProgress(prefs.getInt(key, initial) / 25);
        value.setText(slider.getProgress() * 25 + " ms");
        slider.setContentDescription(label);
        slider.setThumbTintList(null);
        slider.setThumb(sprite(R.drawable.ruby));
        slider.setProgressTintList(ColorStateList.valueOf(0xFFF26923));
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF180E04));
        slider.setSplitTrack(false);
        slider.setPadding(dp(14), 0, dp(14), 0);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar v) {}
            public void onStopTrackingTouch(SeekBar v) {}
            public void onProgressChanged(SeekBar v, int n, boolean user) {
                value.setText(n * 25 + " ms");
                if (user) prefs.edit().putInt(key, n * 25).apply();
            }
        });
        controls.addView(slider, MATCH, dp(48));
    }

    private void picker(Map<ComponentName, String> choices) {
        Dialog dialog = new Dialog(this, android.R.style.Theme_Material_Dialog_NoActionBar);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.setTitle("Choose launcher");
        ScrollView list = new ScrollView(this);
        LinearLayout tray = slab();
        tray.addView(text("Choose launcher", 27, GOLD));
        rule(tray);
        for (Map.Entry<ComponentName, String> option : choices.entrySet()) {
            ComponentName component = option.getKey();
            boolean selected = component.equals(Targets.selection(this));
            Button b = action(option.getValue() + "\n" + component.getPackageName(), 0, selected, () -> {
                prefs.edit().putString("target", component.flattenToString()).apply();
                dialog.dismiss();
                renderControls();
            });
            b.setTextSize(20);
            tray.addView(b, MATCH, WRAP);
        }
        tray.addView(action("Cancel", 0, false, dialog::dismiss), MATCH, WRAP);
        list.addView(tray, MATCH, WRAP);
        dialog.setContentView(list);
        launcherPicker = dialog;
        dialog.setOnDismissListener(d -> launcherPicker = null);
        dialog.show();
        dialog.getWindow().setLayout(Math.min(dp(430), getResources().getDisplayMetrics().widthPixels - dp(32)), WRAP);
    }

    private LinearLayout slab() {
        LinearLayout panel = box(false);
        panel.setBackground(sprite(R.drawable.vault));
        panel.setPadding(dp(18), dp(18), dp(18), dp(18));
        return panel;
    }

    private boolean connected() {
        ComponentName service = new ComponentName(this, HomeBridge.class);
        for (AccessibilityServiceInfo info : getSystemService(AccessibilityManager.class)
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            if (service.equals(ComponentName.unflattenFromString(info.getId()))) return true;
        }
        return false;
    }

    private void setupNote(int message) {
        TextView note = text(getString(message), 19, MUTED);
        note.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
        note.setPadding(dp(8), dp(5), dp(8), dp(5));
        vault.addView(note, MATCH, WRAP);
    }

    private void showSetup() {
        if (launcherPicker != null) launcherPicker.dismiss();
        TextView instruction = text(getString(R.string.setup_accessibility), 22, GOLD);
        instruction.setPadding(dp(8), dp(6), dp(8), dp(12));
        instruction.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
        vault.addView(instruction, MATCH, WRAP);
        vault.addView(action("Accessibility", 0, true, this::openAccessibility), MATCH, WRAP);
        rule(vault);
        TextView heading = text(getString(R.string.setup_shizuku_title), 22, GOLD);
        heading.setAccessibilityHeading(true);
        heading.setPadding(0, dp(7), 0, dp(2));
        vault.addView(heading, MATCH, WRAP);
        setupNote(R.string.setup_shizuku_benefit);
        setupNote(R.string.setup_shizuku_enable);
        setupNote(R.string.setup_shizuku_fallback);
    }

    private void renderControls() {
        vault.removeCallbacks(expire);
        vault.removeAllViews();
        showingControls = connected();
        if (!showingControls) {
            showSetup();
            return;
        }
        boolean paused = RedirectTile.paused(this);
        Map<ComponentName, String> choices = Targets.choices(this);
        String selected = choices.get(Targets.selection(this));
        boolean stock = HomeBridge.stock(this);
        boolean active = !paused && stock && selected != null;
        LinearLayout status = box(true);
        status.addView(art(active ? R.drawable.emerald : R.drawable.ruby), dp(21), dp(21));
        String state = paused ? "Redirect paused" : active ? "Redirect active" : "Setup required";
        TextView message = text(state, compact ? 22 : 25, GOLD);
        message.setPadding(dp(6), 0, 0, 0);
        status.addView(message);
        vault.addView(status, MATCH, WRAP);
        String total = NumberFormat.getIntegerInstance().format(HomeBridge.redirects(this));
        vault.addView(text("Total redirects: " + total, 18, MUTED), MATCH, WRAP);
        if (!stock) caption(vault, "Set One UI Home as the default home app to keep Samsung’s taskbar.");
        if (choices.isEmpty()) caption(vault, "Install a third-party home app to get started.");
        if (paused && !prefs.getBoolean("paused", false)) {
            long delay = prefs.getLong("editUntil", 0) - System.currentTimeMillis();
            vault.postDelayed(expire, Math.max(1L, delay + 1L));
        }

        Button launcher = action(selected == null ? "Choose a launcher" : selected, 0, true, () -> picker(choices));
        launcher.setContentDescription(selected == null ? "Choose a launcher" : "Change launcher: " + selected);
        launcher.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, sprite(R.drawable.arrow), null);
        launcher.setPadding(dp(28), dp(10), dp(9), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.setMargins(0, dp(8), 0, dp(4));
        vault.addView(launcher, lp);
        pair(vault, action(paused ? "Resume" : "Pause", 0, false, () -> {
            RedirectTile.toggle(this);
            renderControls();
        }), action(compact ? "Edit home" : "Edit One UI", 0, false, this::editHome));
        caption(vault, "Edit opens One UI Home for 5 minutes to change favorites or wallpaper.");
        rule(vault);
        toggle("Inner screen", R.drawable.book, "inner", true, null);
        toggle("Cover screen", R.drawable.phone, "cover", true, null);
        toggle("Shizuku mode", R.drawable.shizuku, ShizukuMode.KEY, false, null);
        caption(vault, prefs.getBoolean(ShizukuMode.KEY, false)
                ? ShizukuMode.status() : "Optional early Home and unlock detection.");
        LinearLayout times = box(false);
        times.setPadding(dp(9), dp(10), dp(9), 0);
        timing(times, "Minimum blackout", "minimum", 200, 750);
        timing(times, "Extra time after launch", "tail", 50, 400);
        caption(times, "Maximum total blackout: 1 second.");
        toggle("Black transition", R.drawable.moon, "black", false, times);
        rule(vault);
        pair(vault, action("Add quick tile", R.drawable.tile, false, this::addTile),
                action("Accessibility", R.drawable.access, false, this::openAccessibility));
    }

    private void openAccessibility() {
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void editHome() {
        if (!HomeBridge.stock(this)) {
            Toast.makeText(this, "Set One UI Home as default first", Toast.LENGTH_LONG).show();
            return;
        }
        prefs.edit().putLong("editUntil", System.currentTimeMillis() + 300000L).apply();
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }

    private void addTile() {
        getSystemService(StatusBarManager.class).requestAddTileService(
                new ComponentName(this, RedirectTile.class), "Taskbar Keeper",
                Icon.createWithResource(this, R.drawable.tile), getMainExecutor(),
                result -> Toast.makeText(this, result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED
                        || result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
                        ? "Taskbar Keeper tile available" : "Add Taskbar Keeper from Quick panel → Edit",
                        Toast.LENGTH_LONG).show());
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = RedirectTile.prefs(this);
        pixel = getResources().getFont(R.font.jersey);
        FrameLayout root = new FrameLayout(this);
        BitmapDrawable wall = (BitmapDrawable) sprite(R.drawable.masonry);
        wall.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        root.setBackground(wall);
        int safeTypes = WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout();
        android.view.WindowMetrics window = getWindowManager().getCurrentWindowMetrics();
        Insets bars = window.getWindowInsets().getInsets(safeTypes);
        int available = window.getBounds().width() - bars.left - bars.right;
        int panel = Math.min(524, Math.round(available / getResources().getDisplayMetrics().density) - 20);
        compact = panel < 456;
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setScrollBarSize(dp(4));
        scroll.setVerticalScrollbarThumbDrawable(new ColorDrawable(0xFFBA9652));
        // Keep the scroll child full width so a drag on either brick margin
        // works too. Only the artwork and controls have a maximum width.
        LinearLayout body = box(false);
        body.setGravity(Gravity.CENTER);
        body.setPadding(0, dp(12), 0, dp(12));
        FrameLayout header = new FrameLayout(this);
        int high = Math.min(132, panel * 29 / 100);
        ImageView logo = art(R.drawable.wordmark);
        logo.setContentDescription("Fold Taskbar Keeper");
        header.addView(logo, new FrameLayout.LayoutParams(dp(panel * 65 / 100), MATCH, Gravity.CENTER));
        for (int gravity : new int[]{Gravity.LEFT, Gravity.RIGHT}) {
            ImageView torch = art(R.drawable.brazier);
            if (gravity == Gravity.RIGHT) torch.setScaleX(-1);
            header.addView(torch, new FrameLayout.LayoutParams(dp(panel / 5), MATCH, gravity));
        }
        body.addView(header, dp(panel), dp(high));
        vault = slab();
        body.addView(vault, dp(panel), WRAP);
        scroll.addView(body, MATCH, WRAP);
        root.addView(scroll, MATCH, MATCH);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets safe = insets.getInsets(safeTypes);
            v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        ShizukuMode.panelChanged = this::renderControls;
        getSystemService(AccessibilityManager.class).addAccessibilityServicesStateChangeListener(
                getMainExecutor(), servicesChanged);
        renderControls();
    }

    @Override protected void onPause() {
        ShizukuMode.panelChanged = null;
        getSystemService(AccessibilityManager.class).removeAccessibilityServicesStateChangeListener(servicesChanged);
        vault.removeCallbacks(expire);
        super.onPause();
    }
}
