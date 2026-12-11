package com.cardbattle.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 2단계 완료 기준: 비밀번호는 해시로 저장 (평문 아님) */
class PasswordUtilTest {

    @Test
    void hashIsNotPlainTextAndFitsColumn() {
        String hash = PasswordUtil.hash("11");
        assertNotEquals("11", hash);
        assertTrue(hash.length() <= 100, "users.password_hash는 VARCHAR(100)");
    }

    @Test
    void sameInputGivesDifferentHashBecauseOfSalt() {
        assertNotEquals(PasswordUtil.hash("11"), PasswordUtil.hash("11"));
    }

    @Test
    void verifyAcceptsRightPasswordAndRejectsWrongOne() {
        String hash = PasswordUtil.hash("11");
        assertTrue(PasswordUtil.verify("11", hash));
        assertFalse(PasswordUtil.verify("12", hash));
        assertFalse(PasswordUtil.verify("11", "11"));
        assertFalse(PasswordUtil.verify(null, hash));
    }
}
