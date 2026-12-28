package com.rotation.next;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** App icons and website favicons, loaded off the main thread and cached. */
final class Icons {
    private Icons() {}

    static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Drawable> APP = new LruCache<>(200);
    private static final LruCache<String, Bitmap> FAV = new LruCache<>(100);
    private static final Set<String> MISSING = new HashSet<>();
    private static final String UA = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36";

    interface Done<T> { void done(T value); }

    static Drawable appNow(Context c, String pkg) {
        Drawable d = APP.get(pkg);
        if (d != null) return d;
        try {
            d = c.getPackageManager().getApplicationIcon(pkg);
            APP.put(pkg, d);
            return d;
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    /** Sets the item's icon on iv, async. fallback shows while loading or if nothing is found. */
    static void bind(final Context c, final Item item, final ImageView iv, final Drawable fallback) {
        final String key = item.type + ":" + item.value;
        iv.setTag(key);
        if (item.type == Item.APP) {
            Drawable cached = APP.get(item.value);
            if (cached != null) { iv.setImageDrawable(cached); return; }
            iv.setImageDrawable(fallback);
            POOL.execute(new Runnable() {
                @Override public void run() {
                    final Drawable d = appNow(c, item.value);
                    MAIN.post(new Runnable() {
                        @Override public void run() {
                            if (key.equals(iv.getTag())) iv.setImageDrawable(d != null ? d : fallback);
                        }
                    });
                }
            });
            return;
        }
        final String host = item.host();
        Bitmap b = FAV.get(host);
        if (b != null) { iv.setImageDrawable(new BitmapDrawable(c.getResources(), b)); return; }
        iv.setImageDrawable(fallback);
        if (MISSING.contains(host)) return;
        POOL.execute(new Runnable() {
            @Override public void run() {
                final Bitmap got = favicon(c, item.value);
                MAIN.post(new Runnable() {
                    @Override public void run() {
                        if (got != null && key.equals(iv.getTag()))
                            iv.setImageDrawable(new BitmapDrawable(c.getResources(), got));
                    }
                });
            }
        });
    }

    /** Bitmap for the notification: cached only, never blocks on network. */
    static Bitmap bitmapNow(Context c, Item item) {
        if (item.type == Item.APP) {
            Drawable d = appNow(c, item.value);
            return d == null ? null : toBitmap(d, 128);
        }
        Bitmap b = FAV.get(item.host());
        if (b == null) b = readDisk(c, item.host());
        return b;
    }

    static Bitmap toBitmap(Drawable d, int size) {
        if (d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() != null) {
            return ((BitmapDrawable) d).getBitmap();
        }
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        d.setBounds(0, 0, size, size);
        d.draw(cv);
        return b;
    }

    // ---------- favicons ----------

    private static File dir(Context c) {
        File f = new File(c.getCacheDir(), "favicons");
        if (!f.exists()) f.mkdirs();
        return f;
    }

    private static Bitmap readDisk(Context c, String host) {
        File f = new File(dir(c), host + ".png");
        if (!f.exists()) return null;
        Bitmap b = BitmapFactory.decodeFile(f.getPath());
        if (b != null) FAV.put(host, b);
        return b;
    }

    /** Blocking. Disk cache first, then network. */
    static Bitmap favicon(Context c, String url) {
        String host = hostOf(url);
        Bitmap b = FAV.get(host);
        if (b != null) return b;
        b = readDisk(c, host);
        if (b != null) return b;
        Probe p = probe(c, url);
        return p.icon;
    }

    static final class Probe {
        boolean reachable;
        int status;
        String title;
        Bitmap icon;
    }

    /** Async probe for the add-website sheet. */
    static void probeAsync(final Context c, final String url, final Done<Probe> cb) {
        POOL.execute(new Runnable() {
            @Override public void run() {
                final Probe p = probe(c, url);
                MAIN.post(new Runnable() { @Override public void run() { cb.done(p); } });
            }
        });
    }

    /** Async title lookup for items added without one. */
    static void titleAsync(final Context c, final String url, final Done<String> cb) {
        POOL.execute(new Runnable() {
            @Override public void run() {
                final Probe p = probe(c, url);
                MAIN.post(new Runnable() { @Override public void run() { cb.done(p.title); } });
            }
        });
    }

    private static final Pattern LINK = Pattern.compile("<link\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern TITLE = Pattern.compile("<title[^>]*>(.*?)</title>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern OG_TITLE = Pattern.compile(
            "<meta[^>]+property=[\"']og:site_name[\"'][^>]+content=[\"']([^\"']+)", Pattern.CASE_INSENSITIVE);

    private static String attr(String tag, String name) {
        Matcher m = Pattern.compile("\\b" + name + "\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))",
                Pattern.CASE_INSENSITIVE).matcher(tag);
        if (!m.find()) return null;
        return m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(4);
    }

    static String hostOf(String url) {
        try {
            String h = new URL(url).getHost().toLowerCase(Locale.ROOT);
            return h.replaceFirst("^www\\.", "");
        } catch (Exception e) {
            return url;
        }
    }

    /** Blocking: fetches the page, its title and best icon, and caches the icon. */
    static Probe probe(Context c, String url) {
        Probe p = new Probe();
        String host = hostOf(url);
        List<String[]> candidates = new ArrayList<>(); // {url, score}
        URL base;
        try {
            base = new URL(url);
        } catch (Exception e) {
            return p;
        }
        try {
            Fetch f = fetch(url, 512 * 1024);
            if (f != null) {
                p.status = f.status;
                p.reachable = f.status > 0 && f.status < 500;
                base = f.finalUrl;
                if (f.body != null && f.status < 400) {
                    String html = new String(f.body, "UTF-8");
                    Matcher og = OG_TITLE.matcher(html);
                    Matcher t = TITLE.matcher(html);
                    String title = og.find() ? og.group(1) : t.find() ? t.group(1) : null;
                    if (title != null) {
                        title = Html.fromHtml(title.trim().replaceAll("\\s+", " "), 0).toString().trim();
                        if (!title.isEmpty() && title.length() <= 80) p.title = title;
                        else if (title.length() > 80) p.title = title.substring(0, 77) + "\u2026";
                    }
                    Matcher m = LINK.matcher(html);
                    while (m.find()) {
                        String tag = m.group();
                        String rel = attr(tag, "rel");
                        String href = attr(tag, "href");
                        if (rel == null || href == null) continue;
                        rel = rel.toLowerCase(Locale.ROOT);
                        if (!rel.contains("icon")) continue;
                        String type = attr(tag, "type");
                        if (href.toLowerCase(Locale.ROOT).contains(".svg")
                                || (type != null && type.contains("svg"))) continue;
                        int score = rel.contains("apple-touch") ? 2000 : 0;
                        String sizes = attr(tag, "sizes");
                        if (sizes != null) {
                            Matcher sm = Pattern.compile("(\\d+)x\\d+").matcher(sizes);
                            if (sm.find()) score += Math.min(512, Integer.parseInt(sm.group(1)));
                        } else if (score == 0) {
                            score = 32;
                        }
                        try {
                            candidates.add(new String[] {new URL(base, Html.fromHtml(href, 0).toString()).toString(),
                                    String.valueOf(score)});
                        } catch (Exception ignored) { }
                    }
                }
            }
        } catch (Exception ignored) { }

        java.util.Collections.sort(candidates, new java.util.Comparator<String[]>() {
            @Override public int compare(String[] a, String[] b) {
                return Integer.parseInt(b[1]) - Integer.parseInt(a[1]);
            }
        });
        String root = base.getProtocol() + "://" + base.getHost();
        candidates.add(new String[] {root + "/apple-touch-icon.png", "0"});
        candidates.add(new String[] {root + "/favicon.ico", "0"});

        for (int i = 0; i < candidates.size() && i < 6; i++) {
            try {
                Fetch f = fetch(candidates.get(i)[0], 1024 * 1024);
                if (f == null || f.body == null || f.status >= 400) continue;
                Bitmap b = BitmapFactory.decodeByteArray(f.body, 0, f.body.length);
                if (b == null || b.getWidth() < 16) continue;
                if (b.getWidth() > 192) b = Bitmap.createScaledBitmap(b, 192, 192 * b.getHeight() / b.getWidth(), true);
                p.icon = b;
                break;
            } catch (Exception ignored) { }
        }
        if (p.icon != null) {
            FAV.put(host, p.icon);
            try {
                FileOutputStream out = new FileOutputStream(new File(dir(c), host + ".png"));
                p.icon.compress(Bitmap.CompressFormat.PNG, 100, out);
                out.close();
            } catch (Exception ignored) { }
        } else {
            synchronized (MISSING) { MISSING.add(host); }
        }
        return p;
    }

    static final class Fetch {
        int status;
        byte[] body;
        URL finalUrl;
    }

    /** GET with manual redirects (also across http/https). */
    static Fetch fetch(String url, int maxBytes) throws Exception {
        URL u = new URL(url);
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection con = (HttpURLConnection) u.openConnection();
            con.setInstanceFollowRedirects(false);
            con.setConnectTimeout(7000);
            con.setReadTimeout(7000);
            con.setRequestProperty("User-Agent", UA);
            con.setRequestProperty("Accept", "text/html,image/*,*/*;q=0.8");
            try {
                int code = con.getResponseCode();
                if (code >= 300 && code < 400 && con.getHeaderField("Location") != null) {
                    u = new URL(u, con.getHeaderField("Location"));
                    continue;
                }
                Fetch f = new Fetch();
                f.status = code;
                f.finalUrl = u;
                InputStream in = code >= 400 ? con.getErrorStream() : con.getInputStream();
                if (in != null) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0 && bo.size() < maxBytes) bo.write(buf, 0, n);
                    in.close();
                    f.body = bo.toByteArray();
                }
                return f;
            } finally {
                con.disconnect();
            }
        }
        return null;
    }
}
