package kr.weathermood.app;

import android.content.SharedPreferences;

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
    static final Service[] ALL = {SHORT, MID, AIR, UV};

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
}
