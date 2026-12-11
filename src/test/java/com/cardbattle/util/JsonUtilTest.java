package com.cardbattle.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 방 제목처럼 사용자가 입력한 값이 JSON·HTML을 깨지 않는지 확인 */
class JsonUtilTest {

    @Test
    void quoteEscapesSpecialCharacters() {
        assertEquals("\"a\\\"b\\\\c\\n\"", JsonUtil.quote("a\"b\\c\n"));
        assertEquals("\"\\u003cscript\\u003e\"", JsonUtil.quote("<script>"));
        assertEquals("\"방 1\"", JsonUtil.quote("방 1"));
        assertEquals("null", JsonUtil.quote(null));
    }
}
