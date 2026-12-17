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

    static void handle(JSONObject seen, JSONArray items, List<String> changes, long now,
                       String key, String name, String icon, String kind, Fetch f) throws Exception {
        try {
            JSONObject r = f.get();
            String ver = r.getString("version");
            String id = r.optString("id", ver);
            JSONObject prev = seen.optJSONObject(key);
            long changedAt = prev != null ? prev.optLong("changedAt", 0) : 0;
            if (prev != null && !prev.optString("id").equals(id)) {
                changedAt = now;
                changes.add(name + ": " + ver);
            }
            JSONObject it = new JSONObject();
            it.put("key", key);
            it.put("name", name);
            it.put("icon", icon);
            it.put("kind", kind);
            it.put("version", ver);
            it.put("date", r.optString("date", ""));
            it.put("url", r.optString("url", ""));
            it.put("fresh", changedAt > 0 && now - changedAt < 86400000L);
            JSONObject s = new JSONObject();
            s.put("id", id);
            s.put("changedAt", changedAt);
            s.put("item", it);
            seen.put(key, s);
            items.put(it);
        } catch (Exception e) {
            JSONObject prev = seen.optJSONObject(key);
            JSONObject it;
            if (prev != null && prev.optJSONObject("item") != null) {
                it = new JSONObject(prev.getJSONObject("item").toString());
            } else {
                it = new JSONObject();
                it.put("key", key);
                it.put("name", name);
                it.put("icon", icon);
                it.put("kind", kind);
                it.put("version", "нет данных");
                it.put("date", "");
                it.put("url", "");
            }
            it.put("error", String.valueOf(e.getMessage()));
            items.put(it);
        }
    }

    static JSONObject aptoide(String pkg) throws Exception {
        JSONObject d = new JSONObject(get("https://ws75.aptoide.com/api/7/app/get/package_name=" + URLEncoder.encode(pkg, "UTF-8")));
        JSONObject data = d.getJSONObject("nodes").getJSONObject("meta").getJSONObject("data");
        JSONObject file = data.optJSONObject("file");
        String ver = file != null ? file.optString("vername", "?") : "?";
        String date = data.optString("updated", data.optString("modified", ""));
        if (date.length() > 10) date = date.substring(0, 10);
        JSONObject r = new JSONObject();
        r.put("version", ver);
        r.put("date", date);
        r.put("url", "https://play.google.com/store/apps/details?id=" + pkg);
        return r;
    }

    static JSONObject steam(int appid) throws Exception {
        JSONObject d = new JSONObject(get("https://api.steampowered.com/ISteamNews/GetNewsForApp/v0002/?appid=" + appid + "&count=8&maxlength=160&format=json"));
        JSONArray a = d.getJSONObject("appnews").getJSONArray("newsitems");
        JSONObject pick = a.getJSONObject(0);
        for (int i = 0; i < a.length(); i++) {
            if ("steam_community_announcements".equals(a.getJSONObject(i).optString("feedname"))) {
                pick = a.getJSONObject(i);
                break;
            }
        }
        String title = pick.optString("title", "?");
        if (title.length() > 60) title = title.substring(0, 60);
        JSONObject r = new JSONObject();
        r.put("id", pick.optString("gid"));
        r.put("version", title);
        r.put("date", new SimpleDateFormat("yyyy-MM-dd").format(new Date(pick.optLong("date") * 1000L)));
        r.put("url", pick.optString("url"));
        return r;
    }

    static JSONObject github(String repo) throws Exception {
        JSONObject d = new JSONObject(get("https://api.github.com/repos/" + repo + "/releases/latest"));
        JSONObject r = new JSONObject();
        r.put("version", d.getString("tag_name"));
        String date = d.optString("published_at", "");
        r.put("date", date.length() > 10 ? date.substring(0, 10) : date);
        r.put("url", d.optString("html_url"));
        return r;
    }

    static String unesc(String s) {
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'");
    }

    static JSONArray news(String q) throws Exception {
        String xml = get("https://news.google.com/rss/search?q=" + URLEncoder.encode(q, "UTF-8") + "&hl=ru&gl=RU&ceid=RU:ru");
        Matcher m = Pattern.compile("<item>.*?<title>(.*?)</title>.*?<link>(.*?)</link>.*?<pubDate>(.*?)</pubDate>", Pattern.DOTALL).matcher(xml);
        JSONArray out = new JSONArray();
        while (m.find() && out.length() < 5) {
            JSONObject o = new JSONObject();
            String t = unesc(m.group(1).trim());
            o.put("title", t.length() > 140 ? t.substring(0, 140) : t);
            o.put("link", unesc(m.group(2).trim()));
            String d = m.group(3).trim();
            o.put("date", d.length() > 16 ? d.substring(0, 16) : d);
            out.put(o);
        }
        return out;
    }

    static synchronized JSONObject run(Context ctx, boolean background) throws Exception {
        SharedPreferences sp = ctx.getSharedPreferences("radar", 0);
        JSONObject cfg = new JSONObject(asset(ctx, "config.json"));
        JSONObject state = new JSONObject(sp.getString("state", "{\"seen\":{},\"news\":{}}"));
        JSONObject seen = state.optJSONObject("seen");
        if (seen == null) seen = new JSONObject();
        JSONObject newsState = state.optJSONObject("news");
        if (newsState == null) newsState = new JSONObject();
        long now = System.currentTimeMillis();
        JSONArray items = new JSONArray();
        JSONArray newsOut = new JSONArray();
        List<String> changes = new ArrayList<String>();

        JSONArray apps = cfg.optJSONArray("apps");
        for (int i = 0; apps != null && i < apps.length(); i++) {
            final JSONObject a = apps.getJSONObject(i);
            handle(seen, items, changes, now, "app:" + a.getString("package"), a.getString("name"), a.optString("icon", "📱"), "app", new Fetch() {
                public JSONObject get() throws Exception {
                    return aptoide(a.getString("package"));
                }
            });
        }
        JSONArray st = cfg.optJSONArray("steam");
        for (int i = 0; st != null && i < st.length(); i++) {
            final JSONObject g = st.getJSONObject(i);
            handle(seen, items, changes, now, "steam:" + g.getInt("appid"), g.getString("name"), g.optString("icon", "🎮"), "steam", new Fetch() {
                public JSONObject get() throws Exception {
                    return steam(g.getInt("appid"));
                }
            });
        }
        JSONArray gh = cfg.optJSONArray("github");
        for (int i = 0; gh != null && i < gh.length(); i++) {
            final JSONObject g = gh.getJSONObject(i);
            handle(seen, items, changes, now, "gh:" + g.getString("repo"), g.getString("name"), g.optString("icon", "🛠️"), "github", new Fetch() {
                public JSONObject get() throws Exception {
                    return github(g.getString("repo"));
                }
            });
        }
        JSONArray nw = cfg.optJSONArray("news");
        for (int i = 0; nw != null && i < nw.length(); i++) {
            JSONObject n = nw.getJSONObject(i);
            String key = "news:" + n.getString("query");
            JSONArray arts = new JSONArray();
            try {
                arts = news(n.getString("query"));
            } catch (Exception e) {
                // keep empty
            }
            boolean first = !newsState.has(key);
            JSONArray known = newsState.optJSONArray(key);
            if (known == null) known = new JSONArray();
            List<String> knownList = new ArrayList<String>();
            for (int k = 0; k < known.length(); k++) knownList.add(known.getString(k));
            int fresh = 0;
            String firstFresh = "";
            JSONArray titles = new JSONArray();
            for (int k = 0; k < arts.length(); k++) {
                String t = arts.getJSONObject(k).getString("title");
                titles.put(t);
                if (!knownList.contains(t)) {
                    fresh++;
                    if (firstFresh.length() == 0) firstFresh = t;
                }
            }
            for (int k = 0; k < knownList.size() && titles.length() < 30; k++) titles.put(knownList.get(k));
            if (arts.length() > 0) newsState.put(key, titles);
            if (fresh > 0 && !first) changes.add(n.getString("name") + ": " + firstFresh);
            JSONObject o = new JSONObject();
            o.put("name", n.getString("name"));
            o.put("items", arts);
            o.put("newCount", first ? 0 : fresh);
            newsOut.put(o);
        }

        state.put("seen", seen);
        state.put("news", newsState);
        JSONObject data = new JSONObject();
        data.put("updated", now);
        data.put("items", items);
        data.put("news", newsOut);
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
                    .setContentTitle("Апдейт-радар: новое")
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
