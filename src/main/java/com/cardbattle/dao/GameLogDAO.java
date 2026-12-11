package com.cardbattle.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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

    /** 최근 로그 limit줄을 오래된 것부터 */
    public List<String> findRecent(Connection conn, long gameId, int limit) throws SQLException {
        List<String> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT message FROM game_logs WHERE game_id = ? ORDER BY log_id DESC LIMIT ?")) {
            ps.setLong(1, gameId);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(rs.getString(1));
                }
            }
        }
        Collections.reverse(list);
        return list;
    }
}
