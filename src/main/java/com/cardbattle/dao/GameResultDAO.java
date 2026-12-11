package com.cardbattle.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/** game_results 테이블 접근 (사람 플레이어의 게임별 순위) */
public class GameResultDAO {

    public void insert(Connection conn, long gameId, long userId, int rankNo) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO game_results (game_id, user_id, rank_no) VALUES (?, ?, ?)")) {
            ps.setLong(1, gameId);
            ps.setLong(2, userId);
            ps.setInt(3, rankNo);
            ps.executeUpdate();
        }
    }
}
