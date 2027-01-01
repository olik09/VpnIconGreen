package com.vpnicon.green;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public final class SettingsActivity extends Activity {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final int[] PALETTE = {Rules.GREEN, 0xff00a88a, 0xff2583ea, 0xff9165ed, 0xffef5578, 0xfff2a120};
    private final Swatch[] swatches = new Swatch[PALETTE.length];
    /** Two stand for the icon's own color and for none. */
    private final Swatch[] secondSwatches = new Swatch[PALETTE.length + 2];
    private LinearLayout gradientDetails;
    private Switch gradientSwitch, upwardSwitch;
    private SeekBar thickness, transparency;
    private TextView secondHex;
    private final Switch[] switches = new Switch[2];
    private boolean dark, night, connected, rendering;
    private int ink, muted, accent, paper, surface, soft;
    private Rules rules;
    private LinearLayout example;
    private Preview wifi, mobile;
    private TextView statusTitle, statusText, title, wifiLabel, mobileLabel, dayTab, nightTab, hex;
    private Switch simulation;
    private ScrollView scroll;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        night = state == null ? dark : state.getBoolean("night", dark);
        connected = state == null || state.getBoolean("preview", true);
        rules = Remote.load(this);
        ink = dark ? 0xffedf5f1 : 0xff142821;
        muted = dark ? 0xffadbbb6 : 0xff586963;
        accent = dark ? 0xff79dfbc : 0xff006b51;
        paper = dark ? 0xff101714 : 0xfff4f7f5;
        surface = dark ? 0xff1c2521 : 0xffffffff;
        soft = dark ? 0xff293b33 : 0xffe2ede7;
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(paper);
        scroll.setClipToPadding(true);
        scroll.setVerticalScrollBarEnabled(false);
        setContentView(scroll);
        insets();
        LinearLayout column = group(false);
        scroll.addView(column, MATCH, WRAP);
        column.setPadding(0, dp(6), 0, dp(20));
        header(column);
        status(column);
        preview(column);
        palette(column, false);
        if (Build.VERSION.SDK_INT >= 31) gradient(column);
        targets(column);
        render();
        if (state != null) scroll.post(() -> scroll.scrollTo(0, state.getInt("offset")));
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("night", night);
        state.putBoolean("preview", connected);
        state.putInt("offset", scroll.getScrollY());
    }

    @SuppressWarnings("deprecation")
    private void insets() {
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            getWindow().getInsetsController().setSystemBarsAppearance(dark ? 0 : light, light);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | (dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
        }
        scroll.setOnApplyWindowInsetsListener((v, in) -> {
            int pad = Math.max(dp(16), (getResources().getDisplayMetrics().widthPixels - dp(520)) / 2);
            int left = in.getSystemWindowInsetLeft(), top = in.getSystemWindowInsetTop();
            int right = in.getSystemWindowInsetRight(), bottom = in.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = in.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                left = safe.left; top = safe.top; right = safe.right; bottom = safe.bottom;
            }
            v.setPadding(left + pad, top, right + pad, bottom);
            return in;
        });
    }

    private void header(LinearLayout parent) {
        LinearLayout row = group(true);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        row.addView(logo, dp(44), dp(44));
        TextView name = label(R.string.app_name, 23, ink, true);
        name.setPadding(dp(10), 0, 0, 0);
        fill(row, name);
        TextView reset = button(R.string.restore);
        reset.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(R.string.reset_title)
                .setMessage(R.string.reset_body).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.restore, (d, w) -> save(Rules.DEFAULTS)).show());
        row.addView(reset);
        row.setMinimumHeight(dp(68));
        add(parent, row, 0);
    }

    private void preview(LinearLayout parent) {
        example = group(false);
        example.setPadding(dp(18), dp(8), dp(18), dp(12));
        LinearLayout row = group(true);
        title = label(R.string.preview, 17, ink, true);
        fill(row, title);
        simulation = new Switch(this);
        simulation.setTextSize(13);
        simulation.setSwitchPadding(dp(6));
        simulation.setMinHeight(dp(48));
        simulation.setOnCheckedChangeListener((v, checked) -> {
            if (!rendering) { connected = checked; render(); }
        });
        row.addView(simulation);
        add(example, row, 0);
        wifiLabel = label(0, 15, muted, false);
        wifiLabel.setText("Wi-Fi");
        mobileLabel = label(R.string.via_mobile, 15, muted, false);
        wifi = new Preview(this, Rules.WIFI);
        mobile = new Preview(this, Rules.MOBILE);
        previewRow(wifiLabel, wifi);
        previewRow(mobileLabel, mobile);
        add(parent, example, 6);
        LinearLayout tabs = group(true);
        tabs.setBackground(round(soft, 28));
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));
        dayTab = button(R.string.day);
        nightTab = button(R.string.night);
        dayTab.setOnClickListener(v -> { night = false; render(); });
        nightTab.setOnClickListener(v -> { night = true; render(); });
        fill(tabs, dayTab);
        fill(tabs, nightTab);
        add(parent, tabs, 16);
    }

    private void previewRow(TextView label, Preview image) {
        LinearLayout row = group(true);
        row.setMinimumHeight(dp(40));
        label.setPadding(0, 0, dp(6), 0);
        fill(row, label);
        row.addView(image, dp(144), dp(34));
        add(example, row, 0);
    }

    private void palette(LinearLayout parent, boolean second) {
        LinearLayout box = group(false);
        if (!second) {
            box.setBackground(round(surface, 24));
            box.setPadding(dp(10), dp(8), dp(10), dp(12));
        }
        LinearLayout row = group(true);
        row.setPadding(dp(8), 0, 0, 0);
        fill(row, label(second ? R.string.second : R.string.tint, second ? 16 : 17, ink, !second));
        TextView code = button(0);
        code.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        code.setOnClickListener(v -> edit(second));
        row.addView(code);
        if (second) secondHex = code;
        else hex = code;
        add(box, row, 0);
        LinearLayout samples = group(true);
        int width = getResources().getConfiguration().screenWidthDp;
        Swatch[] dots = second ? secondSwatches : swatches;
        for (int i = 0; i < dots.length; i++) {
            if (i == (dots.length + 1) / 2 && width < 348) {
                add(box, samples, 0);
                samples = group(true);
            }
            // ORIGINAL is 0 and TRANSPARENT is 1.
            Swatch dot = new Swatch(this, !second ? PALETTE[i] : i < 2 ? i : PALETTE[i - 2], ink);
            dot.setOnClickListener(v -> save(second ? rules.withSecond(night, dot.color) : rules.withColor(night, dot.color)));
            dots[i] = dot;
            samples.addView(dot, new LinearLayout.LayoutParams(0, dp(50), 1));
        }
        add(box, samples, 0);
        if (!second) transparency = slider(box, R.string.transparency, Rules.MAX_TRANSPARENCY, value -> rules.withTransparency(value));
        add(parent, box, second ? 0 : 12);
    }

    private void gradient(LinearLayout parent) {
        LinearLayout box = group(false);
        box.setBackground(round(surface, 24));
        box.setPadding(dp(10), dp(4), dp(10), dp(4));
        gradientSwitch = toggle(box, R.string.gradient, true);
        gradientSwitch.setOnCheckedChangeListener((v, value) -> {
            if (!rendering) save(rules.withGradient(value));
        });
        gradientDetails = group(false);
        palette(gradientDetails, true);
        thickness = slider(gradientDetails, R.string.thickness, 100, value -> rules.withThickness(value));
        upwardSwitch = toggle(gradientDetails, R.string.upward, false);
        upwardSwitch.setOnCheckedChangeListener((v, value) -> {
            if (!rendering) save(rules.withUpward(value));
        });
        add(box, gradientDetails, 0);
        add(parent, box, 12);
    }

    private interface Change {
        Rules to(int value);
    }

    /** The text with the percentage becomes the tag of the slider. */
    private SeekBar slider(LinearLayout parent, int name, int max, Change change) {
        LinearLayout row = group(true);
        row.setPadding(dp(8), dp(8), dp(10), 0);
        fill(row, label(name, 16, ink, false));
        TextView percent = label(0, 15, accent, true);
        row.addView(percent);
        add(parent, row, 0);
        SeekBar bar = new SeekBar(this);
        bar.setTag(percent);
        bar.setMax(max);
        bar.setMinimumHeight(dp(48));
        bar.setContentDescription(getString(name));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private boolean dragging;
            @Override public void onProgressChanged(SeekBar b, int value, boolean byUser) {
                if (!byUser) return;
                rules = change.to(value);
                if (dragging) render();
                else save(rules);
            }
            @Override public void onStartTrackingTouch(SeekBar b) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar b) {
                dragging = false;
                save(rules);
            }
        });
        add(parent, bar, 0);
        return bar;
    }

    private void percent(SeekBar bar, int value) {
        bar.setProgress(value);
        ((TextView) bar.getTag()).setText(value + "%");
    }

    private Switch toggle(LinearLayout parent, int name, boolean bold) {
        LinearLayout row = group(true);
        row.setPadding(dp(8), 0, dp(4), 0);
        row.setMinimumHeight(dp(52));
        fill(row, label(name, bold ? 17 : 16, ink, bold));
        Switch toggle = new Switch(this);
        toggle.setContentDescription(getString(name));
        toggle.setMinHeight(dp(48));
        toggle.setMinWidth(dp(48));
        row.addView(toggle);
        row.setOnClickListener(v -> toggle.toggle());
        add(parent, row, 0);
        return toggle;
    }

    private void targets(LinearLayout parent) {
        TextView caption = label(R.string.targets, 14, accent, true);
        caption.setPadding(dp(12), 0, 0, 0);
        add(parent, caption, 20);
        LinearLayout box = group(false);
        box.setBackground(round(surface, 24));
        box.setPadding(dp(18), dp(4), dp(14), dp(4));
        int[] names = {R.string.wifi, R.string.mobile};
        for (int i = 0; i < names.length; i++) {
            LinearLayout row = group(true);
            LinearLayout text = group(false);
            text.addView(label(names[i], 16, ink, false));
            if (i == 1) text.addView(label(R.string.sim, 13, muted, false));
            fill(row, text);
            int flag = 1 << i;
            Switch toggle = new Switch(this);
            toggle.setContentDescription(getString(names[i]));
            toggle.setMinHeight(dp(48));
            toggle.setMinWidth(dp(48));
            toggle.setOnCheckedChangeListener((v, value) -> {
                if (!rendering) save(rules.withFlag(flag, value));
            });
            switches[i] = toggle;
            row.addView(toggle);
            row.setMinimumHeight(dp(i == 1 ? 66 : 56));
            row.setOnClickListener(v -> toggle.toggle());
            add(box, row, 0);
        }
        add(parent, box, 8);
    }

    private void status(LinearLayout parent) {
        LinearLayout box = group(false);
        box.setPadding(dp(18), dp(12), dp(18), dp(12));
        box.setBackground(ripple(surface, 24));
        statusTitle = label(R.string.checking, 17, ink, true);
        statusText = label(0, 13, muted, false);
        box.addView(statusTitle);
        box.addView(statusText);
        box.setOnClickListener(v -> {
            String report = "VpnIconGreen " + version() + ", Android " + Build.VERSION.RELEASE + ", " + Build.MANUFACTURER
                    + " " + Build.MODEL + ", " + Build.DISPLAY + "\n" + statusTitle.getText() + "\n" + statusText.getText();
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("VpnIconGreen", report));
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
        });
        add(parent, box, 0);
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException impossible) {
            return "";
        }
    }

    /** Sends the settings to the module in SystemUI and shows what it answers. */
    private void contact() {
        sendOrderedBroadcast(Remote.message(rules), null, new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                boolean running = getResultCode() == 1;
                statusTitle.setText(running ? R.string.running : R.string.not_running);
                statusText.setText(running ? getResultData() + "\n" + getString(R.string.tap_to_copy) : getString(R.string.help));
            }
        }, null, 0, null, null);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            contact();
            handler.postDelayed(this, 3000);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        refresh.run();
    }

    @Override protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }

    private void edit(boolean second) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16)});
        int current = second ? rules.second(night) : rules.color(night);
        field.setText(Rules.hex(current == Rules.ORIGINAL || current == Rules.TRANSPARENT ? rules.color(night) : current));
        field.selectAll();
        LinearLayout wrapper = group(false);
        wrapper.setPadding(dp(24), dp(10), dp(24), 0);
        add(wrapper, field, 0);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.custom).setView(wrapper)
                .setNegativeButton(android.R.string.cancel, null).setPositiveButton(R.string.apply, null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                int color = Rules.parse(field.getText().toString());
                save(second ? rules.withSecond(night, color) : rules.withColor(night, color));
                dialog.dismiss();
            } catch (IllegalArgumentException badColor) {
                field.setError(getString(R.string.hex_hint));
            }
        });
    }

    private void save(Rules value) {
        rules = value;
        Remote.save(this, value);
        render();
        contact();
    }

    private void render() {
        rendering = true;
        int foreground = night ? 0xfff2fff9 : 0xff122b23;
        int secondary = night ? 0xffb3c9c0 : 0xff415e54;
        example.setBackground(round(night ? 0xff192e27 : 0xffe0efe7, 26));
        title.setTextColor(foreground);
        simulation.setTextColor(secondary);
        int highlight = night ? 0xff79dfbc : 0xff006b51;
        simulation.setThumbTintList(ColorStateList.valueOf(connected ? highlight : secondary));
        simulation.setTrackTintList(ColorStateList.valueOf((connected ? highlight : secondary) & 0x55ffffff));
        simulation.setChecked(connected);
        simulation.setText(connected ? R.string.connected : R.string.disconnected);
        wifiLabel.setTextColor(secondary);
        mobileLabel.setTextColor(secondary);
        wifi.show(rules, night, connected, foreground);
        mobile.show(rules, night, connected, foreground);
        styleTab(dayTab, !night);
        styleTab(nightTab, night);
        code(hex, swatches, rules.color(night));
        percent(transparency, rules.transparency());
        if (gradientDetails != null) {
            code(secondHex, secondSwatches, rules.second(night));
            gradientSwitch.setChecked(rules.gradient());
            gradientDetails.setVisibility(rules.gradient() ? View.VISIBLE : View.GONE);
            percent(thickness, rules.thickness());
            upwardSwitch.setChecked(rules.upward());
        }
        for (int i = 0; i < switches.length; i++) switches[i].setChecked(rules.enabled(1 << i));
        rendering = false;
    }

    static String name(Context c, int color) {
        return color == Rules.ORIGINAL ? c.getString(R.string.original)
                : color == Rules.TRANSPARENT ? c.getString(R.string.transparent) : Rules.hex(color);
    }

    private void code(TextView text, Swatch[] dots, int color) {
        String name = name(this, color);
        GradientDrawable chip = round(color, 12);
        chip.setStroke(dp(1), muted);
        chip.setSize(dp(16), dp(16));
        text.setCompoundDrawablesRelativeWithIntrinsicBounds(chip, null, null, null);
        text.setCompoundDrawablePadding(dp(7));
        text.setText(name + " ›");
        text.setContentDescription(getString(R.string.custom) + " " + name);
        for (Swatch dot : dots) dot.setSelected(color == dot.color);
    }

    private void styleTab(TextView tab, boolean active) {
        tab.setSelected(active);
        tab.setTextColor(active ? accent : muted);
        tab.setBackground(ripple(active ? surface : Color.TRANSPARENT, 25));
    }

    private LinearLayout group(boolean horizontal) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        if (horizontal) box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }

    private TextView label(int id, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        if (id != 0) text.setText(id);
        text.setTextSize(size);
        text.setTextColor(color);
        if (bold) text.setTypeface(Typeface.DEFAULT_BOLD);
        return text;
    }

    private TextView button(int id) {
        TextView text = label(id, 15, accent, true);
        text.setMinHeight(dp(48));
        text.setMinWidth(dp(48));
        text.setPadding(dp(10), 0, dp(10), 0);
        text.setGravity(Gravity.CENTER);
        text.setBackground(ripple(Color.TRANSPARENT, 24));
        text.setFocusable(true);
        return text;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(radius));
        shape.setColor(color);
        return shape;
    }

    private RippleDrawable ripple(int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x2200a67e), round(color, radius), round(ink, radius));
    }

    private void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH, WRAP);
        p.topMargin = dp(top);
        parent.addView(child, p);
    }

    private void fill(LinearLayout parent, View child) {
        parent.addView(child, new LinearLayout.LayoutParams(0, WRAP, 1));
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
