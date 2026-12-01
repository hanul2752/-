package kr.weathermood.app;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** Text for the "오늘" screen built from the short-term forecast hours. */
final class TodayLogic {
    private static final Pattern NUMBER = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)");

    private TodayLogic() {
    }

    private static String trim(String number) {
        return number.endsWith(".0") ? number.substring(0, number.length() - 2) : number;
    }

    /** One hour's amount: "강수없음" -> "-", "1.0mm" -> "1mm", "1mm 미만" -> "~1mm", "30.0~50.0mm" -> "30~50mm". */
    static String amount(JSONObject hour) {
        String sno = hour.optString("SNO", "");
        if (!sno.isEmpty() && !sno.contains("없음") && hour.optInt("PTY", 0) == 3) {
            return shorten(sno, "cm");
        }
        String pcp = hour.optString("PCP", "");
        if (pcp.isEmpty() || pcp.contains("없음")) {
            return "-";
        }
        return shorten(pcp, "mm");
    }

    private static String shorten(String v, String unit) {
        if (v.contains("미만")) {
            Matcher m = NUMBER.matcher(v);
            return m.find() ? "~" + trim(m.group(1)) + unit : v;
        }
        if (v.contains("이상")) {
            Matcher m = NUMBER.matcher(v);
            return m.find() ? trim(m.group(1)) + unit + "+" : v;
        }
        Matcher m = NUMBER.matcher(v);
        if (!m.find()) {
            return v;
        }
        String first = trim(m.group(1));
        return m.find() ? first + "~" + trim(m.group(1)) + unit : first + unit;
    }

    /** Lower-bound total of the day's hourly amounts in mm; "1mm 미만" counts as 0 but marks the day as wet. */
    static String dayTotal(JSONArray hours, String date) {
        double sum = 0;
        boolean wet = false;
        for (int i = 0; hours != null && i < hours.length(); i++) {
            JSONObject h = hours.optJSONObject(i);
            if (h == null || !h.optString("t").startsWith(date)) {
                continue;
            }
            String pcp = h.optString("PCP", "");
            if (pcp.isEmpty() || pcp.contains("없음")) {
                continue;
            }
            wet = true;
            if (pcp.contains("미만")) {
                continue;
            }
            Matcher m = NUMBER.matcher(pcp);
            if (m.find()) {
                sum += Double.parseDouble(m.group(1));
            }
        }
        if (!wet) {
            return "강수 없음";
        }
        if (sum < 1) {
            return "1mm 미만";
        }
        return String.format(Locale.KOREA, "약 %smm", trim(String.format(Locale.ROOT, "%.1f", sum)));
    }

    private static boolean wet(JSONObject h) {
        return h.optInt("PTY", 0) != 0;
    }

    private static String hourText(String stamp) {
        int h = Integer.parseInt(stamp.substring(8, 10));
        return (h < 12 ? "오전 " : "오후 ") + (h % 12 == 0 ? 12 : h % 12) + "시";
    }

    /** "오후 3시쯤 비가 그쳐요" / "오후 6시쯤 비 소식이 있어요" / "앞으로 하루 동안 비 소식이 없어요". */
    static String summary(JSONArray hours, String nowStamp) {
        JSONObject first = null;
        int start = -1;
        for (int i = 0; hours != null && i < hours.length(); i++) {
            JSONObject h = hours.optJSONObject(i);
            if (h != null && h.optString("t").compareTo(nowStamp) >= 0) {
                first = h;
                start = i;
                break;
            }
        }
        if (first == null) {
            return "";
        }
        boolean raining = wet(first);
        String what = first.optInt("PTY") == 3 ? "눈이" : "비가";
        for (int i = start + 1; i < hours.length() && i <= start + 24; i++) {
            JSONObject h = hours.optJSONObject(i);
            if (h == null) {
                continue;
            }
            if (raining && !wet(h)) {
                return hourText(h.optString("t")) + "쯤 " + what + " 그쳐요";
            }
            if (!raining && wet(h)) {
                return hourText(h.optString("t")) + "쯤 " + (h.optInt("PTY") == 3 ? "눈" : "비") + " 소식이 있어요";
            }
        }
        return raining ? "하루 내내 " + what + " 이어져요" : "앞으로 하루 동안 비 소식이 없어요";
    }

    /** Winter wind chill (기상청 식) when it applies (10°C or colder, wind 1.3 m/s or more); NaN otherwise. */
    static double windChill(double t, double wind) {
        if (Double.isNaN(t) || Double.isNaN(wind) || t > 10 || wind < 1.3) {
            return Double.NaN;
        }
        double v = Math.pow(wind * 3.6, 0.16);
        return 13.12 + 0.6215 * t - 11.37 * v + 0.3965 * v * t;
    }
}
