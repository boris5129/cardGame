package com.cardbattle.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.cardbattle.support.TestDatabase;

/** 1단계 완료 기준: DBUtil 연결 테스트 */
class DBUtilTest {

    @BeforeAll
    static void setUp() throws Exception {
        DBUtil.setDataSource(TestDatabase.recreate());
    }

    @Test
    void getConnectionReturnsWorkingConnectionToTestDatabase() throws Exception {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT DATABASE()");
             ResultSet rs = ps.executeQuery()) {
            assertTrue(conn.isValid(2));
            assertTrue(rs.next());
            assertEquals(TestDatabase.DB_NAME, rs.getString(1));
        }
    }
}
