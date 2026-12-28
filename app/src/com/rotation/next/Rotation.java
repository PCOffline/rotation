package com.rotation.next;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.regex.Pattern;

/** Storage, order (with shuffle), stepping and the notification. */
final class Rotation {
    static final String CHANNEL = "rotation";
    static final String CHANNEL_QUIET = "rotation_quiet";
    static final int NOTIF_ID = 1;
    static final int TEST_ID = 2;
    static final String MODE_NOTIF = "notif", MODE_BUTTON = "button";
    private static final Pattern PACKAGE = Pattern.compile("^[a-zA-Z][\\w]*(\\.[\\w]+)+$");
    private static final Random RNG = new Random();

    private Rotation() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("rotation", Context.MODE_PRIVATE);
    }

    // ---------- settings ----------

    /** Where the Next controls live: the notification, or the floating button. */
    static String mode(Context c) {
        SharedPreferences p = prefs(c);
        String m = p.getString("mode", null);
        if (m == null) m = p.getBoolean("overlay", false) ? MODE_BUTTON : MODE_NOTIF; // 3.0 setting
        return m;
    }
    static void setMode(Context c, String m) { prefs(c).edit().putString("mode", m).apply(); }
    static boolean overlay(Context c) { return MODE_BUTTON.equals(mode(c)); }
    static void setOverlay(Context c, boolean o) { setMode(c, o ? MODE_BUTTON : MODE_NOTIF); }
    /** Button mode with the permission to draw it. Without it the notification keeps its controls. */
    static boolean buttonShowing(Context c) { return overlay(c) && Settings.canDrawOverlays(c); }

    static boolean stepper(Context c) { return prefs(c).getBoolean("stepper", true); }
    static void setStepper(Context c, boolean on) { prefs(c).edit().putBoolean("stepper", on).apply(); }

    /** "Step 3 of 8" (pos is 0-based). */
    static String stepText(int pos, int n) {
        return "Step " + (pos + 1) + " of " + n;
    }

    /** Id of the running rotation, or null. */
    static String runningId(Context c) { return prefs(c).getString("running", null); }
    static boolean active(Context c) { return runningId(c) != null; }
    static boolean isRunning(Context c, String id) { return id != null && id.equals(runningId(c)); }

    // ---------- rotations ----------

    static List<Rot> rotations(Context c) {
        SharedPreferences p = prefs(c);
        List<Rot> out = new ArrayList<>();
        String json = p.getString("rotations", null);
        if (json == null) {
            out.add(migrate(c));
            saveAll(c, out);
            return out;
        }
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) out.add(Rot.fromJson(a.getJSONObject(i)));
        } catch (Exception ignored) { }
        return out;
    }

    /** Builds the first rotation from version 1 (text list) or 2 (single item list) data. */
    private static Rot migrate(Context c) {
        SharedPreferences p = prefs(c);
        Rot r = new Rot("My rotation");
        r.shuffle = p.getBoolean("shuffle", false);
        String v2 = p.getString("items", null);
        String v1 = p.getString("list", null);
        if (v2 != null) {
            try {
                JSONArray a = new JSONArray(v2);
                for (int i = 0; i < a.length(); i++) {
                    Item it = Item.fromJson(a.getJSONObject(i));
                    if (it != null) r.items.add(it);
                }
            } catch (Exception ignored) { }
        } else if (v1 != null) {
            r.items.addAll(parseText(c, v1, null));
        } else {
            for (String pkg : new String[] {"com.instagram.android", "com.facebook.katana", "com.twitter.android"}) {
                if (c.getPackageManager().getLaunchIntentForPackage(pkg) != null)
                    r.items.add(Item.app(pkg, Item.appLabel(c, pkg)));
            }
        }
        if (p.getBoolean("active", false)) p.edit().putString("running", r.id).remove("active").apply();
        return r;
    }

    static void saveAll(Context c, List<Rot> all) {
        JSONArray a = new JSONArray();
        for (Rot r : all) a.put(r.toJson());
        prefs(c).edit().putString("rotations", a.toString()).apply();
        refreshNotification(c);
    }

    static Rot get(Context c, String id) {
        if (id == null) return null;
        for (Rot r : rotations(c)) if (r.id.equals(id)) return r;
        return null;
    }

    /** Inserts or replaces by id. */
    static void put(Context c, Rot rot) {
        List<Rot> all = rotations(c);
        boolean found = false;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id.equals(rot.id)) { all.set(i, rot); found = true; break; }
        }
        if (!found) all.add(rot);
        saveAll(c, all);
    }

    static void delete(Context c, String id) {
        if (isRunning(c, id)) stop(c);
        List<Rot> all = rotations(c);
        for (int i = 0; i < all.size(); i++) if (all.get(i).id.equals(id)) { all.remove(i); break; }
        saveAll(c, all);
    }

    static String uniqueName(Context c, String base) {
        List<Rot> all = rotations(c);
        String name = base;
        for (int n = 2; ; n++) {
            boolean taken = false;
            for (Rot r : all) if (r.name.equalsIgnoreCase(name)) { taken = true; break; }
            if (!taken) return name;
            name = base + " " + n;
        }
    }

    /** The rotation that Next should run when nothing is running: the last one started, or the first. */
    static Rot lastOrFirst(Context c) {
        Rot r = get(c, prefs(c).getString("last", null));
        if (r != null) return r;
        List<Rot> all = rotations(c);
        return all.isEmpty() ? null : all.get(0);
    }

    static boolean contains(List<Item> items, int type, String value) {
        for (Item it : items) if (it.type == type && it.value.equalsIgnoreCase(value)) return true;
        return false;
    }

    /** Launcher apps as {label, package}, sorted by label. */
    static List<String[]> appList(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<String[]> pairs = new ArrayList<>();
        LinkedHashMap<String, Boolean> seen = new LinkedHashMap<>();
        for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(c.getPackageName()) || seen.containsKey(pkg)) continue;
            seen.put(pkg, true);
            pairs.add(new String[] {String.valueOf(ri.loadLabel(pm)).trim(), pkg});
        }
        Collections.sort(pairs, new Comparator<String[]>() {
            @Override public int compare(String[] a, String[] b) { return a[0].compareToIgnoreCase(b[0]); }
        });
        return pairs;
    }

    /** Text list -> items. Unmatched lines go to skipped (if not null). */
    static List<Item> parseText(Context c, String text, List<String> skipped) {
        List<Item> out = new ArrayList<>();
        List<String[]> apps = null;
        PackageManager pm = c.getPackageManager();
        for (String raw : text.split("\n")) {
            String s = raw.trim();
            if (s.isEmpty() || s.startsWith("#")) continue;
            String lower = s.toLowerCase(Locale.ROOT);
            if (s.contains("://") || lower.startsWith("www.")) {
                Item.Check ch = Item.checkUrl(s);
                if (ch.url != null) out.add(Item.web(ch.url, null));
                else if (skipped != null) skipped.add(s);
                continue;
            }
            if (PACKAGE.matcher(s).matches() && pm.getLaunchIntentForPackage(s) != null) {
                out.add(Item.app(s, Item.appLabel(c, s)));
                continue;
            }
            if (apps == null) apps = appList(c);
            String[] hit = null;
            for (String[] a : apps) if (a[0].equalsIgnoreCase(s)) { hit = a; break; }
            if (hit == null) for (String[] a : apps) if (a[0].toLowerCase(Locale.ROOT).startsWith(lower)) { hit = a; break; }
            if (hit != null) {
                out.add(Item.app(hit[1], hit[0]));
                continue;
            }
            Item.Check ch = Item.checkUrl(s);
            if (ch.url != null && s.contains(".")) out.add(Item.web(ch.url, null));
            else if (skipped != null) skipped.add(s);
        }
        return out;
    }

    static String toText(Context c, List<Item> items) {
        StringBuilder sb = new StringBuilder();
        for (Item it : items) sb.append(it.value).append('\n');
        return sb.toString();
    }

    // ---------- order (of the running rotation) ----------

    private static int[] readOrder(Context c) {
        String s = prefs(c).getString("order", "");
        if (s.isEmpty()) return new int[0];
        String[] parts = s.split(",");
        int[] o = new int[parts.length];
        try {
            for (int i = 0; i < parts.length; i++) o[i] = Integer.parseInt(parts[i]);
        } catch (NumberFormatException e) {
            return new int[0];
        }
        return o;
    }

    private static void writeOrder(Context c, int[] o, int pos) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < o.length; i++) { if (i > 0) sb.append(','); sb.append(o[i]); }
        prefs(c).edit().putString("order", sb.toString()).putInt("pos", pos).apply();
    }

    private static boolean valid(int[] o, int n) {
        if (o.length != n) return false;
        boolean[] seen = new boolean[n];
        for (int v : o) { if (v < 0 || v >= n || seen[v]) return false; seen[v] = true; }
        return true;
    }

    private static int[] fresh(int n, boolean shuffle) {
        int[] o = new int[n];
        for (int i = 0; i < n; i++) o[i] = i;
        if (shuffle) {
            for (int i = n - 1; i > 0; i--) { int j = RNG.nextInt(i + 1); int t = o[i]; o[i] = o[j]; o[j] = t; }
        }
        return o;
    }

    private static boolean isIdentity(int[] o) {
        for (int i = 0; i < o.length; i++) if (o[i] != i) return false;
        return true;
    }

    /** Order of the running rotation, rebuilt if the list changed under it. */
    private static int[] order(Context c, Rot r) {
        int n = r.items.size();
        int[] o = readOrder(c);
        if (!valid(o, n) || (!r.shuffle && !isIdentity(o))) {
            int pos = prefs(c).getInt("pos", -1);
            o = fresh(n, r.shuffle);
            writeOrder(c, o, Math.min(pos, n - 1));
        }
        return o;
    }

    static int position(Context c) { return prefs(c).getInt("pos", -1); }

    /** Index into r.items of the item open now, or -1. Only meaningful for the running rotation. */
    static int currentIndex(Context c, Rot r) {
        int n = r.items.size();
        if (n == 0 || !isRunning(c, r.id)) return -1;
        int pos = position(c);
        int[] o = order(c, r);
        return pos >= 0 && pos < n ? o[pos] : -1;
    }

    /** Index into r.items of what Next opens, or -1 when Next finishes the rotation. */
    static int nextIndex(Context c, Rot r) {
        int n = r.items.size();
        if (n == 0) return -1;
        int pos = position(c);
        int[] o = order(c, r);
        return pos + 1 < n ? o[pos + 1] : -1;
    }

    /** Starts a rotation from its first item (stops any other one). */
    static void start(Context c, Rot r) {
        prefs(c).edit().putString("running", r.id).putString("last", r.id).apply();
        writeOrder(c, fresh(r.items.size(), r.shuffle), -1);
        c.startForegroundService(new Intent(c, RotationService.class));
        step(c, 1);
    }

    /** Moves by delta and opens that item, skipping apps that are gone. Past the last item, it ends. */
    static boolean step(Context c, int delta) {
        Rot r = get(c, runningId(c));
        if (r == null) {
            stop(c);
            return false;
        }
        int n = r.items.size();
        if (n == 0) {
            Toast.makeText(c, r.name + " is empty", Toast.LENGTH_SHORT).show();
            return false;
        }
        int[] o = order(c, r);
        int pos = position(c);
        while (true) {
            pos += delta;
            if (pos >= n) {
                Toast.makeText(c, "\u201C" + r.name + "\u201D done", Toast.LENGTH_SHORT).show();
                stop(c);
                return false;
            }
            if (pos < 0) {
                Toast.makeText(c, "This is the first one", Toast.LENGTH_SHORT).show();
                return false;
            }
            Item it = r.items.get(o[pos]);
            Intent i = it.intent(c, r.sameTab);
            if (i == null) {
                Toast.makeText(c, "Skipped " + it.displayTitle(c) + ", it's not installed", Toast.LENGTH_SHORT).show();
                continue;
            }
            writeOrder(c, o, pos);
            try {
                c.startActivity(i);
            } catch (Exception e) {
                Toast.makeText(c, "Couldn't open " + it.displayTitle(c), Toast.LENGTH_SHORT).show();
            }
            refreshNotification(c);
            return true;
        }
    }

    // ---------- notification ----------

    static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Controls", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        if (nm.getNotificationChannel(CHANNEL_QUIET) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_QUIET, "Floating button",
                    NotificationManager.IMPORTANCE_MIN);
            ch.setDescription("Android requires this while the button is on screen");
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    static void refreshNotification(Context c) {
        if (!active(c)) return;
        c.getSystemService(NotificationManager.class).notify(NOTIF_ID, build(c));
        RotationService.refreshBubble(c);
    }

    static Notification build(Context c) {
        ensureChannel(c);
        Rot r = get(c, runningId(c));
        boolean button = buttonShowing(c);
        PendingIntent open = PendingIntent.getActivity(c, 0,
                new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(c, button ? CHANNEL_QUIET : CHANNEL)
                .setSmallIcon(R.drawable.ic_next)
                .setColor(new Ui(c).accent)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE);
        boolean stepper = stepper(c);
        if (r == null || r.items.isEmpty()) {
            b.setContentTitle("Rotation").setContentText(r == null ? "Nothing running" : r.name + " is empty");
        } else if (button) {
            int n = r.items.size(), pos = position(c);
            b.setContentTitle(r.name)
                    .setContentText(stepper && pos >= 0 ? stepText(pos, n) : "Running");
            if (stepper && pos >= 0) b.setProgress(n, pos + 1, false);
        } else {
            int n = r.items.size();
            int pos = position(c);
            int cur = currentIndex(c, r);
            int next = nextIndex(c, r);
            b.setContentTitle(next >= 0 ? "Next: " + r.items.get(next).displayTitle(c) : "Next: done");
            b.setContentText(r.name + (cur >= 0 ? " \u00B7 Now: " + r.items.get(cur).displayTitle(c) : ""));
            if (stepper && pos >= 0) {
                b.setSubText(stepText(pos, n));
                b.setProgress(n, pos + 1, false);
            }
            if (next >= 0) {
                Bitmap large = Icons.bitmapNow(c, r.items.get(next));
                if (large != null) b.setLargeIcon(large);
            }
            b.addAction(action(c, R.drawable.ic_prev, "Prev", NextActivity.ACTION_PREV, 1))
             .addAction(action(c, R.drawable.ic_next, "Next", NextActivity.ACTION_NEXT, 2));
        }
        b.addAction(new Notification.Action.Builder(
                Icon.createWithResource(c, R.drawable.ic_stop), "Stop",
                PendingIntent.getService(c, 3,
                        new Intent(c, RotationService.class).setAction(RotationService.ACTION_STOP),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        return b.build();
    }

    /** A sample of the controls notification that disappears by itself. Its buttons just open the app. */
    static void showTestNotification(Context c) {
        ensureChannel(c);
        Rot r = lastOrFirst(c);
        String now = "Instagram", next = "YouTube", name = "My rotation";
        int n = 8, pos = 2;
        Bitmap large = null;
        if (r != null && r.items.size() >= 2) {
            name = r.name;
            n = r.items.size();
            pos = Math.min(2, n - 2);
            now = r.items.get(pos).displayTitle(c);
            next = r.items.get(pos + 1).displayTitle(c);
            large = Icons.bitmapNow(c, r.items.get(pos + 1));
        }
        PendingIntent open = PendingIntent.getActivity(c, 9, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_next)
                .setColor(new Ui(c).accent)
                .setContentTitle("Next: " + next)
                .setContentText(name + " \u00B7 Now: " + now)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setShowWhen(false)
                .setTimeoutAfter(10000)
                .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_prev), "Prev", open).build())
                .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_next), "Next", open).build())
                .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_stop), "Stop", open).build());
        if (stepper(c)) {
            b.setSubText(stepText(pos, n));
            b.setProgress(n, pos + 1, false);
        }
        if (large != null) b.setLargeIcon(large);
        c.getSystemService(NotificationManager.class).notify(TEST_ID, b.build());
    }

    private static Notification.Action action(Context c, int icon, String title, String act, int req) {
        Intent i = new Intent(c, NextActivity.class).setAction(act)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        PendingIntent pi = PendingIntent.getActivity(c, req, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(Icon.createWithResource(c, icon), title, pi).build();
    }

    /** Refreshes the foreground service (button, notification style). Call from a foreground context. */
    static void startService(Context c) {
        if (active(c)) c.startForegroundService(new Intent(c, RotationService.class));
    }

    static void stop(Context c) {
        prefs(c).edit().remove("running").apply();
        c.startService(new Intent(c, RotationService.class).setAction(RotationService.ACTION_STOP));
    }
}
