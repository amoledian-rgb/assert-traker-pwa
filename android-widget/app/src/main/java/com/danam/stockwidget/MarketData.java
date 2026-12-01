package com.danam.stockwidget;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * market.json (자산관리 PWA 가 30분/1시간마다 갱신하는 공개 JSON) 에서
 * 코스피 / 코스닥 / 미니나스닥 지수를 읽고, 마지막 성공 값을 SharedPreferences 에 캐시한다.
 * 외부 라이브러리 없이 HttpURLConnection + org.json 만 사용한다.
 */
final class MarketData {

    static final String MARKET_URL = "https://amoledian-rgb.github.io/assert-traker-pwa/market.json";
    static final String APP_URL = "https://amoledian-rgb.github.io/assert-traker-pwa/";

    private static final String PREF_NAME = "stock_widget_cache";
    private static final String KEY_SNAPSHOT = "snapshot";

    /** 위젯에 표시할 순서와 JSON key */
    static final String[] KEYS = {"KOSPI", "KOSDAQ", "NQ"};
    static final String[] FALLBACK_NAMES = {"코스피", "코스닥", "미니나스닥"};

    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 8000;

    private MarketData() {
    }

    // ---------------------------------------------------------------- model

    static final class Row {
        String key = "";
        String name = "";
        String statusText = "";
        double value = Double.NaN;
        double change = 0d;
        double pct = 0d;
        int dec = 2;
    }

    static final class Snapshot {
        String updatedAt = "";
        long fetchedAt = 0L;
        final List<Row> rows = new ArrayList<>();

        boolean valid() {
            return rows.size() >= KEYS.length;
        }
    }

    // ---------------------------------------------------------------- fetch

    static Snapshot fetch() throws IOException {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(MARKET_URL + "?t=" + System.currentTimeMillis());
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0");
            conn.setRequestProperty("Pragma", "no-cache");
            conn.setRequestProperty("Accept", "application/json");

            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + code);
            }

            StringBuilder sb = new StringBuilder(16 * 1024);
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                char[] buf = new char[8192];
                int n;
                while ((n = br.read(buf)) > 0) {
                    sb.append(buf, 0, n);
                }
            }
            return parse(sb.toString());
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    static Snapshot parse(String json) {
        Snapshot snap = new Snapshot();
        snap.fetchedAt = System.currentTimeMillis();
        try {
            fill(snap, json);
        } catch (Exception e) {
            // 형식이 바뀌었거나 깨진 응답이면 지수 없이 돌려준다 (호출부가 캐시를 유지한다)
            android.util.Log.w("StockWidget", "market.json 파싱 실패: " + e);
        }
        return snap;
    }

    private static void fill(Snapshot snap, String json) throws Exception {
        JSONObject root = new JSONObject(json);
        snap.updatedAt = root.optString("updatedAt", "");

        JSONObject sections = root.optJSONObject("sections");
        if (sections == null) {
            return;
        }
        JSONObject index = sections.optJSONObject("index");
        if (index == null) {
            return;
        }
        JSONArray rows = index.optJSONArray("rows");
        if (rows == null) {
            return;
        }

        Map<String, Row> byKey = new HashMap<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject o = rows.optJSONObject(i);
            if (o == null) {
                continue;
            }
            Row r = new Row();
            r.key = o.optString("key", "");
            r.name = o.optString("name", r.key);
            r.value = o.optDouble("value", Double.NaN);
            r.change = o.optDouble("change", 0d);
            r.pct = o.optDouble("pct", 0d);
            r.dec = o.optInt("dec", 2);
            r.statusText = o.optString("statusText", "");
            if (!r.key.isEmpty()) {
                byKey.put(r.key, r);
            }
        }

        for (String key : KEYS) {
            Row r = byKey.get(key);
            if (r != null && !Double.isNaN(r.value)) {
                snap.rows.add(r);
            }
        }
    }

    // ---------------------------------------------------------------- cache

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    static void save(Context context, Snapshot snap) {
        if (snap == null) {
            return;
        }
        try {
            JSONObject root = new JSONObject();
            root.put("updatedAt", snap.updatedAt);
            root.put("fetchedAt", System.currentTimeMillis());
            JSONArray arr = new JSONArray();
            for (Row r : snap.rows) {
                JSONObject o = new JSONObject();
                o.put("key", r.key);
                o.put("name", r.name);
                o.put("statusText", r.statusText);
                o.put("value", r.value);
                o.put("change", r.change);
                o.put("pct", r.pct);
                o.put("dec", r.dec);
                arr.put(o);
            }
            root.put("rows", arr);
            prefs(context).edit().putString(KEY_SNAPSHOT, root.toString()).apply();
        } catch (Exception ignored) {
            // 캐시 실패는 위젯 표시만 잃을 뿐이므로 무시한다.
        }
    }

    static Snapshot load(Context context) {
        try {
            String raw = prefs(context).getString(KEY_SNAPSHOT, null);
            if (raw == null) {
                return null;
            }
            JSONObject root = new JSONObject(raw);
            Snapshot snap = new Snapshot();
            snap.updatedAt = root.optString("updatedAt", "");
            snap.fetchedAt = root.optLong("fetchedAt", 0L);
            JSONArray arr = root.optJSONArray("rows");
            if (arr == null) {
                return null;
            }
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                Row r = new Row();
                r.key = o.optString("key", "");
                r.name = o.optString("name", r.key);
                r.statusText = o.optString("statusText", "");
                r.value = o.optDouble("value", Double.NaN);
                r.change = o.optDouble("change", 0d);
                r.pct = o.optDouble("pct", 0d);
                r.dec = o.optInt("dec", 2);
                snap.rows.add(r);
            }
            return snap.valid() ? snap : null;
        } catch (Exception e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- format

    /** 천 단위 콤마 + 소수점 dec 자리 (예: 5,284.58 / 27,105.25) */
    static String fmtValue(double value, int dec) {
        int d = Math.max(0, Math.min(dec, 4));
        StringBuilder pattern = new StringBuilder("#,##0");
        if (d > 0) {
            pattern.append('.');
            for (int i = 0; i < d; i++) {
                pattern.append('0');
            }
        }
        DecimalFormat df = new DecimalFormat(pattern.toString(),
                DecimalFormatSymbols.getInstance(Locale.KOREA));
        return df.format(value);
    }

    /** 등락률 표시: ▲ 1.21% / ▼ 0.66% / ― 0.00% */
    static String fmtPct(double pct) {
        String sign;
        if (pct > 0.0001) {
            sign = "▲";
        } else if (pct < -0.0001) {
            sign = "▼";
        } else {
            sign = "―";
        }
        return sign + " " + String.format(Locale.KOREA, "%.2f%%", Math.abs(pct));
    }

    /** ISO 8601 시각 → 기기 시간대의 HH:mm */
    static String fmtTime(String iso) {
        if (iso == null || iso.isEmpty()) {
            return "";
        }
        try {
            OffsetDateTime odt = OffsetDateTime.parse(iso);
            return odt.atZoneSameInstant(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("HH:mm", Locale.KOREA));
        } catch (Exception e) {
            return "";
        }
    }
}
