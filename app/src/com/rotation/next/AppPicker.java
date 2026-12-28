package com.rotation.next;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Full-screen, searchable, multi-select app picker. Adds in tap order. */
final class AppPicker {
    interface Picked { void picked(List<Item> chosen); }

    private final Activity a;
    private final Ui ui;
    private final List<Item> existing;
    private final Picked cb;
    private final List<String[]> all = new ArrayList<>();
    private final List<String[]> shown = new ArrayList<>();
    private final List<String> chosen = new ArrayList<>(); // packages, in tap order
    private Dialog d;
    private View addBtn;
    private TextView status;
    private Adapter adapter;

    AppPicker(Activity a, Ui ui, List<Item> existing, Picked cb) {
        this.a = a; this.ui = ui; this.existing = existing; this.cb = cb;
    }

    private int dp(float v) { return ui.dp(v); }

    void show() {
        d = new Dialog(a, ui.dark ? android.R.style.Theme_Material_NoActionBar
                : android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(ui.bg);
        col.setFitsSystemWindows(true);

        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(4), dp(8), dp(16), dp(8));
        top.addView(ui.iconButton(R.drawable.ic_back, ui.text, new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        }));
        TextView title = ui.text("Add apps", 22, ui.text, Ui.MEDIUM);
        title.setPadding(dp(8), 0, 0, 0);
        top.addView(title, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        col.addView(top);

        EditText search = ui.field("Search apps");
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setSingleLine(true);
        Drawable si = ui.tinted(R.drawable.ic_search, ui.text2);
        si.setBounds(0, 0, dp(22), dp(22));
        search.setCompoundDrawablesRelative(si, null, null, null);
        search.setCompoundDrawablePadding(dp(12));
        search.setBackground(ui.round(ui.surface2, 28));
        col.addView(search, ui.lpMargins(Ui.MATCH, Ui.WRAP, 16, 0, 16, 8));

        status = ui.text("Loading apps\u2026", 14, ui.text2, Ui.REGULAR);
        status.setPadding(dp(28), dp(16), dp(28), dp(8));
        col.addView(status);

        ListView lv = new ListView(a);
        lv.setDivider(null);
        lv.setSelector(new GradientDrawable());
        lv.setClipToPadding(false);
        lv.setPadding(dp(8), 0, dp(8), dp(96));
        adapter = new Adapter();
        lv.setAdapter(adapter);
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                String pkg = shown.get(pos)[1];
                if (Rotation.contains(existing, Item.APP, pkg)) return;
                if (chosen.contains(pkg)) chosen.remove(pkg); else chosen.add(pkg);
                adapter.notifyDataSetChanged();
                refreshButton();
            }
        });

        FrameLayout body = new FrameLayout(a);
        body.addView(lv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        LinearLayout bar = new LinearLayout(a);
        bar.setPadding(dp(16), dp(24), dp(16), dp(16));
        bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {Ui.alpha(ui.bg, 0f), ui.bg, ui.bg}));
        addBtn = ui.pill("Add apps", R.drawable.ic_add, 0, new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        addBtn.setElevation(dp(3));
        bar.addView(addBtn, new LinearLayout.LayoutParams(0, dp(56), 1f));
        body.addView(bar, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM));
        col.addView(body, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));
        refreshButton();

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { filter(s.toString()); }
        });

        d.setContentView(col);
        Window w = d.getWindow();
        w.setLayout(Ui.MATCH, Ui.MATCH);
        ui.styleWindow(w);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        w.setWindowAnimations(android.R.style.Animation_Activity);
        d.show();

        final String[] query = new String[] {""};
        Icons.POOL.execute(new Runnable() {
            @Override public void run() {
                final List<String[]> apps = Rotation.appList(a);
                Icons.MAIN.post(new Runnable() {
                    @Override public void run() {
                        all.clear();
                        all.addAll(apps);
                        filter(query[0]);
                    }
                });
            }
        });
    }

    private void filter(String q) {
        String s = q.trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (String[] app : all) {
            if (s.isEmpty() || app[0].toLowerCase(Locale.ROOT).contains(s) || app[1].contains(s)) shown.add(app);
        }
        if (all.isEmpty()) status.setText("Loading apps\u2026");
        else if (shown.isEmpty()) status.setText("Nothing called \u201C" + q.trim() + "\u201D");
        status.setVisibility(all.isEmpty() || shown.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private void refreshButton() {
        int n = chosen.size();
        Ui.setPillText(addBtn, n == 0 ? "Pick some apps" : "Add " + n + (n == 1 ? " app" : " apps"));
        ui.setEnabledLook(addBtn, n > 0);
    }

    private void finish() {
        List<Item> out = new ArrayList<>();
        for (String pkg : chosen) {
            String label = pkg;
            for (String[] app : all) if (app[1].equals(pkg)) { label = app[0]; break; }
            out.add(Item.app(pkg, label));
        }
        d.dismiss();
        cb.picked(out);
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            Holder h;
            if (convert == null) {
                h = new Holder();
                LinearLayout r = new LinearLayout(a);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setPadding(dp(12), dp(10), dp(12), dp(10));
                r.setBackground(ui.rippleOnly(18));
                h.icon = new ImageView(a);
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(44), dp(44));
                ip.rightMargin = dp(16);
                r.addView(h.icon, ip);
                LinearLayout t = new LinearLayout(a);
                t.setOrientation(LinearLayout.VERTICAL);
                h.label = ui.oneLine(ui.text("", 16, ui.text, Ui.REGULAR));
                h.pkg = ui.oneLine(ui.text("", 12, ui.text2, Ui.REGULAR));
                t.addView(h.label);
                t.addView(h.pkg);
                r.addView(t, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
                h.mark = new TextView(a);
                h.mark.setGravity(Gravity.CENTER);
                h.mark.setTypeface(Ui.MEDIUM);
                h.mark.setTextSize(12);
                r.addView(h.mark, new LinearLayout.LayoutParams(Ui.WRAP, dp(28)));
                r.setTag(h);
                convert = r;
            } else {
                h = (Holder) convert.getTag();
            }
            String[] app = shown.get(pos);
            h.label.setText(app[0]);
            h.pkg.setText(app[1]);
            Icons.bind(a, Item.app(app[1], app[0]), h.icon, ui.tinted(R.drawable.ic_apps, ui.text2));
            boolean added = Rotation.contains(existing, Item.APP, app[1]);
            int order = chosen.indexOf(app[1]);
            if (added) {
                h.mark.setText("Added");
                h.mark.setTextColor(ui.text2);
                h.mark.setBackground(null);
                h.mark.setPadding(dp(8), 0, dp(4), 0);
                h.mark.setMinWidth(0);
                convert.setAlpha(0.55f);
            } else if (order >= 0) {
                h.mark.setText(String.valueOf(order + 1));
                h.mark.setTextColor(ui.onAccent);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(ui.accent);
                h.mark.setBackground(g);
                h.mark.setPadding(0, 0, 0, 0);
                h.mark.setMinWidth(dp(28));
                convert.setAlpha(1f);
            } else {
                h.mark.setText("");
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(0);
                g.setStroke(dp(2), Ui.alpha(ui.text2, 0.6f));
                h.mark.setBackground(g);
                h.mark.setPadding(0, 0, 0, 0);
                h.mark.setMinWidth(dp(28));
                convert.setAlpha(1f);
            }
            return convert;
        }
    }

    private static final class Holder {
        ImageView icon;
        TextView label, pkg, mark;
    }
}
