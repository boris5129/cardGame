package com.cardbattle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.cardbattle.dto.UserVO;
import com.cardbattle.support.TestDatabase;
import com.cardbattle.util.DBUtil;
import com.cardbattle.util.PasswordUtil;

/** 2단계 완료 기준: 테스트 계정 8개와 해시 저장, 로그인 성공·실패 */
class AuthServiceTest {

    private final AuthService authService = new AuthService();

    @BeforeAll
    static void setUp() throws Exception {
        DBUtil.setDataSource(TestDatabase.recreate());
    }

    @Test
    void eightTestAccountsExistWithHashedPasswords() throws Exception {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT login_id, password_hash, nickname FROM users ORDER BY login_id");
             ResultSet rs = ps.executeQuery()) {
            int n = 0;
            while (rs.next()) {
                n++;
                String id = n + "" + n;
                assertEquals(id, rs.getString("login_id"));
                assertEquals("테스트" + n, rs.getString("nickname"));
                assertNotEquals(id, rs.getString("password_hash"));
                assertTrue(PasswordUtil.verify(id, rs.getString("password_hash")));
            }
            assertEquals(8, n);
        }
    }

    @Test
    void loginSucceedsWithRightPassword() throws Exception {
        UserVO user = authService.login("11", "11");
        assertNotNull(user);
        assertEquals("11", user.getLoginId());
        assertEquals("테스트1", user.getNickname());
        assertNull(user.getPasswordHash(), "세션에 올릴 객체에는 해시를 담지 않는다");
    }

    @Test
    void loginFailsWithWrongPassword() throws Exception {
        assertNull(authService.login("11", "22"));
    }

    @Test
    void loginFailsWithUnknownId() throws Exception {
        assertNull(authService.login("99", "99"));
    }

    @Test
    void loginFailsWithBlankInput() throws Exception {
        assertNull(authService.login(null, "11"));
        assertNull(authService.login("11", ""));
    }
}
