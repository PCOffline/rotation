package com.rotation.next;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;

import org.json.JSONException;
import org.json.JSONObject;

import java.net.IDN;
import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;

/** One rotation entry: an installed app or a website. */
final class Item {
    static final int APP = 0, WEB = 1;
    final int type;
    String value;   // package name or normalized URL
    String title;   // app label or page title (may be null for websites)

    Item(int type, String value, String title) {
        this.type = type;
        this.value = value;
        this.title = title;
    }

    static Item app(String pkg, String label) { return new Item(APP, pkg, label); }
    static Item web(String url, String title) { return new Item(WEB, url, title); }

    JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("t", type == APP ? "app" : "web");
            o.put("v", value);
            if (title != null) o.put("n", title);
        } catch (JSONException ignored) { }
        return o;
    }

    static Item fromJson(JSONObject o) {
        String v = o.optString("v", null);
        if (v == null) return null;
        String n = o.has("n") ? o.optString("n") : null;
        return new Item("app".equals(o.optString("t")) ? APP : WEB, v, n);
    }

    String host() {
        String h = Uri.parse(value).getHost();
        return h == null ? value : h.replaceFirst("^www\\.", "");
    }

    String displayTitle(Context c) {
        if (type == APP) {
            String live = appLabel(c, value);
            return live != null ? live : (title != null ? title : value);
        }
        return title != null && !title.trim().isEmpty() ? title : host();
    }

    String subtitle() {
        if (type == APP) return value;
        String s = value.replaceFirst("^https?://(www\\.)?", "");
        if (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    boolean installed(Context c) {
        return type != APP || c.getPackageManager().getLaunchIntentForPackage(value) != null;
    }

    /** Intent to open this item, or null if the app isn't installed. */
    Intent intent(Context c) { return intent(c, false); }

    /**
     * sameTab: tags website intents with our app id. Chrome and most Chromium browsers then load
     * the page in the tab they opened for us last time instead of a new tab.
     */
    Intent intent(Context c, boolean sameTab) {
        if (type == APP) {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(value);
            return i == null ? null : i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(value))
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (sameTab) {
            i.putExtra(android.provider.Browser.EXTRA_APPLICATION_ID, c.getPackageName());
            i.putExtra("create_new_tab", false);
        }
        return i;
    }

    static String appLabel(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        try {
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    // ---------- URL validation ----------

    private static final Pattern LABEL = Pattern.compile("^(?!-)[a-z0-9-]{1,63}(?<!-)$");
    private static final Pattern TLD = Pattern.compile("^(?:[a-z]{2,63}|xn--[a-z0-9-]{1,59})$");
    private static final Pattern IPV4 = Pattern.compile("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$");

    /** Result of checking what the user typed. url is null when invalid; error says why. */
    static final class Check {
        final String url, error;
        Check(String url, String error) { this.url = url; this.error = error; }
    }

    static Check checkUrl(String input) {
        String s = input == null ? "" : input.trim();
        if (s.isEmpty()) return new Check(null, "Enter a web address");
        if (s.contains(" ")) return new Check(null, "No spaces allowed");
        String lower = s.toLowerCase(Locale.ROOT);
        if (!lower.matches("^[a-z][a-z0-9+.-]*://.*")) s = "https://" + s;
        else if (!lower.startsWith("http://") && !lower.startsWith("https://"))
            return new Check(null, "Only http and https links work");
        URI uri;
        try {
            uri = new URI(s);
        } catch (Exception e) {
            return new Check(null, "Not a valid address");
        }
        String host = uri.getHost();
        if (host == null) {
            // URI rejects some IDN hosts; try converting the authority first.
            String auth = uri.getRawAuthority();
            if (auth == null) return new Check(null, "Not a valid address");
            try {
                host = IDN.toASCII(auth.replaceFirst(":\\d+$", ""));
            } catch (Exception e) {
                return new Check(null, "Not a valid address");
            }
        }
        String ascii;
        try {
            ascii = IDN.toASCII(host).toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            return new Check(null, "Not a valid domain");
        }
        if (IPV4.matcher(ascii).matches()) {
            for (String part : ascii.split("\\.")) {
                if (Integer.parseInt(part) > 255) return new Check(null, "Not a valid IP address");
            }
        } else if (!ascii.equals("localhost")) {
            String[] labels = ascii.split("\\.", -1);
            if (labels.length < 2) return new Check(null, "Missing the ending, like " + ascii + ".com");
            for (String l : labels) {
                if (!LABEL.matcher(l).matches()) return new Check(null, "Not a valid domain");
            }
            if (!TLD.matcher(labels[labels.length - 1]).matches())
                return new Check(null, "\".".concat(labels[labels.length - 1]) + "\" isn't a domain ending");
        }
        String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        String norm = uri.getScheme().toLowerCase(Locale.ROOT) + "://" + host.toLowerCase(Locale.ROOT)
                + (uri.getPort() > 0 ? ":" + uri.getPort() : "") + path
                + (uri.getRawQuery() != null ? "?" + uri.getRawQuery() : "")
                + (uri.getRawFragment() != null ? "#" + uri.getRawFragment() : "");
        return new Check(norm, null);
    }
}
