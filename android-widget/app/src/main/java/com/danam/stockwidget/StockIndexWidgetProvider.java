package com.danam.stockwidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.widget.RemoteViews;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 홈 화면 위젯: 코스피 / 코스닥 / 미니나스닥 / 반도체(SOX) / 비트코인 5줄과 등락률.
 *
 * - 30분마다(updatePeriodMillis) 자동 갱신 + 위젯의 ↻ 버튼으로 즉시 새로고침
 * - 마지막 성공 값을 캐시해 두었다가 네트워크가 없으면 그 값을 그대로 보여준다.
 */
public class StockIndexWidgetProvider extends AppWidgetProvider {

    private static final String TAG = "StockWidget";

    static final String ACTION_REFRESH = "com.danam.stockwidget.ACTION_REFRESH";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    /** 캐시 값 표시(정상) */
    private static final int MODE_CACHE = 0;
    /** 갱신 중 표시 */
    private static final int MODE_LOADING = 1;
    /** 네트워크 실패 표시(값은 캐시 유지) */
    private static final int MODE_ERROR = 2;

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        MarketData.Snapshot cached = MarketData.load(context);
        render(context, appWidgetManager, appWidgetIds, cached,
                cached == null ? MODE_LOADING : MODE_CACHE);
        // 네트워크 요청이 끝날 때까지 이 broadcast 를 살려 둔다.
        // (goAsync() 없이 넘기면 OS 가 프로세스를 먼저 정리해 갱신이 끊길 수 있다.)
        BroadcastReceiver.PendingResult pending;
        try {
            pending = goAsync();
        } catch (Exception e) {
            pending = null;
        }
        refreshAsync(context, pending, appWidgetIds);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_REFRESH.equals(action)) {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            int[] ids = mgr.getAppWidgetIds(
                    new ComponentName(context, StockIndexWidgetProvider.class));
            if (ids == null || ids.length == 0) {
                return;
            }
            // 누르자마자 "갱신 중" 을 보여주고, 백그라운드에서 받아온다.
            render(context, mgr, ids, MarketData.load(context), MODE_LOADING);
            BroadcastReceiver.PendingResult pending;
            try {
                pending = goAsync();
            } catch (Exception e) {
                pending = null;
            }
            refreshAsync(context, pending, ids);
            return;
        }
        super.onReceive(context, intent);
    }

    // ------------------------------------------------------------- fetching

    private static void refreshAsync(final Context context,
                                     final BroadcastReceiver.PendingResult pending,
                                     final int[] requestedIds) {
        if (!RUNNING.compareAndSet(false, true)) {
            // 이미 받아오는 중 - 끝나면 전체 위젯을 다시 그리므로 여기서는 기다리지 않는다.
            finishQuietly(pending);
            return;
        }
        final Context app = context.getApplicationContext();
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                MarketData.Snapshot fresh = null;
                boolean ok = false;
                try {
                    MarketData.Snapshot fetched = MarketData.fetch();
                    if (fetched != null && fetched.valid()) {
                        fresh = fetched;
                        MarketData.save(app, fetched);
                        ok = true;
                    } else {
                        Log.w(TAG, "market.json 에 필요한 지수가 없습니다");
                    }
                } catch (Exception e) {
                    Log.w(TAG, "시세 갱신 실패: " + e);
                }

                try {
                    MarketData.Snapshot shown = ok ? fresh : MarketData.load(app);
                    AppWidgetManager mgr = AppWidgetManager.getInstance(app);
                    int[] ids = requestedIds;
                    if (ids == null || ids.length == 0) {
                        ids = mgr.getAppWidgetIds(
                                new ComponentName(app, StockIndexWidgetProvider.class));
                    }
                    if (ids != null && ids.length > 0) {
                        // 실패해도 캐시 값을 그대로 두고 상태만 "연결 실패"로 표시한다.
                        render(app, mgr, ids, shown, ok ? MODE_CACHE : MODE_ERROR);
                    }
                } catch (Exception e) {
                    Log.w(TAG, "위젯 갱신 실패: " + e);
                } finally {
                    RUNNING.set(false);
                    finishQuietly(pending);
                }
            }
        });
    }

    private static void finishQuietly(BroadcastReceiver.PendingResult pending) {
        if (pending == null) {
            return;
        }
        try {
            pending.finish();
        } catch (Exception ignored) {
            // 이미 끝난 broadcast 는 무시
        }
    }

    // ------------------------------------------------------------- rendering

    private static void render(Context context, AppWidgetManager mgr, int[] ids,
                               MarketData.Snapshot snap, int mode) {
        if (ids == null || ids.length == 0) {
            return;
        }
        RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget_stock_index);

        int[] nameIds = {R.id.name1, R.id.name2, R.id.name3, R.id.name4, R.id.name5};
        int[] valueIds = {R.id.value1, R.id.value2, R.id.value3, R.id.value4, R.id.value5};
        int[] pctIds = {R.id.pct1, R.id.pct2, R.id.pct3, R.id.pct4, R.id.pct5};

        int up = context.getColor(R.color.up);
        int down = context.getColor(R.color.down);
        int flat = context.getColor(R.color.flat);

        // 키로 찾아 그린다 — SOX·BTC 가 아직 없는 캐시(또는 응답)여도 순서가 어긋나지 않는다.
        for (int i = 0; i < nameIds.length; i++) {
            String name = MarketData.FALLBACK_NAMES[i];
            String value = "—";
            String pct = "";
            int color = flat;

            MarketData.Row row = snap == null ? null : snap.find(MarketData.KEYS[i]);
            if (row != null) {
                if (row.name != null && !row.name.isEmpty()) {
                    name = row.name;
                }
                value = MarketData.fmtRowValue(row);
                pct = MarketData.fmtPct(row.pct);
                color = row.pct > 0.0001 ? up : (row.pct < -0.0001 ? down : flat);
            }

            rv.setTextViewText(nameIds[i], name);
            rv.setTextViewText(valueIds[i], value);
            rv.setTextViewText(pctIds[i], pct);
            rv.setTextColor(pctIds[i], color);
        }

        // 상단: 갱신 시각 / 상태
        String status;
        int statusColor = context.getColor(R.color.muted);
        if (mode == MODE_LOADING) {
            status = context.getString(R.string.status_loading);
        } else if (mode == MODE_ERROR) {
            status = context.getString(R.string.status_error);
            statusColor = context.getColor(R.color.warn);
        } else if (snap != null) {
            String hhmm = MarketData.fmtTime(snap.updatedAt);
            if (hhmm.isEmpty() && snap.fetchedAt > 0L) {
                hhmm = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.KOREA)
                        .format(new java.util.Date(snap.fetchedAt));
            }
            status = hhmm.isEmpty()
                    ? context.getString(R.string.status_ready)
                    : context.getString(R.string.status_time, hhmm);
        } else {
            status = context.getString(R.string.status_error);
            statusColor = context.getColor(R.color.warn);
        }
        rv.setTextViewText(R.id.updated, status);
        rv.setTextColor(R.id.updated, statusColor);

        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;

        // 위젯 본문 탭 → 자산관리 PWA 열기
        Intent openApp = new Intent(Intent.ACTION_VIEW, Uri.parse(MarketData.APP_URL));
        openApp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(context, 100, openApp, piFlags);
        rv.setOnClickPendingIntent(R.id.widget_root, openPi);

        // ↻ 탭 → 즉시 새로고침
        Intent refresh = new Intent(context, StockIndexWidgetProvider.class);
        refresh.setAction(ACTION_REFRESH);
        PendingIntent refreshPi = PendingIntent.getBroadcast(context, 101, refresh, piFlags);
        rv.setOnClickPendingIntent(R.id.refresh, refreshPi);

        mgr.updateAppWidget(ids, rv);
    }
}
