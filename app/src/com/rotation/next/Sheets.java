package com.rotation.next;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.drawable.BitmapDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Add/edit website sheet (live URL validation + preview) and the edit-as-text sheet. */
final class Sheets {
    private Sheets() {}

    interface WebDone { void done(Item result); }
    interface TextDone { void done(List<Item> items); }

    static void website(final Activity a, final Ui ui, final List<Item> items, final Item editing,
                        String prefill, final WebDone cb) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(ui.text(editing == null ? "Add website" : "Edit website", 22, ui.text, Ui.MEDIUM));
        TextView help = ui.text("Opens in the site\u2019s app if you have it, otherwise in your browser.",
                14, ui.text2, Ui.REGULAR);
        help.setPadding(0, ui.dp(4), 0, ui.dp(16));
        c.addView(help);

        // Address field with a Paste button
        LinearLayout fieldRow = new LinearLayout(a);
        fieldRow.setGravity(Gravity.CENTER_VERTICAL);
        fieldRow.setBackground(ui.round(ui.surface2, 16));
        final EditText url = ui.field("example.com");
        url.setBackground(null);
        url.setSingleLine(true);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setImeOptions(EditorInfo.IME_ACTION_DONE);
        fieldRow.addView(url, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        TextView paste = ui.text("Paste", 14, ui.accent, Ui.MEDIUM);
        paste.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
        paste.setBackground(ui.rippleOnly(12));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
        pp.rightMargin = ui.dp(6);
        fieldRow.addView(paste, pp);
        c.addView(fieldRow);

        // Status line
        LinearLayout st = new LinearLayout(a);
        st.setGravity(Gravity.CENTER_VERTICAL);
        st.setPadding(ui.dp(4), ui.dp(10), 0, ui.dp(4));
        final ImageView stIcon = new ImageView(a);
        LinearLayout.LayoutParams sip = new LinearLayout.LayoutParams(ui.dp(18), ui.dp(18));
        sip.rightMargin = ui.dp(8);
        st.addView(stIcon, sip);
        final TextView stText = ui.text("", 13, ui.text2, Ui.REGULAR);
        st.addView(stText, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        c.addView(st);

        // Preview card
        final LinearLayout preview = new LinearLayout(a);
        preview.setGravity(Gravity.CENTER_VERTICAL);
        preview.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        preview.setBackground(ui.roundStroke(ui.surface, 18, Ui.alpha(ui.outline, 0.9f)));
        final ImageView pIcon = new ImageView(a);
        pIcon.setBackground(ui.round(ui.surface2, 12));
        pIcon.setPadding(ui.dp(7), ui.dp(7), ui.dp(7), ui.dp(7));
        pIcon.setClipToOutline(true);
        LinearLayout.LayoutParams pip = new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42));
        pip.rightMargin = ui.dp(14);
        preview.addView(pIcon, pip);
        LinearLayout pt = new LinearLayout(a);
        pt.setOrientation(LinearLayout.VERTICAL);
        final TextView pTitle = ui.oneLine(ui.text("", 16, ui.text, Ui.MEDIUM));
        final TextView pHost = ui.oneLine(ui.text("", 13, ui.text2, Ui.REGULAR));
        pt.addView(pTitle);
        pt.addView(pHost);
        preview.addView(pt, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        preview.setVisibility(View.GONE);
        c.addView(preview, ui.lpMargins(Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));

        // Name field
        final EditText name = ui.field("Name (optional)");
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        c.addView(name, ui.lpMargins(Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));

        // Buttons
        LinearLayout btns = new LinearLayout(a);
        btns.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        btns.setPadding(0, ui.dp(20), 0, 0);
        final Dialog[] d = new Dialog[1];
        View cancel = ui.pill("Cancel", 0, 2, new View.OnClickListener() {
            @Override public void onClick(View v) { d[0].dismiss(); }
        });
        btns.addView(cancel, new LinearLayout.LayoutParams(Ui.WRAP, ui.dp(48)));
        final View ok = ui.pill(editing == null ? "Add" : "Save", editing == null ? R.drawable.ic_add : R.drawable.ic_check, 0, null);
        LinearLayout.LayoutParams okp = new LinearLayout.LayoutParams(Ui.WRAP, ui.dp(48));
        okp.leftMargin = ui.dp(8);
        btns.addView(ok, okp);
        c.addView(btns);

        final String[] fetchedTitle = new String[1];
        final int[] seq = new int[1];
        final boolean[] nameTouched = new boolean[] {editing != null && editing.title != null};

        final Runnable[] validate = new Runnable[1];
        final Runnable showError = new Runnable() {
            @Override public void run() {
                Item.Check ch = Item.checkUrl(url.getText().toString());
                if (ch.url == null && url.getText().length() > 0) {
                    setStatus(ui, stIcon, stText, R.drawable.ic_warn, ui.danger, ch.error);
                }
            }
        };
        final Runnable probe = new Runnable() {
            @Override public void run() {
                final Item.Check ch = Item.checkUrl(url.getText().toString());
                if (ch.url == null) return;
                final int my = ++seq[0];
                setStatus(ui, stIcon, stText, R.drawable.ic_globe, ui.text2, "Checking\u2026");
                Icons.probeAsync(a, ch.url, new Icons.Done<Icons.Probe>() {
                    @Override public void done(Icons.Probe p) {
                        if (my != seq[0]) return;
                        if (p.reachable && p.status < 400) {
                            setStatus(ui, stIcon, stText, R.drawable.ic_check, ui.success, "Found it");
                        } else if (p.status >= 400) {
                            setStatus(ui, stIcon, stText, R.drawable.ic_warn, ui.warn,
                                    "The site returned error " + p.status + ". You can still add it.");
                        } else {
                            setStatus(ui, stIcon, stText, R.drawable.ic_warn, ui.warn,
                                    "Couldn\u2019t reach it. You can still add it.");
                        }
                        fetchedTitle[0] = p.title;
                        String host = Icons.hostOf(ch.url);
                        pTitle.setText(p.title != null ? p.title : host);
                        pHost.setText(ch.url.replaceFirst("^https?://(www\\.)?", "").replaceFirst("/$", ""));
                        if (p.icon != null) pIcon.setImageDrawable(new BitmapDrawable(a.getResources(), p.icon));
                        else pIcon.setImageDrawable(ui.letter(host));
                        preview.setVisibility(View.VISIBLE);
                        if (!nameTouched[0] && p.title != null) name.setHint(p.title);
                    }
                });
            }
        };
        validate[0] = new Runnable() {
            @Override public void run() {
                url.removeCallbacks(showError);
                url.removeCallbacks(probe);
                seq[0]++;
                String s = url.getText().toString();
                Item.Check ch = Item.checkUrl(s);
                boolean dup = ch.url != null && (editing == null || !editing.value.equalsIgnoreCase(ch.url))
                        && Rotation.contains(items, Item.WEB, ch.url);
                ui.setEnabledLook(ok, ch.url != null && !dup);
                preview.setVisibility(View.GONE);
                if (s.trim().isEmpty()) {
                    setStatus(ui, stIcon, stText, 0, ui.text2, "Like x.com, or a full link");
                } else if (dup) {
                    setStatus(ui, stIcon, stText, R.drawable.ic_warn, ui.warn, "Already in this rotation");
                } else if (ch.url == null) {
                    setStatus(ui, stIcon, stText, 0, ui.text2, "");
                    url.postDelayed(showError, 700);
                } else {
                    setStatus(ui, stIcon, stText, R.drawable.ic_check, ui.text2, "Looks good");
                    url.postDelayed(probe, 550);
                }
            }
        };
        url.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int co, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int co) { }
            @Override public void afterTextChanged(Editable s) { validate[0].run(); }
        });
        name.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int co, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int co) { nameTouched[0] = true; }
            @Override public void afterTextChanged(Editable s) { }
        });
        paste.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ClipboardManager cm = a.getSystemService(ClipboardManager.class);
                ClipData clip = cm.getPrimaryClip();
                if (clip != null && clip.getItemCount() > 0) {
                    CharSequence t = clip.getItemAt(0).coerceToText(a);
                    if (t != null) {
                        url.setText(t.toString().trim());
                        url.setSelection(url.getText().length());
                    }
                }
            }
        });

        final Runnable submit = new Runnable() {
            @Override public void run() {
                Item.Check ch = Item.checkUrl(url.getText().toString());
                if (ch.url == null) {
                    url.removeCallbacks(showError);
                    showError.run();
                    return;
                }
                if (!ok.isEnabled()) return;
                String n = name.getText().toString().trim();
                String title = !n.isEmpty() ? n : fetchedTitle[0];
                Item result;
                if (editing != null) {
                    if (!editing.value.equalsIgnoreCase(ch.url) && n.isEmpty()) editing.title = fetchedTitle[0];
                    else editing.title = title;
                    editing.value = ch.url;
                    result = editing;
                } else {
                    result = Item.web(ch.url, title);
                }
                d[0].dismiss();
                cb.done(result);
            }
        };
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { submit.run(); }
        });
        url.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent e) {
                submit.run();
                return true;
            }
        });

        if (editing != null) {
            url.setText(editing.value);
            if (editing.title != null) name.setText(editing.title);
            nameTouched[0] = editing.title != null;
        } else if (prefill != null) {
            url.setText(prefill);
        } else {
            validate[0].run();
        }

        d[0] = ui.sheet(c);
        d[0].getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d[0].show();
        url.requestFocus();
        url.setSelection(url.getText().length());
    }

    private static void setStatus(Ui ui, ImageView icon, TextView text, int res, int color, String msg) {
        if (res == 0) icon.setVisibility(View.GONE);
        else {
            icon.setVisibility(View.VISIBLE);
            icon.setImageDrawable(ui.tinted(res, color));
        }
        text.setText(msg);
        text.setTextColor(color);
    }

    static void text(final Activity a, final Ui ui, List<Item> items, final TextDone cb) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(ui.text("Edit as text", 22, ui.text, Ui.MEDIUM));
        TextView help = ui.text("One per line: an app name, a package name or a site. "
                + "Lines starting with # are ignored.", 14, ui.text2, Ui.REGULAR);
        help.setPadding(0, ui.dp(4), 0, ui.dp(14));
        c.addView(help);

        final EditText box = ui.field("Instagram\nx.com\nhttps://news.ycombinator.com");
        box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        box.setGravity(Gravity.TOP | Gravity.START);
        box.setTypeface(android.graphics.Typeface.MONOSPACE);
        box.setTextSize(14);
        box.setMinLines(6);
        box.setMaxLines(12);
        box.setVerticalScrollBarEnabled(true);
        box.setText(Rotation.toText(a, items));
        c.addView(box);

        final TextView status = ui.text("", 13, ui.warn, Ui.REGULAR);
        status.setPadding(ui.dp(4), ui.dp(10), 0, 0);
        status.setVisibility(View.GONE);
        c.addView(status);

        LinearLayout btns = new LinearLayout(a);
        btns.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        btns.setPadding(0, ui.dp(18), 0, 0);
        final Dialog[] d = new Dialog[1];
        btns.addView(ui.pill("Cancel", 0, 2, new View.OnClickListener() {
            @Override public void onClick(View v) { d[0].dismiss(); }
        }), new LinearLayout.LayoutParams(Ui.WRAP, ui.dp(48)));
        final String[] lastWarned = new String[1];
        View save = ui.pill("Save", R.drawable.ic_check, 0, new View.OnClickListener() {
            @Override public void onClick(View v) {
                String t = box.getText().toString();
                List<String> skipped = new ArrayList<>();
                List<Item> parsed = Rotation.parseText(a, t, skipped);
                if (!skipped.isEmpty() && !t.equals(lastWarned[0])) {
                    lastWarned[0] = t;
                    StringBuilder sb = new StringBuilder("Not found: ");
                    for (int i = 0; i < skipped.size(); i++) { if (i > 0) sb.append(", "); sb.append(skipped.get(i)); }
                    sb.append(". Tap Save again to skip them.");
                    status.setText(sb.toString());
                    status.setVisibility(View.VISIBLE);
                    return;
                }
                d[0].dismiss();
                cb.done(parsed);
            }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(Ui.WRAP, ui.dp(48));
        sp.leftMargin = ui.dp(8);
        btns.addView(save, sp);
        c.addView(btns);

        d[0] = ui.sheet(c);
        d[0].show();
    }

    interface NameDone { void done(String name); }
    interface RotPicked { void picked(Rot r); }

    /** Share a rotation as a short message with an import link. */
    static void share(Activity a, Rot r) {
        Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Rotation: " + r.name)
                .putExtra(Intent.EXTRA_TEXT, r.toShareMessage());
        a.startActivity(Intent.createChooser(i, "Share \u201C" + r.name + "\u201D"));
    }

    /** One-field sheet for naming a rotation. */
    static void name(Activity a, final Ui ui, String title, String current, String okLabel, final NameDone cb) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        TextView t = ui.text(title, 22, ui.text, Ui.MEDIUM);
        t.setPadding(0, 0, 0, ui.dp(16));
        c.addView(t);
        final EditText f = ui.field("e.g. Morning check, News");
        f.setSingleLine(true);
        f.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        f.setImeOptions(EditorInfo.IME_ACTION_DONE);
        f.setText(current);
        c.addView(f);
        LinearLayout btns = new LinearLayout(a);
        btns.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        btns.setPadding(0, ui.dp(20), 0, 0);
        final Dialog[] d = new Dialog[1];
        btns.addView(ui.pill("Cancel", 0, 2, new View.OnClickListener() {
            @Override public void onClick(View v) { d[0].dismiss(); }
        }), new LinearLayout.LayoutParams(Ui.WRAP, ui.dp(48)));
        final View ok = ui.pill(okLabel, R.drawable.ic_check, 0, null);
        LinearLayout.LayoutParams okp = new LinearLayout.LayoutParams(Ui.WRAP, ui.dp(48));
        okp.leftMargin = ui.dp(8);
        btns.addView(ok, okp);
        c.addView(btns);
        final Runnable submit = new Runnable() {
            @Override public void run() {
                String n = f.getText().toString().trim();
                if (n.isEmpty()) return;
                d[0].dismiss();
                cb.done(n);
            }
        };
        ok.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { submit.run(); } });
        f.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int id, KeyEvent e) { submit.run(); return true; }
        });
        f.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int co, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int co) { }
            @Override public void afterTextChanged(Editable s) { ui.setEnabledLook(ok, s.toString().trim().length() > 0); }
        });
        ui.setEnabledLook(ok, current != null && !current.trim().isEmpty());
        d[0] = ui.sheet(c);
        d[0].getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d[0].show();
        f.requestFocus();
        f.setSelection(f.getText().length());
    }

    /** Preview of a shared rotation with an Import button. cb gets the new rotation's id. */
    static void importPreview(final Activity a, final Ui ui, final Rot shared, final NameDone cb) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(ui.text("Import rotation", 22, ui.text, Ui.MEDIUM));
        TextView sub = ui.text("\u201C" + shared.name + "\u201D \u00B7 " + shared.summary(), 14, ui.text2, Ui.REGULAR);
        sub.setPadding(0, ui.dp(4), 0, ui.dp(12));
        c.addView(sub);

        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        int missing = 0;
        for (Item it : shared.items) {
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, ui.dp(6), 0, ui.dp(6));
            ImageView iv = new ImageView(a);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34));
            ip.rightMargin = ui.dp(12);
            if (it.type == Item.WEB) {
                iv.setBackground(ui.round(ui.surface2, 10));
                iv.setPadding(ui.dp(5), ui.dp(5), ui.dp(5), ui.dp(5));
                iv.setClipToOutline(true);
            }
            r.addView(iv, ip);
            Icons.bind(a, it, iv, it.type == Item.WEB ? ui.letter(it.host()) : ui.tinted(R.drawable.ic_apps, ui.text2));
            boolean ok = it.installed(a);
            if (!ok) missing++;
            LinearLayout tt = new LinearLayout(a);
            tt.setOrientation(LinearLayout.VERTICAL);
            tt.addView(ui.oneLine(ui.text(it.displayTitle(a), 15, ui.text, Ui.REGULAR)));
            tt.addView(ui.oneLine(ui.text(ok ? it.subtitle() : "Not installed", 12,
                    ok ? ui.text2 : ui.danger, Ui.REGULAR)));
            r.addView(tt, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
            list.addView(r);
        }
        ScrollView sv = new ScrollView(a);
        sv.addView(list);
        int max = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.45f);
        sv.setLayoutParams(new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
        c.addView(sv);
        if (shared.items.size() > 7) sv.getLayoutParams().height = max;
        if (missing > 0) {
            TextView w = ui.text(missing + (missing == 1 ? " app isn\u2019t" : " apps aren\u2019t")
                    + " installed here and will be skipped.", 13, ui.warn, Ui.REGULAR);
            w.setPadding(0, ui.dp(8), 0, 0);
            c.addView(w);
        }

        LinearLayout btns = new LinearLayout(a);
        btns.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        btns.setPadding(0, ui.dp(20), 0, 0);
        final Dialog[] d = new Dialog[1];
        btns.addView(ui.pill("Cancel", 0, 2, new View.OnClickListener() {
            @Override public void onClick(View v) { d[0].dismiss(); }
        }), new LinearLayout.LayoutParams(Ui.WRAP, ui.dp(48)));
        View ok = ui.pill("Import", R.drawable.ic_import, 0, new View.OnClickListener() {
            @Override public void onClick(View v) {
                d[0].dismiss();
                Rot r = shared.copy(Rotation.uniqueName(a, shared.name));
                Rotation.put(a, r);
                a.startActivity(new Intent(a, EditorActivity.class).putExtra(EditorActivity.EXTRA_ID, r.id));
                cb.done(r.id);
            }
        });
        LinearLayout.LayoutParams okp = new LinearLayout.LayoutParams(Ui.WRAP, ui.dp(48));
        okp.leftMargin = ui.dp(8);
        btns.addView(ok, okp);
        c.addView(btns);
        d[0] = ui.sheet(c);
        d[0].show();
    }

    /** Pick one of several rotations. */
    static void pickRotation(Activity a, Ui ui, List<Rot> all, String title, final RotPicked cb) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        TextView t = ui.text(title, 22, ui.text, Ui.MEDIUM);
        t.setPadding(ui.dp(8), 0, 0, ui.dp(12));
        c.addView(t);
        final Dialog[] d = new Dialog[1];
        for (final Rot r : all) {
            c.addView(ui.actionRow(R.drawable.ic_chevron, r.name + "  \u00B7  " + r.items.size(), ui.accent,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) { d[0].dismiss(); cb.picked(r); }
                    }));
        }
        d[0] = ui.sheet(c);
        d[0].show();
    }
}
