package com.rotation.next;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One rotation: its options, the item list (drag to reorder), Start / Next / Stop. */
public class EditorActivity extends Activity {
    static final String EXTRA_ID = "id";
    private Ui ui;
    private Rot rot;
    private List<Item> items;
    private TextView headerTitle;
    private FrameLayout root;
    private ScrollView scroll;
    private LinearLayout listBox, emptyBox, bar;
    private TextView headerSub, countLabel;
    private Switch shuffleSw, tabSw;
    private View snack;
    private boolean syncing;
    private final Set<String> titleAsked = new HashSet<>();
    private final Runnable hideSnack = new Runnable() {
        @Override public void run() { if (snack != null) snack.animate().alpha(0f).translationY(ui.dp(16)).setDuration(180).start(); }
    };

    private int dp(float v) { return ui.dp(v); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Ui.applyTheme(this);
        super.onCreate(savedInstanceState);
        ui = new Ui(this);
        ui.styleWindow(getWindow());
        if (!load()) { finish(); return; }
        build();
        String prefill = getIntent().getStringExtra("addUrl");
        if (prefill != null) {
            final String u = prefill;
            root.post(new Runnable() { @Override public void run() { websiteSheet(null, u); } });
        }
    }

    private boolean load() {
        rot = Rotation.get(this, getIntent().getStringExtra(EXTRA_ID));
        if (rot == null) return false;
        items = rot.items;
        return true;
    }

    private void saveRot() { Rotation.put(this, rot); }

    @Override
    protected void onResume() {
        super.onResume();
        if (!load()) { finish(); return; }
        syncing = true;
        shuffleSw.setChecked(rot.shuffle);
        tabSw.setChecked(rot.sameTab);
        syncing = false;
        headerTitle.setText(rot.name);
        renderAll();
    }

