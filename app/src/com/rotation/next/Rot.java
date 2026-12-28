package com.rotation.next;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** A named rotation: an ordered list of items plus its options. */
final class Rot {
    String id;
    String name;
    boolean shuffle;
    boolean sameTab;
    final List<Item> items = new ArrayList<>();

    Rot(String name) {
        this.id = UUID.randomUUID().toString().substring(0, 8);
        this.name = name;
    }

    JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("name", name);
            o.put("shuffle", shuffle);
            o.put("sameTab", sameTab);
            JSONArray a = new JSONArray();
            for (Item it : items) a.put(it.toJson());
            o.put("items", a);
        } catch (Exception ignored) { }
        return o;
    }

    static Rot fromJson(JSONObject o) {
        Rot r = new Rot(o.optString("name", "Rotation"));
        r.id = o.optString("id", r.id);
        r.shuffle = o.optBoolean("shuffle", false);
        r.sameTab = o.optBoolean("sameTab", false);
        JSONArray a = o.optJSONArray("items");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                JSONObject it = a.optJSONObject(i);
                Item item = it == null ? null : Item.fromJson(it);
                if (item != null) r.items.add(item);
            }
        }
        return r;
    }

    Rot copy(String newName) {
        Rot r = fromJson(toJson());
        r.id = new Rot("").id;
        r.name = newName;
        return r;
    }

    String summary() {
        int n = items.size();
        String s = n + (n == 1 ? " item" : " items");
        if (shuffle) s += " \u00B7 shuffled";
        if (sameTab) s += " \u00B7 one tab";
        return s;
    }

    // ---------- sharing as a link ----------

    private static final int B64 = android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP
            | android.util.Base64.NO_PADDING;
    static final String LINK_PREFIX = "https://rotation.pcoffline.dev/#1";
    private static final Pattern LINK = Pattern.compile("(?:rotation://r/|rotation\\.pcoffline\\.dev/?#|pcoffline\\.github\\.io/rotation/?#)1([A-Za-z0-9_-]+)");

    /**
     * Lines, raw-deflated, base64url, behind the link page: https://rotation.pcoffline.dev/#1<payload>.
     * The page hands the part after # to the app as rotation://r/1<payload>; it never reaches the server. Lines: name, flags (s = shuffle,
     * t = same tab), then one per item: "@package|Label" for apps, the address without https:// for sites.
     */
    String toLink() {
        try {
            StringBuilder sb = new StringBuilder(clean(name)).append('\n');
            if (shuffle) sb.append('s');
            if (sameTab) sb.append('t');
            for (Item it : items) {
                sb.append('\n');
                if (it.type == Item.APP) {
                    sb.append('@').append(it.value);
                    if (it.title != null && !it.title.isEmpty()) sb.append('|').append(clean(it.title).replace("|", "/"));
                } else {
                    String v = it.value.replaceFirst("^https://", "");
                    if (v.endsWith("/") && v.indexOf('/') == v.length() - 1) v = v.substring(0, v.length() - 1);
                    sb.append(v);
                }
            }
            byte[] raw = sb.toString().getBytes(StandardCharsets.UTF_8);
            Deflater d = new Deflater(Deflater.BEST_COMPRESSION, true);
            d.setInput(raw);
            d.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            while (!d.finished()) out.write(buf, 0, d.deflate(buf));
            d.end();
            return LINK_PREFIX + android.util.Base64.encodeToString(out.toByteArray(), B64);
        } catch (Exception e) {
            return null;
        }
    }

    private static String clean(String s) { return s.replace('\n', ' ').replace('\r', ' ').trim(); }

    private static final Pattern PKG = Pattern.compile("^[A-Za-z][\\w]*(\\.[\\w]+)+$");

    /** Finds a rotation link anywhere in the text and decodes it, or returns null. */
    static Rot fromLink(String text) {
        if (text == null) return null;
        Matcher m = LINK.matcher(text);
        if (!m.find()) return null;
        try {
            byte[] packed = android.util.Base64.decode(m.group(1), B64);
            Inflater inf = new Inflater(true);
            inf.setInput(packed);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            while (!inf.finished()) {
                int k = inf.inflate(buf);
                if (k == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                out.write(buf, 0, k);
                if (out.size() > 512 * 1024) break;
            }
            inf.end();
            String[] lines = new String(out.toByteArray(), StandardCharsets.UTF_8).split("\n", -1);
            if (lines.length < 3) return null;
            String name = lines[0].trim();
            Rot r = new Rot(name.isEmpty() ? "Shared rotation" : name);
            r.shuffle = lines[1].contains("s");
            r.sameTab = lines[1].contains("t");
            for (int i = 2; i < lines.length; i++) {
                String l = lines[i].trim();
                if (l.isEmpty()) continue;
                if (l.startsWith("@")) {
                    int bar = l.indexOf('|');
                    String pkg = bar < 0 ? l.substring(1) : l.substring(1, bar);
                    String label = bar < 0 ? null : l.substring(bar + 1).trim();
                    if (PKG.matcher(pkg).matches()) r.items.add(Item.app(pkg, label == null || label.isEmpty() ? null : label));
                } else {
                    Item.Check ch = Item.checkUrl(l);
                    if (ch.url != null) r.items.add(Item.web(ch.url, null));
                }
            }
            return r.items.isEmpty() ? null : r;
        } catch (Exception e) {
            return null;
        }
    }

    /** What the Share button sends: one line about it, then the link. */
    String toShareMessage() {
        String link = toLink();
        if (link == null) return toShareText();
        int n = items.size();
        return "Rotation \u201C" + name + "\u201D \u00B7 " + n + (n == 1 ? " item" : " items") + "\n" + link;
    }

    /** A link, or the plain-text format of 3.0. */
    static Rot parseAny(String text) {
        Rot r = fromLink(text);
        return r != null ? r : parseShared(text);
    }

    // ---------- sharing as plain text (3.0 format, still imported) ----------

    static final String HEADER = "Rotation: ";
    static final String FOOTER = "To import: share this text to the Rotation app, or copy it and tap Import.";

    String toShareText() {
        StringBuilder sb = new StringBuilder(HEADER).append(name).append('\n');
        if (shuffle || sameTab) {
            sb.append("Options: ");
            if (shuffle) sb.append("shuffle");
            if (shuffle && sameTab) sb.append(", ");
            if (sameTab) sb.append("same tab");
            sb.append('\n');
        }
        int i = 1;
        for (Item it : items) {
            sb.append(i++).append(". ");
            if (it.type == Item.APP) sb.append(it.title != null ? it.title : it.value).append(" (app: ").append(it.value).append(')');
            else sb.append(it.value);
            sb.append('\n');
        }
        sb.append('\n').append(FOOTER);
        return sb.toString();
    }

    private static final Pattern APP_LINE =
            Pattern.compile("^(?:\\d+[.)]\\s*)?(.*?)\\s*\\(app:\\s*([A-Za-z][\\w]*(?:\\.[\\w]+)+)\\)\\s*$");
    private static final Pattern NUM = Pattern.compile("^\\d+[.)]\\s*");

    /** Parses text made by toShareText(), or returns null if it isn't one. */
    static Rot parseShared(String text) {
        if (text == null) return null;
        String[] lines = text.replace("\r", "").split("\n");
        int start = -1;
        for (int i = 0; i < lines.length && i < 6; i++) {
            if (lines[i].trim().startsWith(HEADER)) { start = i; break; }
        }
        if (start < 0) return null;
        String name = lines[start].trim().substring(HEADER.length()).trim();
        Rot r = new Rot(name.isEmpty() ? "Shared rotation" : name);
        for (int i = start + 1; i < lines.length; i++) {
            String l = lines[i].trim();
            if (l.isEmpty() || l.equals(FOOTER)) continue;
            if (l.toLowerCase().startsWith("options:")) {
                String opts = l.toLowerCase();
                r.shuffle = opts.contains("shuffle");
                r.sameTab = opts.contains("same tab");
                continue;
            }
            Matcher m = APP_LINE.matcher(l);
            if (m.matches()) {
                String label = m.group(1).trim();
                r.items.add(Item.app(m.group(2), label.isEmpty() ? null : label));
                continue;
            }
            String bare = NUM.matcher(l).replaceFirst("");
            if (!NUM.matcher(l).find()) continue; // only numbered lines are items
            Item.Check ch = Item.checkUrl(bare);
            if (ch.url != null) r.items.add(Item.web(ch.url, null));
        }
        return r.items.isEmpty() ? null : r;
    }
}
