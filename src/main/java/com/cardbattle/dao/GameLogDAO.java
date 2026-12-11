package com.cardbattle.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/** game_logs 테이블 접근 (전투 로그) */
public class GameLogDAO {

    public void insert(Connection conn, long gameId, int turnNo, String message) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO game_logs (game_id, turn_no, message) VALUES (?, ?, ?)")) {
            ps.setLong(1, gameId);
            ps.setInt(2, turnNo);
            ps.setString(3, message);
            ps.executeUpdate();
        }
    }
}
