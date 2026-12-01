package kr.weathermood.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Result of the update install session: shows the system confirmation, or records the error. */
public final class UpdateReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    context.startActivity(confirm);
                } catch (RuntimeException e) {
                    Settings.get(context).edit().putString("updateError", "설치 화면을 열지 못했습니다. 앱을 연 상태에서 다시 눌러 주세요")
                            .remove("updateProgress").apply();
                }
            }
            return;
        }
        if (status == PackageInstaller.STATUS_SUCCESS) {
            Settings.get(context).edit().remove("updateProgress").remove("updateError").apply();
            return;
        }
        String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        String text = status == PackageInstaller.STATUS_FAILURE_ABORTED ? "설치를 취소했습니다"
                : status == PackageInstaller.STATUS_FAILURE_CONFLICT || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE
                ? "설치할 수 없는 파일입니다 (서명 또는 버전 불일치)"
                : "설치에 실패했습니다" + (message == null ? "" : " · " + message);
        Settings.get(context).edit().putString("updateError", text).remove("updateProgress").apply();
    }
}
