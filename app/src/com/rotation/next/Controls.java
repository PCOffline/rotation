package com.rotation.next;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Home screen settings: progress stepper, Notification or Button, button look, preview and live test. */
final class Controls {
    private final Activity a;
    private final Ui ui;
    final LinearLayout view;
    private Switch stepSw;
    private boolean syncing;
    private LinearLayout previewBox, buttonOptions, permRow, colorRow, iconRow, tileRow;
    private Ui.Segmented segMode, segSize;
    private TextView modeHint, colorName, testLabel;
    private View testBtn;
    private Bubble.BubbleView previewBubble;

    // live test overlay
    private static Bubble.BubbleView testBubble;
    private static WindowManager testWm;
    private static final Runnable REMOVE_TEST = new Runnable() {
        @Override public void run() { removeTestBubble(); }
    };

    Controls(Activity a, Ui ui) {
        this.a = a;
        this.ui = ui;
        view = new LinearLayout(a);
        view.setOrientation(LinearLayout.VERTICAL);
        build();
    }

    private int dp(float v) { return ui.dp(v); }

    private void build() {
        // ---- stepper card
        LinearLayout card1 = card();
        stepSw = new Switch(a);
        ui.tintSwitch(stepSw);
        card1.addView(switchRow(R.drawable.ic_steps, "Show progress",
                "Step 3 of 8, in the notification and on the button",
                stepSw));
        stepSw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (syncing) return;
                Rotation.setStepper(a, on);
                Rotation.refreshNotification(a);
                renderPreview();
                if (a instanceof MainActivity) ((MainActivity) a).renderNowCard();
            }
        });
        view.addView(card1);

        // ---- controls card
        LinearLayout card2 = card();
        card2.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView hi = ui.icon(R.drawable.ic_next, ui.accent, 24);
        ((LinearLayout.LayoutParams) hi.getLayoutParams()).rightMargin = dp(20);
        head.addView(hi);
        LinearLayout ht = new LinearLayout(a);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.addView(ui.text("Where Next shows up", 16, ui.text, Ui.REGULAR));
        modeHint = ui.text("", 13, ui.text2, Ui.REGULAR);
        ht.addView(modeHint);
        head.addView(ht, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        card2.addView(head);

        segMode = ui.segmented(new String[] {"Notification", "Button"},
                new int[] {R.drawable.ic_notif, R.drawable.ic_bubble},
                Rotation.overlay(a) ? 1 : 0, new Ui.Picked() {
                    @Override public void picked(int i) {
                        Rotation.setMode(a, i == 1 ? Rotation.MODE_BUTTON : Rotation.MODE_NOTIF);
                        Rotation.startService(a);
                        render();
                    }
                });
        card2.addView(segMode, ui.lpMargins(Ui.MATCH, Ui.WRAP, 0, 16, 0, 12));

        previewBox = new LinearLayout(a);
        previewBox.setOrientation(LinearLayout.VERTICAL);
        card2.addView(previewBox);

        // permission notice (Button mode only)
        permRow = new LinearLayout(a);
        permRow.setGravity(Gravity.CENTER_VERTICAL);
        permRow.setPadding(dp(14), dp(10), dp(8), dp(10));
        permRow.setBackground(ui.round(Ui.alpha(ui.warn, 0.14f), 16));
        ImageView wi = ui.icon(R.drawable.ic_warn, ui.warn, 20);
        ((LinearLayout.LayoutParams) wi.getLayoutParams()).rightMargin = dp(12);
        permRow.addView(wi);
        permRow.addView(ui.text("Rotation needs permission to show on top of other apps", 13, ui.text, Ui.REGULAR),
                new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        View allow = ui.pill("Allow", 0, 2, new View.OnClickListener() {
            @Override public void onClick(View v) { askOverlay(); }
        });
        permRow.addView(allow, new LinearLayout.LayoutParams(Ui.WRAP, dp(40)));
        card2.addView(permRow, ui.lpMargins(Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));

        // button look
        buttonOptions = new LinearLayout(a);
        buttonOptions.setOrientation(LinearLayout.VERTICAL);
        buttonOptions.addView(optionLabel("SIZE"));
        Bubble.Style st = Bubble.style(a);
        segSize = ui.segmented(Bubble.SIZE_LABELS, null, sizeIndex(st.sizeDp), new Ui.Picked() {
            @Override public void picked(int i) {
                Bubble.Style s = Bubble.style(a);
                s.sizeDp = Bubble.SIZES_DP[i];
                lookChanged(s);
            }
        });
        buttonOptions.addView(segSize);
        LinearLayout cl = new LinearLayout(a);
        cl.setGravity(Gravity.CENTER_VERTICAL);
        cl.addView(optionLabel("COLOUR"), new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        colorName = ui.text("", 12, ui.text2, Ui.MEDIUM);
        colorName.setPadding(0, dp(18), dp(4), dp(8));
        cl.addView(colorName);
        buttonOptions.addView(cl);
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        colorRow = new LinearLayout(a);
        hs.addView(colorRow);
        buttonOptions.addView(hs);
        buttonOptions.addView(optionLabel("ICON"));
        iconRow = new LinearLayout(a);
        buttonOptions.addView(iconRow);
        card2.addView(buttonOptions);

        // live test
        testBtn = ui.pill("Try it", R.drawable.ic_play, 1, new View.OnClickListener() {
            @Override public void onClick(View v) { test(); }
        });
        testLabel = (TextView) testBtn.getTag();
        card2.addView(testBtn, ui.lpMargins(Ui.MATCH, Ui.WRAP, 0, 16, 0, 0));
        view.addView(card2, ui.lpMargins(Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));

        // ---- Quick Settings tile
        tileRow = card();
        view.addView(tileRow, ui.lpMargins(Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));
    }

    private void renderTile() {
        tileRow.removeAllViews();
        boolean added = Rotation.prefs(a).getBoolean("tileAdded", false);
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(12), dp(12), dp(12));
        ImageView iv = ui.icon(added ? R.drawable.ic_check : R.drawable.ic_next, added ? ui.success : ui.accent, 24);
        ((LinearLayout.LayoutParams) iv.getLayoutParams()).rightMargin = dp(20);
        r.addView(iv);
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(ui.text("Quick Settings tile", 16, ui.text, Ui.REGULAR));
        String sub;
        if (added) sub = "Added. Swipe down from the top of the screen to use it.";
        else sub = "A Next tile you can tap from anywhere. With nothing running, it starts your last rotation.";
        t.addView(ui.text(sub, 13, ui.text2, Ui.REGULAR));
        if (!added && Build.VERSION.SDK_INT < 33) {
            TextView how = ui.text("To add it: swipe down twice from the top, tap the pencil, "
                    + "then drag Next up into your tiles.", 13, ui.text, Ui.REGULAR);
            how.setPadding(0, dp(6), 0, 0);
            t.addView(how);
        }
        r.addView(t, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        if (!added && Build.VERSION.SDK_INT >= 33) {
            View add = ui.pill("Add", R.drawable.ic_add, 1, new View.OnClickListener() {
                @Override public void onClick(View v) { requestTile(); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.WRAP, dp(40));
            lp.leftMargin = dp(8);
            r.addView(add, lp);
        }
        tileRow.addView(r);
    }

    @android.annotation.TargetApi(33)
    private void requestTile() {
        android.app.StatusBarManager sbm = a.getSystemService(android.app.StatusBarManager.class);
        if (sbm == null) return;
        sbm.requestAddTileService(new android.content.ComponentName(a, NextTileService.class), "Next",
                android.graphics.drawable.Icon.createWithResource(a, R.drawable.ic_next), a.getMainExecutor(),
                new java.util.function.Consumer<Integer>() {
                    @Override public void accept(Integer res) {
                        if (res == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED
                                || res == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                            Rotation.prefs(a).edit().putBoolean("tileAdded", true).apply();
                        }
                        renderTile();
                    }
                });
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(ui.round(ui.surface, 24));
        c.setPadding(0, dp(4), 0, dp(4));
        return c;
    }

    private TextView optionLabel(String s) {
        TextView t = ui.text(s, 11, ui.text2, Ui.MEDIUM);
        t.setLetterSpacing(0.1f);
        t.setPadding(dp(4), dp(18), 0, dp(8));
        return t;
    }

    private LinearLayout switchRow(int icon, String title, String subtitle, final Switch sw) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(12), dp(12), dp(12));
        r.setBackground(ui.rippleOnly(24));
        ImageView iv = ui.icon(icon, ui.accent, 24);
        ((LinearLayout.LayoutParams) iv.getLayoutParams()).rightMargin = dp(20);
        r.addView(iv);
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(ui.text(title, 16, ui.text, Ui.REGULAR));
        t.addView(ui.text(subtitle, 13, ui.text2, Ui.REGULAR));
        r.addView(t, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        r.addView(sw);
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sw.toggle(); }
        });
        return r;
    }

    private static int sizeIndex(int dpSize) {
        int best = 1;
        for (int i = 0; i < Bubble.SIZES_DP.length; i++) if (Bubble.SIZES_DP[i] == dpSize) best = i;
        return best;
    }

    private void lookChanged(Bubble.Style s) {
        Bubble.save(a, s);
        Rotation.startService(a); // re-applies the look on a running button
        if (testBubble != null) {
            testBubble.apply(s);
            WindowManager.LayoutParams lp = (WindowManager.LayoutParams) testBubble.getLayoutParams();
            lp.width = testBubble.outerSize();
            lp.height = testBubble.outerSize();
            try { testWm.updateViewLayout(testBubble, lp); } catch (Exception ignored) { }
        }
        render();
    }

    // ---------------------------------------------------------------- render

    void render() {
        syncing = true;
        stepSw.setChecked(Rotation.stepper(a));
        syncing = false;
        boolean button = Rotation.overlay(a);
        segMode.select(button ? 1 : 0);
        modeHint.setText(button
                ? "Floats over your apps. Tap for next, hold to open Rotation, drag to move it."
                : "Prev, Next and Stop in your notifications.");
        permRow.setVisibility(button && !Settings.canDrawOverlays(a) ? View.VISIBLE : View.GONE);
        buttonOptions.setVisibility(button ? View.VISIBLE : View.GONE);
        testLabel.setText(button ? "Try the button" : "Send a test notification");
        Bubble.Style st = Bubble.style(a);
        segSize.select(sizeIndex(st.sizeDp));
        renderColors(st);
        renderIcons(st);
        renderPreview();
        renderTile();
    }

    private void renderColors(final Bubble.Style st) {
        colorRow.removeAllViews();
        for (int i = 0; i < Bubble.COLORS.length; i++) {
            final int col = Bubble.COLORS[i];
            boolean sel = col == st.color;
            int fill = col == 0 ? ui.accent : col;
            if (sel) colorName.setText(Bubble.COLOR_NAMES[i]);
            ImageView sw = new ImageView(a);
            GradientDrawable ring = ui.oval(0);
            ring.setStroke(dp(2), sel ? ui.text : 0);
            GradientDrawable dot = ui.oval(fill);
            if (Ui.isLight(fill)) dot.setStroke(dp(1), Ui.alpha(ui.text, 0.25f));
            LayerDrawable ld = new LayerDrawable(new Drawable[] {ring, dot});
            ld.setLayerInset(1, dp(4), dp(4), dp(4), dp(4));
            sw.setBackground(ld);
            int fg = col == 0 ? ui.onAccent : (Ui.isLight(fill) ? 0xFF1A1C21 : 0xFFFFFFFF);
            if (sel) sw.setImageDrawable(ui.tinted(R.drawable.ic_check, fg));
            else if (col == 0) sw.setImageDrawable(ui.tinted(R.drawable.ic_palette, fg));
            sw.setScaleType(ImageView.ScaleType.CENTER);
            sw.setContentDescription(Bubble.COLOR_NAMES[i]);
            sw.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Bubble.Style s = Bubble.style(a);
                    s.color = col;
                    lookChanged(s);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(42), dp(42));
            lp.rightMargin = dp(4);
            colorRow.addView(sw, lp);
        }
    }

    private void renderIcons(Bubble.Style st) {
        iconRow.removeAllViews();
        for (int i = 0; i < Bubble.ICONS.length; i++) {
            final String key = Bubble.ICONS[i];
            boolean sel = key.equals(st.icon);
            ImageView iv = new ImageView(a);
            iv.setImageDrawable(ui.tinted(Bubble.ICON_RES[i], sel ? ui.onAccentSoft : ui.text2));
            iv.setScaleType(ImageView.ScaleType.CENTER);
            GradientDrawable bg = ui.oval(sel ? ui.accentSoft : ui.surface2);
            if (sel) bg.setStroke(dp(2), ui.accent);
            iv.setBackground(ui.ripple(bg, 24));
            iv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Bubble.Style s = Bubble.style(a);
                    s.icon = key;
                    lookChanged(s);
                }
            });
            iconRow.addView(iv, new LinearLayout.LayoutParams(dp(48), dp(48)));
            if (i < Bubble.ICONS.length - 1) iconRow.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        }
    }

    // ---------------------------------------------------------------- preview

    private String[] sampleNames() {
        Rot r = Rotation.lastOrFirst(a);
        if (r != null && r.items.size() >= 2) {
            int pos = Math.min(2, r.items.size() - 2);
            return new String[] {r.name, r.items.get(pos).displayTitle(a), r.items.get(pos + 1).displayTitle(a),
                    String.valueOf(pos), String.valueOf(r.items.size())};
        }
        return new String[] {"My rotation", "Instagram", "YouTube", "2", "8"};
    }

    private void renderPreview() {
        previewBox.removeAllViews();
        String[] s = sampleNames();
        int pos = Integer.parseInt(s[3]), n = Integer.parseInt(s[4]);
        boolean stepper = Rotation.stepper(a);
        if (!Rotation.overlay(a)) {
            previewBox.addView(notificationMock(s[0], s[1], s[2], pos, n, stepper));
            return;
        }
        FrameLayout screen = new FrameLayout(a);
        screen.setClipToOutline(true);
        GradientDrawable wall = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {ui.accentSoft, ui.surface2, ui.bg});
        wall.setCornerRadius(dp(20));
        screen.setBackground(wall);
        LinearLayout fake = new LinearLayout(a);
        fake.setOrientation(LinearLayout.VERTICAL);
        fake.setPadding(dp(16), dp(14), dp(96), dp(14));
        for (int i = 0; i < 3; i++) {
            View bar = new View(a);
            bar.setBackground(ui.round(Ui.alpha(ui.text, i == 0 ? 0.16f : 0.08f), 8));
            fake.addView(bar, ui.lpMargins(i == 2 ? dp(110) : Ui.MATCH, dp(i == 0 ? 14 : 38), 0, 0, 0, 10));
        }
        screen.addView(fake, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        previewBubble = new Bubble.BubbleView(a, ui);
        previewBubble.apply(Bubble.style(a));
        previewBubble.setProgress(stepper ? (pos + 1) / (float) n : -1, stepper ? (pos + 1) + "/" + n : null);
        previewBubble.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).withEndAction(new Runnable() {
                    @Override public void run() { previewBubble.animate().scaleX(1f).scaleY(1f).setDuration(140).start(); }
                }).start();
            }
        });
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.END | Gravity.CENTER_VERTICAL);
        bp.rightMargin = dp(10);
        screen.addView(previewBubble, bp);
        previewBox.addView(screen, new LinearLayout.LayoutParams(Ui.MATCH, dp(176)));
    }

    /** A drawn look-alike of the controls notification. */
    private View notificationMock(String name, String now, String next, int pos, int n, boolean stepper) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(10));
        card.setBackground(ui.roundStroke(ui.dark ? ui.surface2 : ui.bg, 20, Ui.alpha(ui.outline, 0.8f)));

        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView small = ui.icon(R.drawable.ic_next, ui.accent, 16);
        ((LinearLayout.LayoutParams) small.getLayoutParams()).rightMargin = dp(8);
        top.addView(small);
        top.addView(ui.oneLine(ui.text("Rotation" + (stepper ? " \u00B7 " + Rotation.stepText(pos, n) : ""),
                12, ui.text2, Ui.REGULAR)), new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        card.addView(top);

        LinearLayout mid = new LinearLayout(a);
        mid.setGravity(Gravity.CENTER_VERTICAL);
        mid.setPadding(0, dp(8), 0, 0);
        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(ui.oneLine(ui.text("Next: " + next, 15, ui.text, Ui.MEDIUM)));
        tx.addView(ui.oneLine(ui.text(name + " \u00B7 Now: " + now, 13, ui.text2, Ui.REGULAR)));
        mid.addView(tx, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        ImageView big = new ImageView(a);
        big.setImageDrawable(ui.letter(next));
        mid.addView(big, new LinearLayout.LayoutParams(dp(36), dp(36)));
        card.addView(mid);

        if (stepper) {
            FrameLayout track = new FrameLayout(a);
            track.setBackground(ui.round(Ui.alpha(ui.accent, 0.22f), 3));
            View fill = new View(a);
            fill.setBackground(ui.round(ui.accent, 3));
            track.addView(fill, new FrameLayout.LayoutParams(0, Ui.MATCH));
            final float frac = (pos + 1) / (float) n;
            final View f = fill;
            track.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                    int w = Math.round((r - l) * frac);
                    if (f.getLayoutParams().width != w) {
                        f.getLayoutParams().width = w;
                        f.post(new Runnable() { @Override public void run() { f.requestLayout(); } });
                    }
                }
            });
            card.addView(track, ui.lpMargins(Ui.MATCH, dp(5), 0, 10, 0, 0));
        }

        LinearLayout acts = new LinearLayout(a);
        acts.setPadding(0, dp(8), 0, 0);
        for (String s : new String[] {"Prev", "Next", "Stop"}) {
            TextView t = ui.text(s, 14, ui.accent, Ui.MEDIUM);
            t.setPadding(0, dp(6), dp(28), dp(6));
            acts.addView(t);
        }
        card.addView(acts);
        return card;
    }

    // ---------------------------------------------------------------- live test

    private void test() {
        if (!Rotation.overlay(a)) {
            if (Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                a.requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 7);
                return;
            }
            Rotation.showTestNotification(a);
            Toast.makeText(a, "Sent. Check your notifications", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!Settings.canDrawOverlays(a)) { askOverlay(); return; }
        showTestBubble();
    }

    /** Called by the activity after the notification permission prompt. */
    void onNotificationPermission() { if (!Rotation.overlay(a)) Rotation.showTestNotification(a); }

    private void askOverlay() {
        a.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + a.getPackageName())));
    }

    private void showTestBubble() {
        final android.content.Context app = a.getApplicationContext();
        if (testBubble == null) {
            testWm = app.getSystemService(WindowManager.class);
            Ui aui = new Ui(app);
            testBubble = new Bubble.BubbleView(app, aui);
            testBubble.apply(Bubble.style(app));
            final int[] step = {2};
            final int n = 8;
            testBubble.setProgress(Rotation.stepper(app) ? 3 / 8f : -1, Rotation.stepper(app) ? "3/8" : null);
            testBubble.setAlpha(0.95f);
            WindowManager.LayoutParams lp = Bubble.overlayParams(app, testBubble);
            Bubble.wire(app, testWm, testBubble, lp, new Bubble.Actions() {
                @Override public void tap() {
                    step[0] = (step[0] + 1) % n;
                    if (Rotation.stepper(app)) testBubble.setProgress((step[0] + 1) / (float) n,
                            (step[0] + 1) + "/" + n);
                    restartTimer();
                }
                @Override public void hold() {
                    restartTimer();
                }
            });
            try {
                testWm.addView(testBubble, lp);
            } catch (Exception e) {
                testBubble = null;
                Toast.makeText(a, "Couldn't show the button", Toast.LENGTH_SHORT).show();
                return;
            }
            testBubble.setScaleX(0.3f);
            testBubble.setScaleY(0.3f);
            testBubble.animate().scaleX(1f).scaleY(1f).setDuration(220).start();
        }
        Toast.makeText(a, "Showing it for 10 seconds", Toast.LENGTH_SHORT).show();
        restartTimer();
    }

    private static void restartTimer() {
        Icons.MAIN.removeCallbacks(REMOVE_TEST);
        Icons.MAIN.postDelayed(REMOVE_TEST, 10000);
    }

    private static void removeTestBubble() {
        final Bubble.BubbleView b = testBubble;
        testBubble = null;
        if (b == null || testWm == null) return;
        b.animate().alpha(0f).scaleX(0.5f).scaleY(0.5f).setDuration(180).withEndAction(new Runnable() {
            @Override public void run() { try { testWm.removeView(b); } catch (Exception ignored) { } }
        }).start();
    }
}
