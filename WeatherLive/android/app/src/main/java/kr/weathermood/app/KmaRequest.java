package kr.weathermood.app;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
public final class KmaRequest {
    private KmaRequest() {
    }

    public static String normalizeKey(String str) throws IOException {
        String replaceAll = str != null ? str.replaceAll("\\s", "") : "";
        try {
            if (replaceAll.contains("%")) {
                replaceAll = URLDecoder.decode(replaceAll.replace("+", "%2B"), "UTF-8");
            }
            if (replaceAll.isEmpty() || !replaceAll.matches("[A-Za-z0-9+/=_-]+")) {
                throw new IOException("인증키에는 일반 인증키 값만 입력해 주세요");
            }
            return replaceAll;
        } catch (IllegalArgumentException e) {
            throw new IOException("인증키의 인코딩 형식을 확인해 주세요");
        }
    }

    public static String endpoint(String str, String str2, String str3, ZonedDateTime zonedDateTime, int[] iArr) throws IOException {
        if (!str3.equals("getUltraSrtNcst") && !str3.equals("getUltraSrtFcst") && !str3.equals("getVilageFcst")) {
            throw new IOException("지원하지 않는 날씨 요청입니다");
        }
        if (iArr == null || iArr.length != 2 || iArr[0] < 1 || iArr[0] > 300 || iArr[1] < 1 || iArr[1] > 300) {
            throw new IOException("예보 격자를 확인해 주세요");
        }
        String str4 = "&base_date=" + KmaLogic.date(zonedDateTime) + "&base_time=" + KmaLogic.time(zonedDateTime) + "&nx=" + iArr[0] + "&ny=" + iArr[1];
        if (str2 != null && !str2.trim().isEmpty()) {
            String trim = str2.trim();
            try {
                URI create = URI.create(trim);
                if (!"https".equalsIgnoreCase(create.getScheme()) || create.getHost() == null || create.getRawQuery() != null || create.getRawFragment() != null || create.getUserInfo() != null) {
                    throw new IllegalArgumentException();
                }
                return String.valueOf(trim.replaceAll("/+$", "")) + "/v1/kma?operation=" + str3 + str4;
            } catch (IllegalArgumentException e) {
                throw new IOException("날씨 서버 주소 설정을 확인해 주세요");
            }
        }
        return "https://apis.data.go.kr/1360000/VilageFcstInfoService_2.0/" + str3 + "?serviceKey=" + URLEncoder.encode(normalizeKey(str), "UTF-8") + "&pageNo=1&numOfRows=" + (str3.equals("getVilageFcst") ? 1500 : 1000) + "&dataType=JSON" + str4;
    }

    public static String xmlCode(String str) {
        // XML (<returnReasonCode>30</returnReasonCode>) or the gateway's JSON error
        // ({"OpenAPI_ServiceResponse":{"cmmMsgHeader":{"returnReasonCode":"30"}}}).
        Matcher matcher = Pattern.compile("<(?:returnReasonCode|resultCode)>\\s*([0-9]{1,2})\\s*</(?:returnReasonCode|resultCode)>").matcher(str);
        if (!matcher.find()) {
            matcher = Pattern.compile("\"returnReasonCode\"\\s*:\\s*\"?\\s*([0-9]{1,2})").matcher(str);
            if (!matcher.find()) {
                return "";
            }
        }
        return String.format(Locale.ROOT, "%02d", Integer.valueOf(Integer.parseInt(matcher.group(1))));
    }

    public static final class Failure extends IOException {
        public final String code;

        Failure(String str, String str2) {
            super(str2);
            this.code = str;
        }
    }

    public static Failure failure(String str, int i, String str2) {
        if (str == null || !str.matches("[0-9]{1,2}")) {
            if (!Arrays.asList("NOT_CONFIGURED", "RATE_LIMITED", "DAILY_LIMIT", "UPSTREAM_RESPONSE", "UPSTREAM_UNAVAILABLE").contains(str == null ? "" : str)) {
                str = "";
            }
        } else {
            str = String.format(Locale.ROOT, "%02d", Integer.valueOf(Integer.parseInt(str)));
        }
        String str3;
        switch (str) {
            case "NOT_CONFIGURED":
                str3 = "날씨 서버의 연결 설정을 준비하고 있어요";
                break;
            case "RATE_LIMITED":
            case "DAILY_LIMIT":
            case "22":
            case "23":
                str3 = "호출 한도에 도달했어요. 잠시 후 다시 연결해 주세요";
                break;
            case "03":
                str3 = "아직 발표 자료가 없어요. 잠시 후 다시 연결해 주세요";
                break;
            case "10":
                str3 = "요청 날짜·발표시각·예보 격자 형식을 확인해 주세요";
                break;
            case "12":
                str3 = "기상청 서비스 주소를 확인해 주세요";
                break;
            case "20":
            case "21":
                str3 = "단기예보 조회서비스 활용신청·승인 상태를 확인해 주세요";
                break;
            case "30":
                str3 = "일반 인증키와 해당 서비스 활용신청 상태를 확인해 주세요";
                break;
            case "31":
            case "32":
                str3 = "인증키 이용 기간을 확인해 주세요";
                break;
            default:
                if (i == 401 || i == 403) {
                    str3 = "접근이 거부됐어요. 인증키와 이 서비스의 활용신청·승인 상태를 확인해 주세요";
                } else if (i == 429) {
                    str3 = "요청이 많아요. 잠시 후 다시 연결해 주세요";
                } else if (i >= 500) {
                    str3 = "날씨 서버가 응답하지 않아요. 잠시 후 다시 연결해 주세요";
                } else {
                    str3 = "인터넷 연결과 기상청 응답을 확인해 주세요";
                }
                break;
        }
        return new Failure(str, String.valueOf("getUltraSrtNcst".equals(str2) ? "실황" : "예보") + " · " + str3 + (str.isEmpty() ? "" : " (코드 " + str + ")") + (i >= 400 ? " · HTTP " + i : ""));
    }
}
