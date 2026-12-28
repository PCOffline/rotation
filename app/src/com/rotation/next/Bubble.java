package com.rotation.next;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;

/** The floating Next button: its look (size, colour, icon), drawing, and the overlay touch handling. */
final class Bubble {
    private Bubble() {}

    // ---------- style ----------

    static final int[] SIZES_DP = {44, 56, 68, 80};
    static final String[] SIZE_LABELS = {"S", "M", "L", "XL"};

    /** 0 = follow the app's theme colour. */
    static final int[] COLORS = {0, 0xFF3D5AFE, 0xFF00897B, 0xFF43A047, 0xFFFB8C00, 0xFFE53935,
            0xFFD81B60, 0xFF8E24AA, 0xFF212121, 0xFFFFFFFF};
    static final String[] COLOR_NAMES = {"Theme", "Blue", "Teal", "Green", "Orange", "Red", "Pink",
            "Purple", "Black", "White"};

    static final String[] ICONS = {"next", "arrow", "chevron", "skip", "play"};
    static final int[] ICON_RES = {R.drawable.ic_next, R.drawable.ic_arrow_fwd, R.drawable.ic_chevron,
            R.drawable.ic_skip, R.drawable.ic_play};

    static final class Style {
        int sizeDp;
        int color;   // raw choice, 0 = theme
        String icon;

        int fill(Ui ui) { return color == 0 ? ui.accent : color; }
        int fg(Ui ui) { return color == 0 ? ui.onAccent : (Ui.isLight(color) ? 0xFF1A1C21 : 0xFFFFFFFF); }
        int iconRes() {
            for (int i = 0; i < ICONS.length; i++) if (ICONS[i].equals(icon)) return ICON_RES[i];
            return ICON_RES[0];
        }
    }

    static Style style(Context c) {
        SharedPreferences p = Rotation.prefs(c);
        Style s = new Style();
        s.sizeDp = p.getInt("bsize", 56);
        s.color = p.getInt("bcolor", 0);
        s.icon = p.getString("bicon", "next");
        return s;
    }

    static void save(Context c, Style s) {
        Rotation.prefs(c).edit().putInt("bsize", s.sizeDp).putInt("bcolor", s.color).putString("bicon", s.icon).apply();
    }

    // ---------- view ----------

    /** Circle + icon, with an optional progress ring and a "3/8" step badge. */
    static final class BubbleView extends View {
        private final Ui ui;
        private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgeP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgeText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Drawable icon;
        private int sizePx, fill, fg;
        private float progress = -1f;
        private String badge;
        final int pad;

