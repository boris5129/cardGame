package com.cardbattle.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * cards 테이블 접근. 트랜잭션을 위해 Connection을 인자로 받는다.
 */
public class CardDAO {

    /** 카드 마스터 건수를 센다. (1단계에서는 연결 확인용) */
    public int countCards(Connection conn) throws SQLException {
        String sql = "SELECT COUNT(*) FROM cards";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
