package com.rotation.next;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Home: the running rotation, all rotations, new / import, and the controls settings. */
public class MainActivity extends Activity {
    private Ui ui;
    private FrameLayout root;
    private LinearLayout nowBox, listBox, clipBox;
    private TextView headerSub;
    private Controls controls;
    private View snack;
    private final Runnable hideSnack = new Runnable() {
        @Override public void run() { if (snack != null) snack.animate().alpha(0f).setDuration(180).start(); }
    };

    private int dp(float v) { return ui.dp(v); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Ui.applyTheme(this);
        super.onCreate(savedInstanceState);
        ui = new Ui(this);
        ui.styleWindow(getWindow());
        build();
        handleIncoming(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIncoming(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Rotation.startService(this);
        render();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) checkClipboard();
    }

    private void build() {
        root = new FrameLayout(this);
        root.setBackgroundColor(ui.bg);
        root.setFitsSystemWindows(true);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(20), dp(16), dp(40));
        scroll.addView(col);
        root.addView(scroll);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(8), dp(8), dp(8), dp(16));
        head.addView(ui.text("Rotation", 32, ui.text, Ui.MEDIUM));
        headerSub = ui.text("", 14, ui.text2, Ui.REGULAR);
        head.addView(headerSub);
        col.addView(head);

        clipBox = new LinearLayout(this);
        clipBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(clipBox);

        nowBox = new LinearLayout(this);
        nowBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(nowBox);

        TextView label = ui.label("ROTATIONS");
        label.setPadding(dp(8), dp(12), dp(8), dp(10));
        col.addView(label);

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(listBox);