    // ---------------------------------------------------------------- layout

    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(ui.bg);
        root.setFitsSystemWindows(true);

        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(20), dp(16), dp(120));
        scroll.addView(col);
        root.addView(scroll, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // Header
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, 0, 0, dp(4));
        top.addView(ui.iconButton(R.drawable.ic_back, ui.text, new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        }));
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(ui.iconButton(R.drawable.ic_share, ui.text2, new View.OnClickListener() {
            @Override public void onClick(View v) { Sheets.share(EditorActivity.this, rot); }
        }));
        top.addView(ui.iconButton(R.drawable.ic_text, ui.text2, new View.OnClickListener() {
            @Override public void onClick(View v) { textSheet(); }
        }));
        top.addView(ui.iconButton(R.drawable.ic_delete, ui.text2, new View.OnClickListener() {
            @Override public void onClick(View v) { confirmDelete(); }
        }));
        col.addView(top);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(8), 0, dp(8), dp(16));
        headerTitle = ui.text(rot.name, 30, ui.text, Ui.MEDIUM);
        headerTitle.setBackground(ui.rippleOnly(12));
        headerTitle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Sheets.name(EditorActivity.this, ui, "Rename rotation", rot.name, "Save", new Sheets.NameDone() {
                    @Override public void done(String name) {
                        rot.name = name;
                        saveRot();
                        headerTitle.setText(name);
                    }
                });
            }
        });
        android.graphics.drawable.Drawable pen = ui.tinted(R.drawable.ic_edit, ui.text2);
        pen.setBounds(0, 0, dp(18), dp(18));
        headerTitle.setCompoundDrawablesRelative(null, null, pen, null);
        headerTitle.setCompoundDrawablePadding(dp(10));
        head.addView(headerTitle, new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
        headerSub = ui.text("", 14, ui.text2, Ui.REGULAR);
        head.addView(headerSub);
        col.addView(head);

        // Settings card
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(ui.round(ui.surface, 24));
        card.setPadding(0, dp(4), 0, dp(4));
        shuffleSw = new Switch(this);
        card.addView(settingRow(R.drawable.ic_shuffle, "Shuffle", "Different order every time", shuffleSw, null));
        View div = new View(this);
        div.setBackgroundColor(Ui.alpha(ui.outline, 0.6f));
        card.addView(div, ui.lpMargins(Ui.MATCH, 1, 60, 0, 16, 0));
        tabSw = new Switch(this);
        card.addView(settingRow(R.drawable.ic_globe, "Same browser tab",
                "Open sites in one tab instead of a new tab each time", tabSw, null));
        col.addView(card);

        shuffleSw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (syncing) return;
                rot.shuffle = on;
                saveRot();
                renderAll();
            }
        });
        tabSw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (syncing) return;
                rot.sameTab = on;
                saveRot();
            }
        });

        // List header
        LinearLayout lh = new LinearLayout(this);
        lh.setGravity(Gravity.CENTER_VERTICAL);
        lh.setPadding(dp(8), dp(28), dp(8), dp(10));
        TextView label = ui.text("ITEMS", 12, ui.accent, Ui.MEDIUM);
        label.setLetterSpacing(0.08f);
        lh.addView(label, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        countLabel = ui.text("", 12, ui.text2, Ui.MEDIUM);
        lh.addView(countLabel);
        col.addView(lh);

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setClipChildren(false);
        col.addView(listBox);

        emptyBox = new LinearLayout(this);
        emptyBox.setOrientation(LinearLayout.VERTICAL);
        emptyBox.setGravity(Gravity.CENTER_HORIZONTAL);
        emptyBox.setPadding(dp(24), dp(28), dp(24), dp(28));
        emptyBox.setBackground(ui.roundStroke(ui.bg, 24, Ui.alpha(ui.outline, 0.9f)));
        ImageView ei = ui.icon(R.drawable.ic_next, ui.text2, 36);
        emptyBox.addView(ei);
        TextView et = ui.text("Nothing here yet", 16, ui.text, Ui.MEDIUM);
        et.setPadding(0, dp(10), 0, dp(2));
        emptyBox.addView(et);
        emptyBox.addView(ui.text("Add apps or sites, then tap Start", 14, ui.text2, Ui.REGULAR));
        col.addView(emptyBox);

        LinearLayout adds = new LinearLayout(this);
        adds.setPadding(0, dp(12), 0, 0);
        View addApps = ui.pill("Apps", R.drawable.ic_add, 1, new View.OnClickListener() {
            @Override public void onClick(View v) { pickApps(); }
        });
        View addWeb = ui.pill("Website", R.drawable.ic_add, 1, new View.OnClickListener() {
            @Override public void onClick(View v) { websiteSheet(null, null); }
        });
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, Ui.WRAP, 1f);
        a1.rightMargin = dp(6);
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, Ui.WRAP, 1f);
        a2.leftMargin = dp(6);
        adds.addView(addApps, a1);
        adds.addView(addWeb, a2);
        col.addView(adds);

        // Bottom bar
        bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(28), dp(16), dp(16));
        GradientDrawable fade = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {Ui.alpha(ui.bg, 0f), ui.bg, ui.bg});
        bar.setBackground(fade);
        root.addView(bar, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM));

        setContentView(root);
    }

    private LinearLayout settingRow(int icon, String title, String subtitle, final Switch sw, TextView[] subOut) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(12), dp(12), dp(12));
        r.setBackground(ui.rippleOnly(24));
        ImageView iv = ui.icon(icon, ui.accent, 24);
        ((LinearLayout.LayoutParams) iv.getLayoutParams()).rightMargin = dp(20);
        r.addView(iv);
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(ui.text(title, 16, ui.text, Ui.REGULAR));
        TextView s = ui.text(subtitle, 13, ui.text2, Ui.REGULAR);
        t.addView(s);
        if (subOut != null) subOut[0] = s;
        r.addView(t, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        ui.tintSwitch(sw);
        r.addView(sw);
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sw.toggle(); }
        });
        return r;
    }

    // ---------------------------------------------------------------- render

    private void renderAll() {
        renderList();
        renderBar();
        renderHeader();
    }

    private void renderHeader() {
        int n = items.size();
        String count = n + (n == 1 ? " item" : " items");
        countLabel.setText(n == 0 ? "" : count + (rot.shuffle ? " \u00B7 SHUFFLED" : ""));
        if (Rotation.isRunning(this, rot.id) && n > 0) {
            int pos = Rotation.position(this);
            headerSub.setText(pos >= 0 ? "Running \u00B7 " + Rotation.stepText(pos, n) : "Running");
        } else {
            headerSub.setText(n == 0 ? "Empty" : count);
        }
    }

    private void renderBar() {
        bar.removeAllViews();
        if (!Rotation.isRunning(this, rot.id)) {
            View start = ui.pill("Start", R.drawable.ic_play, 0, new View.OnClickListener() {
                @Override public void onClick(View v) { start(); }
            });
            ui.setEnabledLook(start, !items.isEmpty());
            start.setElevation(dp(3));
            bar.addView(start, new LinearLayout.LayoutParams(0, dp(56), 1f));
        } else {
            View stop = ui.pill("Stop", R.drawable.ic_stop, 1, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Rotation.stop(EditorActivity.this);
                    renderAll();
                }
            });
            View next = ui.pill("Next", R.drawable.ic_next, 0, new View.OnClickListener() {
                @Override public void onClick(View v) { Rotation.step(EditorActivity.this, 1); renderAll(); }
            });
            next.setElevation(dp(3));
            LinearLayout.LayoutParams s = new LinearLayout.LayoutParams(0, dp(56), 1f);
            s.rightMargin = dp(10);
            bar.addView(stop, s);
            bar.addView(next, new LinearLayout.LayoutParams(0, dp(56), 1.6f));
        }
    }

    private void renderList() {
        listBox.removeAllViews();
        int cur = Rotation.currentIndex(this, rot);
        for (int i = 0; i < items.size(); i++) listBox.addView(row(items.get(i), i == cur));
        emptyBox.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private View row(final Item item, boolean current) {
        final LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(8), dp(4), dp(8));
        r.setMinimumHeight(dp(68));
        r.setBackground(ui.ripple(current ? ui.roundStroke(ui.surface, 20, ui.accent) : ui.round(ui.surface, 20), 20));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
        lp.bottomMargin = dp(8);
        r.setLayoutParams(lp);
        r.setTag(item);

        ImageView handle = new ImageView(this);
        handle.setImageDrawable(ui.tinted(R.drawable.ic_drag, Ui.alpha(ui.text2, 0.7f)));
        handle.setScaleType(ImageView.ScaleType.CENTER);
        r.addView(handle, new LinearLayout.LayoutParams(dp(40), dp(52)));
        handle.setOnTouchListener(new DragListener(r));

        ImageView icon = new ImageView(this);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(42), dp(42));
        ip.rightMargin = dp(14);
        Drawable fallback;
        if (item.type == Item.WEB) {
            icon.setBackground(ui.round(ui.surface2, 12));
            icon.setPadding(dp(7), dp(7), dp(7), dp(7));
            icon.setClipToOutline(true);
            fallback = ui.letter(item.host());
        } else {
            fallback = ui.tinted(R.drawable.ic_apps, ui.text2);
        }
        r.addView(icon, ip);
        Icons.bind(this, item, icon, fallback);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        final TextView title = ui.oneLine(ui.text(item.displayTitle(this), 16, ui.text, Ui.MEDIUM));
        titleRow.addView(title, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        if (current) {
            TextView now = ui.text("NOW", 10, ui.onAccentSoft, Ui.MEDIUM);
            now.setLetterSpacing(0.08f);
            now.setBackground(ui.round(ui.accentSoft, 8));
            now.setPadding(dp(7), dp(2), dp(7), dp(2));
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
            np.leftMargin = dp(8);
            titleRow.addView(now, np);
        }
        texts.addView(titleRow);
        boolean installed = item.installed(this);
        TextView sub = ui.oneLine(ui.text(installed ? item.subtitle() : "Not installed", 13,
                installed ? ui.text2 : ui.danger, Ui.REGULAR));
        texts.addView(sub);
        r.addView(texts, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));

        r.addView(ui.iconButton(R.drawable.ic_close, ui.text2, new View.OnClickListener() {
            @Override public void onClick(View v) { remove(item); }
        }));
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { itemSheet(item); }
        });

        if (item.type == Item.WEB && item.title == null && titleAsked.add(item.value)) {
            Icons.titleAsync(this, item.value, new Icons.Done<String>() {
                @Override public void done(String t) {
                    if (t == null || item.title != null) return;
                    item.title = t;
                    saveRot();
                    title.setText(t);
                }
            });
        }
        return r;
    }

    /** Drag by the handle to reorder. Moves neighbours, never the dragged row, so the gesture survives. */
    private final class DragListener implements View.OnTouchListener {
        final View row;
        float startRaw;
        DragListener(View row) { this.row = row; }

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startRaw = e.getRawY();
                    scroll.requestDisallowInterceptTouchEvent(true);
                    row.animate().scaleX(1.02f).scaleY(1.02f).translationZ(dp(10)).setDuration(120).start();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    // Auto-scroll near the edges.
                    int[] loc = new int[2];
                    scroll.getLocationOnScreen(loc);
                    float y = e.getRawY();
                    int edge = dp(72);
                    int ds = 0;
                    if (y < loc[1] + edge && scroll.canScrollVertically(-1)) ds = -dp(10);
                    else if (y > loc[1] + scroll.getHeight() - edge - dp(60) && scroll.canScrollVertically(1)) ds = dp(10);
                    if (ds != 0) { scroll.scrollBy(0, ds); startRaw -= ds; }

                    float dy = y - startRaw;
                    int idx = listBox.indexOfChild(row);
                    if (dy > 0 && idx < listBox.getChildCount() - 1) {
                        View below = listBox.getChildAt(idx + 1);
                        float h = below.getHeight() + dp(8);
                        if (dy > h / 2f) {
                            moveItem(idx, idx + 1);
                            listBox.removeView(below);
                            listBox.addView(below, idx);
                            below.setTranslationY(row.getHeight() + dp(8));
                            below.animate().translationY(0).setDuration(150).start();
                            startRaw += h;
                            dy -= h;
                        }
                    } else if (dy < 0 && idx > 0) {
                        View above = listBox.getChildAt(idx - 1);
                        float h = above.getHeight() + dp(8);
                        if (-dy > h / 2f) {
                            moveItem(idx, idx - 1);
                            listBox.removeView(above);
                            listBox.addView(above, idx);
                            above.setTranslationY(-(row.getHeight() + dp(8)));
                            above.animate().translationY(0).setDuration(150).start();
                            startRaw -= h;
                            dy += h;
                        }
                    }
                    row.setTranslationY(dy);
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    row.animate().translationY(0).scaleX(1f).scaleY(1f).translationZ(0).setDuration(150).start();
                    saveRot();
                    return true;
            }
            return false;
        }
    }

    private void moveItem(int from, int to) { Collections.swap(items, from, to); }

    // ---------------------------------------------------------------- actions

    private void start() {
        if (items.isEmpty()) {
            showSnack("Add something first", null, null);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, 1);
            return;
        }
        begin();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        if (requestCode == 1) begin();
    }

    private void begin() {
        if (Rotation.overlay(this) && !Settings.canDrawOverlays(this)) {
            showSnack("No permission for the button, using the notification", null, null);
        }
        Rotation.start(this, rot);
    }

    private void confirmDelete() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(ui.text("Delete \u201C" + rot.name + "\u201D?", 22, ui.text, Ui.MEDIUM));
        TextView t = ui.text(items.size() + (items.size() == 1 ? " item" : " items") + ". This can\u2019t be undone.", 14, ui.text2, Ui.REGULAR);
        t.setPadding(0, dp(6), 0, dp(20));
        c.addView(t);
        LinearLayout btns = new LinearLayout(this);
        btns.setGravity(Gravity.END);
        final Dialog[] d = new Dialog[1];
        btns.addView(ui.pill("Cancel", 0, 2, new View.OnClickListener() {
            @Override public void onClick(View v) { d[0].dismiss(); }
        }), new LinearLayout.LayoutParams(Ui.WRAP, dp(48)));
        View del = ui.pill("Delete", R.drawable.ic_delete, 0, new View.OnClickListener() {
            @Override public void onClick(View v) {
                d[0].dismiss();
                Rotation.delete(EditorActivity.this, rot.id);
                finish();
            }
        });
        LinearLayout.LayoutParams dp2 = new LinearLayout.LayoutParams(Ui.WRAP, dp(48));
        dp2.leftMargin = dp(8);
        btns.addView(del, dp2);
        c.addView(btns);
        d[0] = ui.sheet(c);
        d[0].show();
    }

    private void add(List<Item> more) {
        if (more.isEmpty()) return;
        items.addAll(more);
        saveRot();
        renderAll();
        scroll.post(new Runnable() { @Override public void run() { scroll.smoothScrollTo(0, listBox.getBottom()); } });
    }

    private void remove(final Item item) {
        final int idx = items.indexOf(item);
        if (idx < 0) return;
        items.remove(idx);
        saveRot();
        renderAll();
        showSnack("Removed " + item.displayTitle(this), "Undo", new Runnable() {
            @Override public void run() {
                items.add(Math.min(idx, items.size()), item);
                saveRot();
                renderAll();
            }
        });
    }

    private void showSnack(String msg, String action, final Runnable onAction) {
        if (snack != null) root.removeView(snack);
        LinearLayout s = new LinearLayout(this);
        s.setGravity(Gravity.CENTER_VERTICAL);
        s.setPadding(dp(18), dp(6), dp(8), dp(6));
        s.setMinimumHeight(dp(52));
        s.setBackground(ui.round(ui.dark ? 0xFFE3E4E9 : 0xFF2E3036, 14));
        s.setElevation(dp(6));
        TextView m = ui.text(msg, 14, ui.dark ? 0xFF1A1C21 : 0xFFF1F1F5, Ui.REGULAR);
        m.setMaxLines(2);
        s.addView(m, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        if (action != null) {
            TextView a = ui.text(action, 14, ui.dark ? 0xFF3D5AFE : 0xFFB4C3FF, Ui.MEDIUM);
            a.setPadding(dp(14), dp(10), dp(14), dp(10));
            a.setBackground(ui.rippleOnly(12));
            a.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    root.removeCallbacks(hideSnack);
                    hideSnack.run();
                    onAction.run();
                }
            });
            s.addView(a);
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM);
        lp.setMargins(dp(16), 0, dp(16), dp(96));
        snack = s;
        root.addView(s, lp);
        s.setAlpha(0f);
        s.setTranslationY(dp(16));
        s.animate().alpha(1f).translationY(0).setDuration(180).start();
        root.removeCallbacks(hideSnack);
        root.postDelayed(hideSnack, 4000);
    }

    // ---------------------------------------------------------------- sheets

    private void pickApps() {
        new AppPicker(this, ui, items, new AppPicker.Picked() {
            @Override public void picked(List<Item> chosen) { add(chosen); }
        }).show();
    }

    private void websiteSheet(final Item editing, String prefill) {
        Sheets.website(this, ui, items, editing, prefill, new Sheets.WebDone() {
            @Override public void done(Item result) {
                if (editing == null) {
                    add(Collections.singletonList(result));
                } else {
                    saveRot();
                    renderAll();
                }
            }
        });
    }

    private void itemSheet(final Item item) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] d = new Dialog[1];

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(8), 0, 0, dp(12));
        ImageView iv = new ImageView(this);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(48), dp(48));
        ip.rightMargin = dp(16);
        Drawable fb = item.type == Item.WEB ? ui.letter(item.host()) : ui.tinted(R.drawable.ic_apps, ui.text2);
        if (item.type == Item.WEB) {
            iv.setBackground(ui.round(ui.surface2, 14));
            iv.setPadding(dp(8), dp(8), dp(8), dp(8));
            iv.setClipToOutline(true);
        }
        head.addView(iv, ip);
        Icons.bind(this, item, iv, fb);
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(ui.oneLine(ui.text(item.displayTitle(this), 18, ui.text, Ui.MEDIUM)));
        t.addView(ui.oneLine(ui.text(item.subtitle(), 13, ui.text2, Ui.REGULAR)));
        head.addView(t, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        c.addView(head);

        c.addView(ui.actionRow(R.drawable.ic_open, "Open", ui.accent, new View.OnClickListener() {
            @Override public void onClick(View v) {
                d[0].dismiss();
                Intent i = item.intent(EditorActivity.this);
                if (i == null) showSnack(item.displayTitle(EditorActivity.this) + " isn't installed", null, null);
                else startActivity(item.intent(EditorActivity.this, rot.sameTab));
            }
        }));
        if (item.type == Item.WEB) {
            c.addView(ui.actionRow(R.drawable.ic_edit, "Edit", ui.accent, new View.OnClickListener() {
                @Override public void onClick(View v) { d[0].dismiss(); websiteSheet(item, null); }
            }));
        }
        c.addView(ui.actionRow(R.drawable.ic_delete, "Remove", ui.danger, new View.OnClickListener() {
            @Override public void onClick(View v) { d[0].dismiss(); remove(item); }
        }));
        d[0] = ui.sheet(c);
        d[0].show();
    }

    private void textSheet() {
        Sheets.text(this, ui, items, new Sheets.TextDone() {
            @Override public void done(List<Item> parsed) {
                items.clear();
                items.addAll(parsed);
                saveRot();
                renderAll();
            }
        });
    }

}
