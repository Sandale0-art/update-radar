package com.sandale0.updateradar;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Checker {
    interface Fetch {
        JSONObject get() throws Exception;
    }

    static final String UA = "Mozilla/5.0 (Linux; Android 14) UpdateRadar/1.0";

    static String get(String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setRequestProperty("User-Agent", UA);
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        InputStream in = c.getInputStream();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        in.close();
        return new String(o.toByteArray(), "UTF-8");
    }

    static String asset(Context c, String name) throws Exception {
        InputStream in = c.getAssets().open(name);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        in.close();
        return new String(o.toByteArray(), "UTF-8");
    }

    static long intervalMs(Context c) {
        try {
            double h = new JSONObject(asset(c, "config.json")).optDouble("interval_hours", 2);
            return (long) (Math.max(0.25, h) * 3600000L);
        } catch (Exception e) {
            return 2 * 3600000L;
        }
    }

    static String cached(Context c) {
        return c.getSharedPreferences("radar", 0).getString("data", "{}");
    }

    static String strip(String s, int max) {
        if (s == null) return "";
        s = s.replaceAll("\\[/?[a-zA-Z0-9_*=\\s\"'/.:#-]*\\]", " ").replaceAll("<[^>]*>", " ")
                .replaceAll("\\{STEAM_CLAN_IMAGE\\}\\S*", "").replaceAll("https?://\\S+", "")
                .replaceAll("[#*`>_]+", " ").replaceAll("\\s+", " ").trim();
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }

    static void handle(JSONObject seen, JSONArray items, List<String> changes, long now,
                       String key, String name, String color, String kind, Fetch f) throws Exception {
        JSONObject prev = seen.optJSONObject(key);
        try {
            JSONObject r = f.get();
            String ver = r.getString("version");
            String id = r.optString("id", ver);
            long changedAt = prev != null ? prev.optLong("changedAt", 0) : 0;
            JSONArray hist = prev != null && prev.optJSONArray("history") != null ? prev.getJSONArray("history") : new JSONArray();
            boolean changed = prev != null && !prev.optString("id").equals(id);
            if (changed) {
                changedAt = now;
                changes.add(name + ": " + ver);
            }
            if (prev == null || changed) {
                JSONObject h = new JSONObject();
                h.put("v", ver);
                h.put("d", r.optString("date", ""));
                h.put("at", now);
                h.put("first", prev == null);
                JSONArray nh = new JSONArray();
                nh.put(h);
                for (int i = 0; i < hist.length() && nh.length() < 8; i++) nh.put(hist.get(i));
                hist = nh;
            }
            JSONObject it = new JSONObject();
            it.put("key", key);
            it.put("name", name);
            it.put("color", color);
            it.put("kind", kind);
            it.put("version", ver);
            it.put("date", r.optString("date", ""));
            it.put("url", r.optString("url", ""));
            it.put("icon", r.optString("icon", ""));
            it.put("appid", r.optInt("appid", 0));
            it.put("details", r.optJSONObject("details"));
            it.put("history", hist);
            it.put("fresh", changedAt > 0 && now - changedAt < 86400000L);
            JSONObject s = new JSONObject();
            s.put("id", id);
            s.put("changedAt", changedAt);
            s.put("item", it);
            s.put("history", hist);
            seen.put(key, s);
            items.put(it);
        } catch (Exception e) {
            JSONObject it;
            if (prev != null && prev.optJSONObject("item") != null) {
                it = new JSONObject(prev.getJSONObject("item").toString());
            } else {
                it = new JSONObject();
                it.put("key", key);
                it.put("name", name);
                it.put("color", color);
                it.put("kind", kind);
                it.put("version", "нет данных");
            }
            it.put("error", String.valueOf(e.getMessage()));
            items.put(it);
        }
    }

    static JSONObject aptoide(String pkg) throws Exception {
        JSONObject d = new JSONObject(get("https://ws75.aptoide.com/api/7/app/get/package_name=" + URLEncoder.encode(pkg, "UTF-8")));
        JSONObject data = d.getJSONObject("nodes").getJSONObject("meta").getJSONObject("data");
        JSONObject file = data.optJSONObject("file");
        JSONObject det = new JSONObject();
        String ver = "?";
        if (file != null) {
            ver = file.optString("vername", "?");
            det.put("vercode", file.optLong("vercode"));
            long sz = file.optLong("filesize");
            if (sz > 0) det.put("size", Math.round(sz / 104857.6) / 10.0);
        }
        JSONObject stats = data.optJSONObject("stats");
        if (stats != null) {
            det.put("downloads", stats.optLong("downloads"));
            JSONObject rt = stats.optJSONObject("rating");
            double avg = rt != null ? rt.optDouble("avg", 0) : 0;
            if (avg > 0) det.put("rating", avg);
        }
        JSONObject dev = data.optJSONObject("developer");
        if (dev != null && dev.optString("name").length() > 0) det.put("developer", dev.optString("name"));
        String date = data.optString("updated", data.optString("modified", ""));
        if (date.length() > 10) date = date.substring(0, 10);
        JSONObject r = new JSONObject();
        r.put("version", ver);
        r.put("date", date);
        r.put("icon", data.optString("icon", ""));
        r.put("details", det);
        r.put("url", "https://play.google.com/store/apps/details?id=" + pkg);
        return r;
    }

    static JSONObject steam(int appid) throws Exception {
        JSONObject d = new JSONObject(get("https://api.steampowered.com/ISteamNews/GetNewsForApp/v0002/?appid=" + appid + "&count=8&maxlength=500&format=json"));
        JSONArray a = d.getJSONObject("appnews").getJSONArray("newsitems");
        JSONObject pick = a.getJSONObject(0);
        for (int i = 0; i < a.length(); i++) {
            if ("steam_community_announcements".equals(a.getJSONObject(i).optString("feedname"))) {
                pick = a.getJSONObject(i);
                break;
            }
        }
        String title = pick.optString("title", "?");
        if (title.length() > 70) title = title.substring(0, 70);
        JSONObject det = new JSONObject();
        det.put("snippet", strip(pick.optString("contents"), 280));
        det.put("author", pick.optString("author", ""));
        try {
            JSONObject p = new JSONObject(get("https://api.steampowered.com/ISteamUserStats/GetNumberOfCurrentPlayers/v1/?appid=" + appid));
            det.put("players", p.getJSONObject("response").optLong("player_count"));
        } catch (Exception e) {
            // players are optional
        }
        JSONObject r = new JSONObject();
        r.put("id", pick.optString("gid"));
        r.put("version", title);
        r.put("appid", appid);
        r.put("date", new SimpleDateFormat("yyyy-MM-dd").format(new Date(pick.optLong("date") * 1000L)));
        r.put("details", det);
        r.put("url", pick.optString("url"));
        return r;
    }

    static JSONObject github(String repo) throws Exception {
        JSONObject d = new JSONObject(get("https://api.github.com/repos/" + repo + "/releases/latest"));
        JSONObject det = new JSONObject();
        det.put("snippet", strip(d.optString("body"), 300));
        det.put("author", d.optString("name", ""));
        JSONObject r = new JSONObject();
        r.put("version", d.getString("tag_name"));
        String date = d.optString("published_at", "");
        r.put("date", date.length() > 10 ? date.substring(0, 10) : date);
        r.put("icon", "https://github.com/" + repo.split("/")[0] + ".png?size=96");
        r.put("details", det);
        r.put("url", d.optString("html_url"));
        return r;
    }

    static JSONObject news1(String q) throws Exception {
        String xml = get("https://news.google.com/rss/search?q=" + URLEncoder.encode(q, "UTF-8") + "&hl=ru&gl=RU&ceid=RU:ru");
        Matcher m = Pattern.compile("<item>.*?<title>(.*?)</title>.*?<link>(.*?)</link>.*?<pubDate>(.*?)</pubDate>", Pattern.DOTALL).matcher(xml);
        if (!m.find()) throw new Exception("нет новостей");
        String t = m.group(1).trim().replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'");
        if (t.length() > 90) t = t.substring(0, 90);
        String d = m.group(3).trim();
        if (d.length() > 16) d = d.substring(0, 16);
        JSONObject r = new JSONObject();
        r.put("version", t);
        r.put("date", d);
        r.put("url", m.group(2).trim().replace("&amp;", "&"));
        return r;
    }

    static JSONObject eol(String product) throws Exception {
        JSONArray a = new JSONArray(get("https://endoflife.date/api/" + product + ".json"));
        JSONObject o = a.getJSONObject(0);
        JSONObject r = new JSONObject();
        r.put("version", o.getString("latest"));
        r.put("date", o.optString("latestReleaseDate", ""));
        r.put("url", "https://endoflife.date/" + product);
        return r;
    }

    static synchronized JSONObject run(Context ctx, boolean background) throws Exception {
        SharedPreferences sp = ctx.getSharedPreferences("radar", 0);
        JSONObject cfg = new JSONObject(asset(ctx, "config.json"));
        JSONObject state = new JSONObject(sp.getString("state", "{\"seen\":{}}"));
        JSONObject seen = state.optJSONObject("seen");
        if (seen == null) seen = new JSONObject();
        long now = System.currentTimeMillis();
        JSONArray items = new JSONArray();
        List<String> changes = new ArrayList<String>();

        JSONArray apps = cfg.optJSONArray("apps");
        for (int i = 0; apps != null && i < apps.length(); i++) {
            final JSONObject a = apps.getJSONObject(i);
            handle(seen, items, changes, now, "app:" + a.getString("package"), a.getString("name"), a.optString("color", "#3a3f55"), "app", new Fetch() {
                public JSONObject get() throws Exception {
                    return aptoide(a.getString("package"));
                }
            });
        }
        JSONArray st = cfg.optJSONArray("steam");
        for (int i = 0; st != null && i < st.length(); i++) {
            final JSONObject g = st.getJSONObject(i);
            handle(seen, items, changes, now, "steam:" + g.getInt("appid"), g.getString("name"), g.optString("color", "#3a3f55"), "steam", new Fetch() {
                public JSONObject get() throws Exception {
                    return steam(g.getInt("appid"));
                }
            });
        }
        JSONArray gh = cfg.optJSONArray("github");
        for (int i = 0; gh != null && i < gh.length(); i++) {
            final JSONObject g = gh.getJSONObject(i);
            handle(seen, items, changes, now, "gh:" + g.getString("repo"), g.getString("name"), g.optString("color", "#3a3f55"), "github", new Fetch() {
                public JSONObject get() throws Exception {
                    return github(g.getString("repo"));
                }
            });
        }

        JSONArray dv = cfg.optJSONArray("devices");
        for (int i = 0; dv != null && i < dv.length(); i++) {
            final JSONObject g = dv.getJSONObject(i);
            handle(seen, items, changes, now, "dev:" + g.getString("id"), g.getString("name"), g.optString("color", "#3a3f55"), "device", new Fetch() {
                public JSONObject get() throws Exception {
                    if ("eol".equals(g.optString("type"))) return eol(g.getString("product"));
                    return news1(g.getString("query"));
                }
            });
        }

        state.put("seen", seen);
        JSONObject data = new JSONObject();
        data.put("updated", now);
        data.put("items", items);
        sp.edit().putString("state", state.toString()).putString("data", data.toString()).apply();
        if (background && !changes.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (String c : changes) {
                if (sb.length() > 0) sb.append("; ");
                sb.append(c);
            }
            notifyUser(ctx, sb.toString());
        }
        return data;
    }

    static void notifyUser(Context ctx, String text) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel("updates", "Обновления", NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent pi = PendingIntent.getActivity(ctx, 0, new Intent(ctx, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(ctx, "updates")
                    .setSmallIcon(android.R.drawable.stat_notify_sync)
                    .setContentTitle("Radar: новое")
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build();
            nm.notify(7, n);
        } catch (Exception e) {
            // notifications may be denied
        }
    }
}
