package kr.weathermood.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Before-dawn forecast fetch for the umbrella alert; also re-arms the alarm after a reboot. */
public final class UmbrellaReceiver extends BroadcastReceiver {
    static final String ACTION_PREFETCH = "kr.weathermood.app.UMBRELLA_PREFETCH";

    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        if (ACTION_PREFETCH.equals(intent.getAction()) && UmbrellaAlert.enabled(Settings.get(app))) {
            ForecastRepository.refresh(app, true);
        }
        UmbrellaAlert.schedule(app);
    }
}
