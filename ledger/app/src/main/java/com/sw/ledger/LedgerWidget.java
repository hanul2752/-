package com.sw.ledger;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

/** 홈 화면 위젯: 이번 달·오늘 지출, 예산, 간편 입력 버튼. 값은 앱이 저장할 때마다 갱신된다. */
public class LedgerWidget extends AppWidgetProvider {
    static final String PREF = "widget";

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, build(c));
    }

    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, LedgerWidget.class));
        for (int id : ids) m.updateAppWidget(id, build(c));
    }

    static RemoteViews build(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.w_title, p.getString("month", "이번") + "월 지출");
        v.setTextViewText(R.id.w_out, p.getString("out", "0") + "원");
        v.setTextViewText(R.id.w_today, "오늘 " + p.getString("today", "0") + "원");
        v.setTextViewText(R.id.w_budget, p.getString("budget", ""));
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 1, open, flags));
        Intent quick = new Intent(c, MainActivity.class).setAction(MainActivity.ACTION_QUICK).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.w_add, PendingIntent.getActivity(c, 2, quick, flags));
        return v;
    }
}
