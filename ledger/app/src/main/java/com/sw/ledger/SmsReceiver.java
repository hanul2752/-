package com.sw.ledger;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/** 카드 결제·은행 입출금 문자를 받아 대기열에 넣는다. 인식·분류는 앱 화면(JS)에서 처리. */
public class SmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
        SmsMessage[] msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (msgs == null || msgs.length == 0) return;
        StringBuilder sb = new StringBuilder();
        long ts = System.currentTimeMillis();
        for (SmsMessage m : msgs) {
            if (m == null) continue;
            sb.append(m.getMessageBody());
            ts = m.getTimestampMillis() > 0 ? m.getTimestampMillis() : ts;
        }
        String text = sb.toString();
        if (!Store.looksFinancial(text)) return;
        Store.addPending(context, "sms", "sms", text, ts);
        MainActivity.notifyPending();
    }
}
