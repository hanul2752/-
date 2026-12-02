package kr.weathermood.app;

import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;

/** Supplies the rows (six hours or six days each) of the scrolling widgets. */
public final class WidgetListService extends RemoteViewsService {
    static final String EXTRA_MODE = "mode";

    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Factory(getApplicationContext(), "days".equals(intent.getStringExtra(EXTRA_MODE)));
    }

    private static final class Factory implements RemoteViewsFactory {
        private final Context context;
        private final boolean days;
        private List<JSONObject[]> hourRows = new ArrayList<>();
        private List<WeeklyDays.Day[]> dayRows = new ArrayList<>();
        private String nowStamp = "";
        private LocalDate today = LocalDate.now(KmaLogic.KST);

        Factory(Context context, boolean days) {
            this.context = context;
            this.days = days;
        }

        @Override
        public void onCreate() {
        }

        @Override
        public void onDataSetChanged() {
            nowStamp = WidgetRows.nowStamp();
            today = LocalDate.now(KmaLogic.KST);
            JSONObject forecast = ForecastRepository.load(context);
            if (days) {
                // Days: one row of seven, no scrolling.
                List<WeeklyDays.Day[]> all = WidgetRows.dayRows(WeeklyDays.build(forecast, WeeklyRepository.load(context), today));
                dayRows = new ArrayList<>(all.subList(0, Math.min(1, all.size())));
            } else {
                // Hours: the first seven and one more row below.
                List<JSONObject[]> all = WidgetRows.hourRows(forecast, nowStamp);
                hourRows = new ArrayList<>(all.subList(0, Math.min(2, all.size())));
            }
        }

        @Override
        public void onDestroy() {
        }

        @Override
        public int getCount() {
            return days ? dayRows.size() : hourRows.size();
        }

        @Override
        public RemoteViews getViewAt(int position) {
            if (days) {
                return position < dayRows.size() ? WidgetRows.dayRow(context, dayRows.get(position), today) : null;
            }
            return position < hourRows.size() ? WidgetRows.hourRow(context, hourRows.get(position), nowStamp) : null;
        }

        @Override
        public RemoteViews getLoadingView() {
            return null;
        }

        @Override
        public int getViewTypeCount() {
            return 1;
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public boolean hasStableIds() {
            return true;
        }
    }
}
