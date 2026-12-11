package com.cardbattle.util;

/**
 * 외부 라이브러리 없이 JSON 문자열을 만들기 위한 최소 도우미.
 * 문자열 값은 반드시 quote()로 감싸 특수 문자를 이스케이프한다.
 */
public final class JsonUtil {

    private JsonUtil() {
    }

    /** 문자열을 JSON 문자열 리터럴로 만든다. null이면 null. */
    public static String quote(String s) {
        if (s == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(s.length() + 2).append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                // HTML 안에 넣어도 태그가 열리지 않도록 < > & 도 이스케이프한다
                case '<' -> sb.append("\\u003c");
                case '>' -> sb.append("\\u003e");
                case '&' -> sb.append("\\u0026");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }

    /** {"error":"메시지"} */
    public static String error(String message) {
        return "{\"error\":" + quote(message) + "}";
    }
}
