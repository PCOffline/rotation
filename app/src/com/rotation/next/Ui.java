package com.rotation.next;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Palette and small view factories (framework widgets only). */
final class Ui {
    final Context c;
    final boolean dark;
    final int bg, surface, surface2, outline, text, text2, accent, onAccent, accentSoft, onAccentSoft, danger, success, warn;
    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);

    Ui(Context c) {
        this.c = c;
        dark = isDark(c);
        boolean dyn = Build.VERSION.SDK_INT >= 31;
        if (dark) {
            bg = 0xFF111318; surface = 0xFF1C1E24; surface2 = 0xFF272A31; outline = 0xFF3A3D45;
            text = 0xFFE5E6EB; text2 = 0xFFA4A7B0;
            accent = dyn ? sys(android.R.color.system_accent1_200) : 0xFFB4C3FF;
            onAccent = dyn ? sys(android.R.color.system_accent1_800) : 0xFF13277A;
            accentSoft = dyn ? sys(android.R.color.system_accent1_700) : 0xFF2E3F8F;
            onAccentSoft = dyn ? sys(android.R.color.system_accent1_100) : 0xFFDDE1FF;
            danger = 0xFFFFB4AB; success = 0xFF8CD9A0; warn = 0xFFF2C46A;
        } else {
            bg = 0xFFF6F7FB; surface = 0xFFFFFFFF; surface2 = 0xFFECEEF4; outline = 0xFFD9DCE4;
            text = 0xFF1A1C21; text2 = 0xFF5C5F68;
            accent = dyn ? sys(android.R.color.system_accent1_600) : 0xFF3D5AFE;
            onAccent = 0xFFFFFFFF;
            accentSoft = dyn ? sys(android.R.color.system_accent1_100) : 0xFFDDE1FF;
            onAccentSoft = dyn ? sys(android.R.color.system_accent1_900) : 0xFF0E1F6B;
            danger = 0xFFBA1A1A; success = 0xFF1E7A3C; warn = 0xFF8A5A00;
        }
    }

    private int sys(int id) { return c.getColor(id); }

    static boolean isDark(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    int dp(float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static int alpha(int color, float a) {
        return (Math.round(a * 255) << 24) | (color & 0x00FFFFFF);
    }

    /** True when white text is less readable than dark text on this color. */
    static boolean isLight(int color) {
        double r = ((color >> 16) & 0xFF) / 255.0, g = ((color >> 8) & 0xFF) / 255.0, b = (color & 0xFF) / 255.0;
        return 0.2126 * r + 0.7152 * g + 0.0722 * b > 0.62;
    }

    void styleWindow(Window w) {
        w.setStatusBarColor(bg);
        w.setNavigationBarColor(bg);
        int flags = 0;
        if (!dark) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        w.getDecorView().setSystemUiVisibility(flags);
        w.getDecorView().setBackgroundColor(bg);
    }

    static void applyTheme(Activity a) {
        a.setTheme(isDark(a) ? android.R.style.Theme_Material_NoActionBar
                : android.R.style.Theme_Material_Light_NoActionBar);
    }

    GradientDrawable round(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    GradientDrawable roundStroke(int color, float radiusDp, int stroke) {
        GradientDrawable d = round(color, radiusDp);
        d.setStroke(dp(1.5f), stroke);
        return d;
    }

    GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    Drawable ripple(Drawable content, float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(alpha(text, 0.12f)), content, round(Color.WHITE, radiusDp));
    }

    Drawable rippleOnly(float radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(alpha(text, 0.12f)), null, round(Color.WHITE, radiusDp));
    }

    TextView text(String s, float sp, int color, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(tf);
        return t;
    }

    TextView oneLine(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    TextView label(String s) {
        TextView t = text(s, 12, accent, MEDIUM);
        t.setLetterSpacing(0.08f);
        return t;
    }

    ImageView icon(int res, int color, int sizeDp) {
        ImageView iv = new ImageView(c);
        Drawable d = c.getDrawable(res).mutate();
        d.setTint(color);
        iv.setImageDrawable(d);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return iv;
    }

    Drawable tinted(int res, int color) {
        Drawable d = c.getDrawable(res).mutate();
        d.setTint(color);
        return d;
    }

    /** Circular icon button (48dp touch target). */
    ImageView iconButton(int res, int color, View.OnClickListener l) {
        ImageView iv = new ImageView(c);
        iv.setImageDrawable(tinted(res, color));
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setBackground(rippleOnly(24));
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        iv.setOnClickListener(l);
        return iv;
    }

    /** Pill button with optional icon. style: 0 filled, 1 tonal, 2 text. */
    LinearLayout pill(String label, int iconRes, int style, View.OnClickListener l) {
        LinearLayout b = new LinearLayout(c);
        b.setOrientation(LinearLayout.HORIZONTAL);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(16), 0, dp(16), 0);
        int bgc = style == 0 ? accent : style == 1 ? accentSoft : Color.TRANSPARENT;
        int fg = style == 0 ? onAccent : style == 1 ? onAccentSoft : accent;
        b.setBackground(ripple(round(bgc, 28), 28));
        if (iconRes != 0) {
            ImageView iv = icon(iconRes, fg, 20);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) iv.getLayoutParams();
            lp.rightMargin = dp(8);
            b.addView(iv);
        }
        TextView t = text(label, 15, fg, MEDIUM);
        b.addView(t);
        b.setMinimumHeight(dp(44));
        b.setClickable(true);
        b.setOnClickListener(l);
        b.setTag(t);
        return b;
    }

    static void setPillText(View pill, String s) { ((TextView) pill.getTag()).setText(s); }

    void setEnabledLook(View v, boolean enabled) {
        v.setEnabled(enabled);
        v.setAlpha(enabled ? 1f : 0.4f);
    }

    interface Picked { void picked(int index); }

    /** Segmented control with equal options and a raised chip that slides to the selected one. */
    Segmented segmented(String[] labels, int[] icons, int selected, Picked cb) {
        return new Segmented(this, labels, icons, selected, cb);
    }

    static final class Segmented extends FrameLayout {
        private final Ui ui;
        private final View chip;
        private final LinearLayout row;
        private int selected;
        private boolean placed, sliding;

        Segmented(final Ui ui, String[] labels, int[] icons, int sel, final Picked cb) {
            super(ui.c);
            this.ui = ui;
            this.selected = sel;
            int pad = ui.dp(4);
            setPadding(pad, pad, pad, pad);
            setBackground(ui.round(ui.surface2, 26));
            chip = new View(ui.c);
            chip.setBackground(ui.round(ui.dark ? 0xFF3F434C : ui.surface, 22));
            chip.setElevation(ui.dp(1.5f));
            addView(chip, new FrameLayout.LayoutParams(0, MATCH));
            row = new LinearLayout(ui.c);
            // Labels sit above the raised chip. No background, so this casts no shadow.
            row.setElevation(ui.dp(3));
            row.setOutlineProvider(null);
            addView(row, new FrameLayout.LayoutParams(MATCH, WRAP));
            for (int i = 0; i < labels.length; i++) {
                final int idx = i;
                LinearLayout o = new LinearLayout(ui.c);
                o.setGravity(Gravity.CENTER);
                o.setMinimumHeight(ui.dp(42));
                o.setPadding(ui.dp(8), 0, ui.dp(8), 0);
                o.setBackground(ui.rippleOnly(22));
                if (icons != null && icons[i] != 0) {
                    ImageView iv = ui.icon(icons[i], ui.text2, 18);
                    ((LinearLayout.LayoutParams) iv.getLayoutParams()).rightMargin = ui.dp(8);
                    o.addView(iv);
                }
                o.addView(ui.oneLine(ui.text(labels[i], 14, ui.text2, MEDIUM)));
                o.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (idx == selected) return;
                        select(idx);
                        cb.picked(idx);
                    }
                });
                row.addView(o, new LinearLayout.LayoutParams(0, WRAP, 1f));
            }
            tint();
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            View o = row.getChildAt(selected);
            if (o == null) return;
            if (chip.getLayoutParams().width != o.getWidth()) {
                chip.getLayoutParams().width = o.getWidth();
                post(new Runnable() { @Override public void run() { chip.requestLayout(); } });
            }
            if (!placed || (changed && !sliding)) {
                chip.setTranslationX(o.getLeft());
                placed = o.getWidth() > 0;
            }
        }

        /** Moves the chip to option i with a short slide. */
        void select(int i) {
            if (i < 0 || i >= row.getChildCount()) return;
            selected = i;
            tint();
            View o = row.getChildAt(i);
            if (placed) {
                sliding = true;
                chip.animate().translationX(o.getLeft()).setDuration(240)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f))
                        .withEndAction(new Runnable() { @Override public void run() { sliding = false; } }).start();
            }
        }

        private void tint() {
            for (int i = 0; i < row.getChildCount(); i++) {
                LinearLayout o = (LinearLayout) row.getChildAt(i);
                boolean on = i == selected;
                for (int j = 0; j < o.getChildCount(); j++) {
                    View v = o.getChildAt(j);
                    if (v instanceof TextView) {
                        ((TextView) v).setTextColor(on ? ui.text : ui.text2);
                        ((TextView) v).setTypeface(on ? MEDIUM : REGULAR);
                    } else if (v instanceof ImageView) {
                        ((ImageView) v).getDrawable().setTint(on ? ui.accent : ui.text2);
                    }
                }
            }
        }
    }

    EditText field(String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setTextColor(text);
        e.setHintTextColor(alpha(text2, 0.8f));
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        e.setBackground(round(surface2, 16));
        e.setPadding(dp(16), dp(14), dp(16), dp(14));
        if (Build.VERSION.SDK_INT >= 29) {
            GradientDrawable cur = new GradientDrawable();
            cur.setColor(accent);
            cur.setSize(dp(2), dp(20));
            e.setTextCursorDrawable(cur);
        }
        return e;
    }

    void tintSwitch(Switch s) {
        int[][] states = new int[][] {new int[] {android.R.attr.state_checked}, new int[] {}};
        s.setThumbTintList(new ColorStateList(states, new int[] {accent, dark ? 0xFF9A9CA4 : 0xFFFFFFFF}));
        s.setTrackTintList(new ColorStateList(states, new int[] {alpha(accent, 0.5f), alpha(text2, 0.35f)}));
    }

    LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }

    LinearLayout.LayoutParams lpMargins(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    /** Bottom sheet dialog with rounded top. Returns the content column. */
    Dialog sheet(LinearLayout content) {
        Dialog d = new Dialog(c, dark ? android.R.style.Theme_Material_Dialog : android.R.style.Theme_Material_Light_Dialog);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout wrap = new FrameLayout(c);
        GradientDrawable g = new GradientDrawable();
        g.setColor(surface);
        float r = dp(28);
        g.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
        content.setBackground(g);
        content.setPadding(dp(24), dp(12), dp(24), dp(24));
        View handle = new View(c);
        handle.setBackground(round(alpha(text2, 0.4f), 2));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(32), dp(4));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        hp.bottomMargin = dp(16);
        content.addView(handle, 0, hp);
        wrap.addView(content, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM));
        d.setContentView(wrap);
        Window w = d.getWindow();
        w.setBackgroundDrawableResource(android.R.color.transparent);
        w.setLayout(MATCH, WRAP);
        w.setGravity(Gravity.BOTTOM);
        w.setWindowAnimations(android.R.style.Animation_InputMethod);
        w.setDimAmount(0.45f);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        w.setNavigationBarColor(surface);
        return d;
    }

    /** A tappable row with icon + title (+ subtitle) for action sheets. */
    LinearLayout actionRow(int iconRes, String title, int color, View.OnClickListener l) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(12), 0, dp(12), 0);
        r.setMinimumHeight(dp(52));
        r.setBackground(rippleOnly(16));
        ImageView iv = icon(iconRes, color, 22);
        ((LinearLayout.LayoutParams) iv.getLayoutParams()).rightMargin = dp(16);
        r.addView(iv);
        r.addView(text(title, 16, color == accent ? text : color, REGULAR));
        r.setClickable(true);
        r.setOnClickListener(l);
        return r;
    }

    /** Letter avatar for sites without a favicon. */
    Drawable letter(String s) {
        String l = s == null || s.isEmpty() ? "?" : s.substring(0, 1).toUpperCase();
        int[] palette = dark
                ? new int[] {0xFF5B6CC9, 0xFF3E8E7E, 0xFFB0625A, 0xFF8A6BB8, 0xFFB08A3E, 0xFF4F89B5}
                : new int[] {0xFF5C6BC0, 0xFF26A69A, 0xFFEF6C5A, 0xFF9575CD, 0xFFF0A93B, 0xFF42A5F5};
        int col = palette[Math.abs(s == null ? 0 : s.hashCode()) % palette.length];
        return new LetterDrawable(l, col, Color.WHITE);
    }
}
