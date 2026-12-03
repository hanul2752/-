package com.sw.ledger;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** 카드·은행 앱 알림을 읽어 대기열에 넣는다. 사용자가 '알림 접근'을 허용해야 동작한다. */
public class NotiListener extends NotificationListenerService {
    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            if (sbn == null || getPackageName().equals(sbn.getPackageName())) return;
            Notification n = sbn.getNotification();
            if (n == null || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
            Bundle ex = n.extras;
            CharSequence title = ex.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence big = ex.getCharSequence(Notification.EXTRA_BIG_TEXT);
            CharSequence text = big != null ? big : ex.getCharSequence(Notification.EXTRA_TEXT);
            String all = (title == null ? "" : title + "\n") + (text == null ? "" : text);
            if (!Store.looksFinancial(all)) return;
            Store.addPending(this, "noti", sbn.getPackageName(), all, sbn.getPostTime());
            MainActivity.notifyPending();
        } catch (Exception ignored) {
        }
    }
}
