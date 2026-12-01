package kr.weathermood.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import org.json.JSONObject;

/**
 * Service keys from data.go.kr, one per service. A service without its own key
 * uses the short-term forecast key, because data.go.kr normally issues one key
 * per account that works for every approved service.
 */
final class ApiKeys {
    static final class Service {
        final String pref;
        final String title;
        final String hint;
        final String page;

        Service(String pref, String title, String hint, String page) {
            this.pref = pref;
            this.title = title;
            this.hint = hint;
            this.page = page;
        }
    }

    static final Service SHORT = new Service("apiKey", "단기예보 (현재 날씨·시간별 예보)",
            "기상청_단기예보 조회서비스 일반 인증키", "https://www.data.go.kr/data/15084084/openapi.do");
    static final Service MID = new Service("apiKeyMid", "중기예보 (주간예보)",
            "비우면 단기예보 인증키를 함께 사용", "https://www.data.go.kr/tcs/dss/selectDataSetList.do?keyword=%EA%B8%B0%EC%83%81%EC%B2%AD_%EC%A4%91%EA%B8%B0%EC%98%88%EB%B3%B4");
    static final Service AIR = new Service("apiKeyAir", "미세먼지 (에어코리아 대기오염정보·측정소정보)",
            "비우면 단기예보 인증키를 함께 사용", "https://www.data.go.kr/tcs/dss/selectDataSetList.do?keyword=%EC%97%90%EC%96%B4%EC%BD%94%EB%A6%AC%EC%95%84");
    static final Service UV = new Service("apiKeyUv", "자외선 (기상청 생활기상지수)",
            "비우면 단기예보 인증키를 함께 사용", "https://www.data.go.kr/tcs/dss/selectDataSetList.do?keyword=%EC%83%9D%ED%99%9C%EA%B8%B0%EC%83%81%EC%A7%80%EC%88%98");
    static final Service WARN = new Service("apiKeyWarn", "기상특보 (기상청 기상특보 조회서비스)",
            "비우면 단기예보 인증키를 함께 사용", "https://www.data.go.kr/tcs/dss/selectDataSetList.do?keyword=%EA%B8%B0%EC%83%81%ED%8A%B9%EB%B3%B4");
    static final Service RADAR = new Service("apiKeyRadar", "레이더 (기상청 레이더영상 조회서비스)",
            "비우면 단기예보 인증키를 함께 사용", "https://www.data.go.kr/tcs/dss/selectDataSetList.do?keyword=%EB%A0%88%EC%9D%B4%EB%8D%94%EC%98%81%EC%83%81");
    static final Service SAT = new Service("apiKeySat", "위성 (기상청 위성영상 조회서비스)",
            "비우면 단기예보 인증키를 함께 사용", "https://www.data.go.kr/tcs/dss/selectDataSetList.do?keyword=%EC%9C%84%EC%84%B1%EC%98%81%EC%83%81");
    static final Service LGT = new Service("apiKeyLgt", "낙뢰 (기상청 낙뢰관측자료 조회서비스)",
            "비우면 단기예보 인증키를 함께 사용", "https://www.data.go.kr/data/15058079/openapi.do");
    static final Service[] ALL = {SHORT, MID, AIR, UV, WARN, RADAR, SAT, LGT};

    private ApiKeys() {
    }

    static String own(SharedPreferences prefs, Service service) {
        return prefs.getString(service.pref, "").trim();
    }

    /** The key to use for a service: its own key, or the short-term key when it has none. */
    static String key(SharedPreferences prefs, Service service) {
        String own = own(prefs, service);
        return own.isEmpty() ? own(prefs, SHORT) : own;
    }

    static final int OK = 0xFF5CC85C;
    static final int FAIL = 0xFFE5534B;
    static final int UNKNOWN = 0xFF8A97A6;

    /**
     * Last known result per service: {color, text}. Based on the most recent
     * request of each service, so it shows "확인 전" until one has run.
     */
    static String[] status(Context context, SharedPreferences prefs, Service service) {
        boolean own = !own(prefs, service).isEmpty();
        if (key(prefs, service).isEmpty()) {
            return new String[]{String.valueOf(UNKNOWN), "미등록"};
        }
        String suffix = own || service == SHORT ? "" : " (단기예보 키 사용)";
        String error;
        boolean done;
        if (service == SHORT) {
            error = prefs.getString("weatherError", "");
            done = prefs.contains("weatherAt") || !error.isEmpty();
        } else if (service == MID) {
            error = prefs.getString("weeklyError", "");
            done = WeeklyRepository.load(context) != null || !error.isEmpty();
        } else if (service == WARN || service == RADAR || service == SAT || service == LGT) {
            JSONObject extras = ExtrasRepository.load(context);
            String part = service == WARN ? "warnings" : service == RADAR ? "radar" : service == SAT ? "satellite" : "lightning";
            error = extras == null ? "" : extras.optString(part + "Error", "");
            done = extras != null;
        } else {
            JSONObject air = AirRepository.load(context);
            error = air == null ? "" : air.optString(service == AIR ? "airError" : "uvError", "");
            done = air != null;
        }
        if (!done) {
            return new String[]{String.valueOf(UNKNOWN), "확인 전" + suffix};
        }
        if (error.isEmpty()) {
            if (service == AIR) {
                JSONObject air = AirRepository.load(context);
                if (air != null && !air.optString("stationNote").isEmpty()) {
                    return new String[]{String.valueOf(OK), "정상 · 측정소정보는 미승인이라 시·도 측정소 중 가까운 곳을 직접 찾음" + suffix};
                }
            }
            return new String[]{String.valueOf(OK), "정상" + suffix};
        }
        String shown = error.contains("(코드 30)") ? "등록되지 않은 키 · 활용신청을 확인해 주세요 (코드 30)" : error.replaceFirst("^[^·]*· ", "");
        return new String[]{String.valueOf(FAIL), shown + suffix};
    }

    /** One line per service: "● 단기예보 · 정상". */
    static CharSequence statusText(Context context, SharedPreferences prefs) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        for (Service service : ALL) {
            String[] st = status(context, prefs, service);
            if (sb.length() > 0) {
                sb.append("\n");
            }
            int at = sb.length();
            sb.append("●");
            sb.setSpan(new ForegroundColorSpan(Integer.parseInt(st[0])), at, at + 1, 0);
            String name = service.title.replaceFirst(" \\(.*$", "");
            sb.append(" ").append(name).append(" 인증키 · ").append(st[1]);
        }
        return sb;
    }
}
