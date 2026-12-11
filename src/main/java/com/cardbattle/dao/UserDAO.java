package com.cardbattle.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;

import com.cardbattle.dto.UserVO;

/** users 테이블 접근. 트랜잭션을 위해 Connection을 인자로 받는다. */
public class UserDAO {

    /** 로그인 아이디로 회원을 찾는다. 없으면 null. */
    public UserVO findByLoginId(Connection conn, String loginId) throws SQLException {
        String sql = "SELECT user_id, login_id, password_hash, nickname, total_games, wins, created_at "
                + "FROM users WHERE login_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, loginId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /** user_id로 회원을 찾는다. 없으면 null. */
    public UserVO findById(Connection conn, long userId) throws SQLException {
        String sql = "SELECT user_id, login_id, password_hash, nickname, total_games, wins, created_at "
                + "FROM users WHERE user_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    private UserVO map(ResultSet rs) throws SQLException {
        UserVO u = new UserVO();
        u.setUserId(rs.getLong("user_id"));
        u.setLoginId(rs.getString("login_id"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setNickname(rs.getString("nickname"));
        u.setTotalGames(rs.getInt("total_games"));
        u.setWins(rs.getInt("wins"));
        Timestamp created = rs.getTimestamp("created_at");
        u.setCreatedAt(created == null ? null : created.toLocalDateTime());
        return u;
    }

    /** 전적 갱신: 판수 +1, 1등이면 승수 +1 (5.11) */
    public void addGameRecord(Connection conn, long userId, boolean win) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE users SET total_games = total_games + 1, wins = wins + ? WHERE user_id = ?")) {
            ps.setInt(1, win ? 1 : 0);
            ps.setLong(2, userId);
            ps.executeUpdate();
        }
    }
}