        BubbleView(Context c, Ui ui) {
            super(c);
            this.ui = ui;
            pad = ui.dp(10);
            ringP.setStyle(Paint.Style.STROKE);
            ringP.setStrokeCap(Paint.Cap.ROUND);
            trackP.setStyle(Paint.Style.STROKE);
            borderP.setStyle(Paint.Style.STROKE);
            borderP.setStrokeWidth(ui.dp(1));
            badgeText.setTextAlign(Paint.Align.CENTER);
            badgeText.setTypeface(Ui.MEDIUM);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) {
                    o.setOval(pad, pad, pad + sizePx, pad + sizePx);
                }
            });
        }

        void apply(Style s) {
            sizePx = ui.dp(s.sizeDp);
            fill = s.fill(ui);
            fg = s.fg(ui);
            icon = ui.tinted(s.iconRes(), fg);
            fillP.setColor(fill);
            ringP.setColor(fg);
            trackP.setColor(Ui.alpha(fg, 0.28f));
            float stroke = Math.max(ui.dp(2.5f), sizePx * 0.055f);
            ringP.setStrokeWidth(stroke);
            trackP.setStrokeWidth(stroke);
            borderP.setColor(Ui.isLight(fill) ? 0x33000000 : 0x00000000);
            badgeP.setColor(fg);
            badgeText.setColor(fill);
            setElevation(ui.dp(6));
            requestLayout();
            invalidateOutline();
            invalidate();
        }

        /** progress in 0..1 or negative to hide; badge null to hide. */
        void setProgress(float progress, String badge) {
            this.progress = progress;
            this.badge = badge;
            invalidate();
        }

        int outerSize() { return sizePx + pad * 2; }

        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(outerSize(), outerSize()); }

        @Override protected void onDraw(Canvas cv) {
            float cx = pad + sizePx / 2f, cy = cx, r = sizePx / 2f;
            cv.drawCircle(cx, cy, r, fillP);
            if (borderP.getColor() != 0) cv.drawCircle(cx, cy, r - ui.dp(0.5f), borderP);
            if (progress >= 0) {
                float inset = ringP.getStrokeWidth() / 2f + sizePx * 0.06f;
                RectF arc = new RectF(cx - r + inset, cy - r + inset, cx + r - inset, cy + r - inset);
                cv.drawOval(arc, trackP);
                cv.drawArc(arc, -90, 360f * Math.min(1f, progress), false, ringP);
            }
            if (icon != null) {
                int is = Math.round(sizePx * (progress >= 0 ? 0.42f : 0.5f));
                int l = Math.round(cx - is / 2f), t = Math.round(cy - is / 2f);
                icon.setBounds(l, t, l + is, t + is);
                icon.draw(cv);
            }
            if (badge != null) {
                float br = Math.max(ui.dp(9), sizePx * 0.17f);
                badgeText.setTextSize(br * 1.15f);
                float bw = Math.max(br * 2, badgeText.measureText(badge) + br);
                float bx = Math.min(cx + r * 0.72f, outerSize() - bw / 2f - ui.dp(2)), by = Math.max(cy - r * 0.72f, br + ui.dp(2));
                RectF pill = new RectF(bx - bw / 2f, by - br, bx + bw / 2f, by + br);
                Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
                ring.setColor(fill);
                cv.drawRoundRect(new RectF(pill.left - ui.dp(1.5f), pill.top - ui.dp(1.5f),
                        pill.right + ui.dp(1.5f), pill.bottom + ui.dp(1.5f)), br + ui.dp(1.5f), br + ui.dp(1.5f), ring);
                cv.drawRoundRect(pill, br, br, badgeP);
                Paint.FontMetrics fm = badgeText.getFontMetrics();
                cv.drawText(badge, bx, by - (fm.ascent + fm.descent) / 2f, badgeText);
            }
        }
    }

    /** Ring progress and badge text for the running rotation, honouring the stepper setting. */
    static void bindProgress(Context c, BubbleView v) {
        Rot r = Rotation.get(c, Rotation.runningId(c));
        if (!Rotation.stepper(c) || r == null || r.items.isEmpty()) { v.setProgress(-1, null); return; }
        int n = r.items.size(), pos = Math.max(0, Rotation.position(c));
        v.setProgress((pos + 1) / (float) n, (pos + 1) + "/" + n);
    }

    // ---------- overlay ----------

    interface Actions {
        void tap();
        void hold();
    }

    static WindowManager.LayoutParams overlayParams(Context c, BubbleView v) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                v.outerSize(), v.outerSize(),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        float d = c.getResources().getDisplayMetrics().density;
        lp.x = Rotation.prefs(c).getInt("bx", Math.round(8 * d));
        lp.y = Rotation.prefs(c).getInt("by", Math.round(300 * d));
        return lp;
    }

    /** Tap, hold and drag on an overlay bubble. Saves the position after a drag. */
    static void wire(final Context c, final WindowManager wm, final BubbleView v,
                     final WindowManager.LayoutParams lp, final Actions actions) {
        final int slop = ViewConfiguration.get(c).getScaledTouchSlop();
        final long longPress = ViewConfiguration.getLongPressTimeout();
        v.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY; int startX, startY; long downAt; boolean dragging;

            @Override
            public boolean onTouch(View view, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX(); downY = e.getRawY();
                        startX = lp.x; startY = lp.y;
                        downAt = e.getEventTime(); dragging = false;
                        v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                        if (!dragging && Math.hypot(dx, dy) > slop) dragging = true;
                        if (dragging) {
                            lp.x = startX + Math.round(dx);
                            lp.y = startY + Math.round(dy);
                            try { wm.updateViewLayout(v, lp); } catch (Exception ignored) { }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                        if (dragging) {
                            Rotation.prefs(c).edit().putInt("bx", lp.x).putInt("by", lp.y).apply();
                        } else if (e.getEventTime() - downAt >= longPress) {
                            actions.hold();
                        } else {
                            actions.tap();
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        v.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                        return true;
                }
                return false;
            }
        });
    }
}