        LinearLayout adds = new LinearLayout(this);
        adds.setPadding(0, dp(4), 0, 0);
        View newBtn = ui.pill("New rotation", R.drawable.ic_add, 1, new View.OnClickListener() {
            @Override public void onClick(View v) { newRotation(); }
        });
        View importBtn = ui.pill("Import", R.drawable.ic_import, 1, new View.OnClickListener() {
            @Override public void onClick(View v) { importFromClipboard(); }
        });
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, Ui.WRAP, 1.3f);
        a1.rightMargin = dp(6);
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, Ui.WRAP, 1f);
        a2.leftMargin = dp(6);
        adds.addView(newBtn, a1);
        adds.addView(importBtn, a2);
        col.addView(adds);

        TextView sl = ui.label("SETTINGS");
        sl.setPadding(dp(8), dp(28), dp(8), dp(10));
        col.addView(sl);
        controls = new Controls(this, ui);
        col.addView(controls.view);

        setContentView(root);
    }

    private void render() {
        List<Rot> all = Rotation.rotations(this);
        int n = all.size();
        headerSub.setText(n + (n == 1 ? " rotation" : " rotations"));
        renderNowCard();
        listBox.removeAllViews();
        for (Rot r : all) listBox.addView(card(r));
        controls.render();
    }

    void renderNowCard() {
        nowBox.removeAllViews();
        final Rot r = Rotation.get(this, Rotation.runningId(this));
        if (r == null) return;
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(20), dp(16), dp(16), dp(16));
        c.setBackground(ui.ripple(ui.round(ui.accentSoft, 24), 24));
        TextView l = ui.text("RUNNING", 11, ui.onAccentSoft, Ui.MEDIUM);
        l.setLetterSpacing(0.1f);
        l.setAlpha(0.8f);
        c.addView(l);
        c.addView(ui.oneLine(ui.text(r.name, 20, ui.onAccentSoft, Ui.MEDIUM)));
        int n = r.items.size();
        int pos = Rotation.position(this);
        int cur = Rotation.currentIndex(this, r);
        int next = Rotation.nextIndex(this, r);
        String sub = (cur >= 0 ? r.items.get(cur).displayTitle(this) : n + " items")
                + (next >= 0 ? "  \u2192  " + r.items.get(next).displayTitle(this) : "  \u2192  finish");
        TextView s = ui.oneLine(ui.text(sub, 14, ui.onAccentSoft, Ui.REGULAR));
        s.setAlpha(0.85f);
        c.addView(s);
        if (Rotation.stepper(this) && n > 0 && pos >= 0) c.addView(stepper(pos, n));
        LinearLayout btns = new LinearLayout(this);
        btns.setPadding(0, dp(14), 0, 0);
        View stop = ui.pill("Stop", R.drawable.ic_stop, 2, new View.OnClickListener() {
            @Override public void onClick(View v) { Rotation.stop(MainActivity.this); render(); }
        });
        View nx = ui.pill("Next", R.drawable.ic_next, 0, new View.OnClickListener() {
            @Override public void onClick(View v) { Rotation.step(MainActivity.this, 1); }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        sp.rightMargin = dp(8);
        btns.addView(stop, sp);
        btns.addView(nx, new LinearLayout.LayoutParams(0, dp(48), 1.4f));
        c.addView(btns);
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { open(r); }
        });
        nowBox.addView(c, ui.lpMargins(Ui.MATCH, Ui.WRAP, 0, 0, 0, 8));
    }

    /** Segments (one per item, up to 24) or a bar, with "Step 3 of 8". */
    private View stepper(int pos, int n) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(12), 0, 0);
        LinearLayout segs = new LinearLayout(this);
        int done = ui.onAccentSoft, todo = Ui.alpha(ui.onAccentSoft, 0.22f);
        if (n <= 24) {
            for (int i = 0; i < n; i++) {
                View seg = new View(this);
                seg.setBackground(ui.round(i <= pos ? done : todo, 3));
                if (i == pos) seg.setScaleY(1.5f);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(5), 1f);
                if (i < n - 1) lp.rightMargin = dp(n > 14 ? 2 : 4);
                segs.addView(seg, lp);
            }
        } else {
            View a = new View(this);
            a.setBackground(ui.round(done, 3));
            View b = new View(this);
            b.setBackground(ui.round(todo, 3));
            segs.addView(a, new LinearLayout.LayoutParams(0, dp(5), pos + 1));
            segs.addView(b, new LinearLayout.LayoutParams(0, dp(5), Math.max(0.001f, n - pos - 1)));
        }
        box.addView(segs, new LinearLayout.LayoutParams(Ui.MATCH, dp(8)));
        TextView t = ui.text(Rotation.stepText(pos, n), 13, ui.onAccentSoft, Ui.MEDIUM);
        t.setPadding(0, dp(4), 0, 0);
        box.addView(t);
        return box;
    }

    private View card(final Rot r) {
        boolean running = Rotation.isRunning(this, r.id);
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(16), dp(14), dp(10), dp(14));
        c.setBackground(ui.ripple(running ? ui.roundStroke(ui.surface, 22, ui.accent) : ui.round(ui.surface, 22), 22));
        c.addView(stack(r), new LinearLayout.LayoutParams(dp(68), dp(40)));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(12), 0, dp(8), 0);
        t.addView(ui.oneLine(ui.text(r.name, 17, ui.text, Ui.MEDIUM)));
        t.addView(ui.oneLine(ui.text(r.summary(), 13, ui.text2, Ui.REGULAR)));
        c.addView(t, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        ImageView play = new ImageView(this);
        play.setImageDrawable(ui.tinted(running ? R.drawable.ic_next : R.drawable.ic_play, ui.onAccent));
        play.setScaleType(ImageView.ScaleType.CENTER);
        GradientDrawable g = ui.oval(ui.accent);
        play.setBackground(ui.ripple(g, 24));
        play.setElevation(dp(2));
        ui.setEnabledLook(play, !r.items.isEmpty());
        play.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (Rotation.isRunning(MainActivity.this, r.id)) Rotation.step(MainActivity.this, 1);
                else startRot(r);
            }
        });
        c.addView(play, new LinearLayout.LayoutParams(dp(48), dp(48)));
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { open(r); }
        });
        c.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { cardSheet(r); return true; }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
        lp.bottomMargin = dp(8);
        c.setLayoutParams(lp);
        return c;
    }

    /** Up to three overlapping item icons. */
    private View stack(Rot r) {
        FrameLayout f = new FrameLayout(this);
        int shown = Math.min(3, r.items.size());
        if (shown == 0) {
            ImageView e = new ImageView(this);
            e.setImageDrawable(ui.tinted(R.drawable.ic_add, ui.text2));
            e.setScaleType(ImageView.ScaleType.CENTER);
            e.setBackground(ui.round(ui.surface2, 12));
            f.addView(e, new FrameLayout.LayoutParams(dp(40), dp(40)));
            return f;
        }
        for (int i = shown - 1; i >= 0; i--) {
            Item it = r.items.get(i);
            ImageView iv = new ImageView(this);
            iv.setBackground(ui.roundStroke(ui.surface2, 12, ui.surface));
            iv.setPadding(dp(5), dp(5), dp(5), dp(5));
            iv.setClipToOutline(true);
            Drawable fb = it.type == Item.WEB ? ui.letter(it.host()) : ui.tinted(R.drawable.ic_apps, ui.text2);
            Icons.bind(this, it, iv, fb);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER_VERTICAL);
            lp.leftMargin = dp(i * 15);
            iv.setElevation(dp(3 - i));
            f.addView(iv, lp);
        }
        return f;
    }

    private void open(Rot r) {
        startActivity(new Intent(this, EditorActivity.class).putExtra(EditorActivity.EXTRA_ID, r.id));
    }

    private void startRot(Rot r) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingStart = r.id;
            requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 1);
            return;
        }
        Rotation.start(this, r);
    }

    private String pendingStart;

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        if (requestCode == 7) { controls.onNotificationPermission(); return; }
        Rot r = Rotation.get(this, pendingStart);
        pendingStart = null;
        if (r != null) Rotation.start(this, r);
    }

    private void newRotation() {
        Sheets.name(this, ui, "New rotation", "", "Create", new Sheets.NameDone() {
            @Override public void done(String name) {
                Rot r = new Rot(Rotation.uniqueName(MainActivity.this, name));
                Rotation.put(MainActivity.this, r);
                open(r);
            }
        });
    }

    private void cardSheet(final Rot r) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        TextView h = ui.oneLine(ui.text(r.name, 20, ui.text, Ui.MEDIUM));
        h.setPadding(dp(8), 0, 0, dp(12));
        c.addView(h);
        final Dialog[] d = new Dialog[1];
        c.addView(ui.actionRow(R.drawable.ic_edit, "Edit", ui.accent, new View.OnClickListener() {
            @Override public void onClick(View v) { d[0].dismiss(); open(r); }
        }));
        c.addView(ui.actionRow(R.drawable.ic_share, "Share", ui.accent, new View.OnClickListener() {
            @Override public void onClick(View v) { d[0].dismiss(); Sheets.share(MainActivity.this, r); }
        }));
        c.addView(ui.actionRow(R.drawable.ic_link, "Copy link", ui.accent, new View.OnClickListener() {
            @Override public void onClick(View v) {
                d[0].dismiss();
                String msg = r.toShareMessage();
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Rotation", msg));
                Rotation.prefs(MainActivity.this).edit().putString("clipSeen", msg).apply();
                showSnack("Link copied", null, null);
            }
        }));
        c.addView(ui.actionRow(R.drawable.ic_copy, "Duplicate", ui.accent, new View.OnClickListener() {
            @Override public void onClick(View v) {
                d[0].dismiss();
                Rotation.put(MainActivity.this, r.copy(Rotation.uniqueName(MainActivity.this, r.name + " copy")));
                render();
            }
        }));
        c.addView(ui.actionRow(R.drawable.ic_delete, "Delete", ui.danger, new View.OnClickListener() {
            @Override public void onClick(View v) {
                d[0].dismiss();
                final List<Rot> before = Rotation.rotations(MainActivity.this);
                final boolean wasRunning = Rotation.isRunning(MainActivity.this, r.id);
                Rotation.delete(MainActivity.this, r.id);
                render();
                showSnack("Deleted " + r.name, "Undo", new Runnable() {
                    @Override public void run() {
                        Rotation.saveAll(MainActivity.this, before);
                        render();
                        if (wasRunning) showSnack("Restored", null, null);
                    }
                });
            }
        }));
        d[0] = ui.sheet(c);
        d[0].show();
    }

    private void showSnack(String msg, String action, final Runnable onAction) {
        if (snack != null) root.removeView(snack);
        LinearLayout s = new LinearLayout(this);
        s.setGravity(Gravity.CENTER_VERTICAL);
        s.setPadding(dp(18), dp(6), dp(8), dp(6));
        s.setMinimumHeight(dp(52));
        s.setBackground(ui.round(ui.dark ? 0xFFE3E4E9 : 0xFF2E3036, 14));
        s.setElevation(dp(6));
        s.addView(ui.oneLine(ui.text(msg, 14, ui.dark ? 0xFF1A1C21 : 0xFFF1F1F5, Ui.REGULAR)),
                new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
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
        lp.setMargins(dp(16), 0, dp(16), dp(20));
        snack = s;
        root.addView(s, lp);
        s.setAlpha(0f);
        s.animate().alpha(1f).setDuration(180).start();
        root.removeCallbacks(hideSnack);
        root.postDelayed(hideSnack, 4000);
    }

    // ---------- import: links, shared text, clipboard ----------

    private String clipText() {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        ClipData clip = cm.getPrimaryClip();
        if (clip != null && clip.getItemCount() > 0) {
            CharSequence t = clip.getItemAt(0).coerceToText(this);
            if (t != null) return t.toString();
        }
        return null;
    }

    private void importFromClipboard() {
        Rot r = Rot.parseAny(clipText());
        if (r == null) {
            showSnack("Nothing to import. Copy a rotation link first", null, null);
            return;
        }
        clipBox.removeAllViews();
        importPreview(r);
    }

    /** When a new clip holds a rotation link, offers to import it once. */
    private void checkClipboard() {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        if (!cm.hasPrimaryClip()) return;
        ClipDescription desc = cm.getPrimaryClipDescription();
        if (desc == null || !desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN)) return;
        long ts = desc.getTimestamp();
        if (ts != 0 && ts == Rotation.prefs(this).getLong("clipTs", -1)) return;
        Rotation.prefs(this).edit().putLong("clipTs", ts).apply();
        final String text = clipText();
        if (text == null || text.equals(Rotation.prefs(this).getString("clipSeen", null))) return;
        final Rot r = Rot.fromLink(text);
        if (r == null) return;
        clipBox.removeAllViews();
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(16), dp(12), dp(8), dp(12));
        c.setBackground(ui.roundStroke(ui.surface, 22, ui.accent));
        ImageView iv = ui.icon(R.drawable.ic_link, ui.accent, 22);
        ((LinearLayout.LayoutParams) iv.getLayoutParams()).rightMargin = dp(14);
        c.addView(iv);
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(ui.oneLine(ui.text("Import \u201C" + r.name + "\u201D?", 15, ui.text, Ui.MEDIUM)));
        t.addView(ui.oneLine(ui.text("From your clipboard \u00B7 " + r.summary(), 13, ui.text2, Ui.REGULAR)));
        c.addView(t, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        c.addView(ui.iconButton(R.drawable.ic_close, ui.text2, new View.OnClickListener() {
            @Override public void onClick(View v) {
                Rotation.prefs(MainActivity.this).edit().putString("clipSeen", text).apply();
                clipBox.removeAllViews();
            }
        }));
        View go = ui.pill("Import", 0, 0, new View.OnClickListener() {
            @Override public void onClick(View v) {
                Rotation.prefs(MainActivity.this).edit().putString("clipSeen", text).apply();
                clipBox.removeAllViews();
                importPreview(r);
            }
        });
        c.addView(go, new LinearLayout.LayoutParams(Ui.WRAP, dp(40)));
        clipBox.addView(c, ui.lpMargins(Ui.MATCH, Ui.WRAP, 0, 0, 0, 10));
    }

    private void importPreview(Rot r) {
        Sheets.importPreview(this, ui, r, new Sheets.NameDone() {
            @Override public void done(String unused) { render(); }
        });
    }

    private static final Pattern URL = Pattern.compile("https?://\\S+");

    private void handleIncoming(Intent intent) {
        if (intent == null) return;
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            final Rot r = Rot.fromLink(intent.getData().toString());
            setIntent(new Intent(this, MainActivity.class));
            root.post(new Runnable() {
                @Override public void run() {
                    if (r != null) importPreview(r);
                    else showSnack("This link is broken", null, null);
                }
            });
            return;
        }
        if (!Intent.ACTION_SEND.equals(intent.getAction())) return;
        final String text = intent.getStringExtra(Intent.EXTRA_TEXT);
        setIntent(new Intent(this, MainActivity.class));
        if (text == null) return;
        final Rot shared = Rot.parseAny(text);
        root.post(new Runnable() {
            @Override public void run() {
                if (shared != null) {
                    importPreview(shared);
                    return;
                }
                Matcher m = URL.matcher(text);
                final String url = m.find() ? m.group() : text.trim();
                List<Rot> all = Rotation.rotations(MainActivity.this);
                if (all.size() == 1) {
                    addUrlTo(all.get(0), url);
                } else {
                    Sheets.pickRotation(MainActivity.this, ui, all, "Add to which rotation?", new Sheets.RotPicked() {
                        @Override public void picked(Rot r) { addUrlTo(r, url); }
                    });
                }
            }
        });
    }

    private void addUrlTo(Rot r, String url) {
        startActivity(new Intent(this, EditorActivity.class)
                .putExtra(EditorActivity.EXTRA_ID, r.id).putExtra("addUrl", url));
    }
}
