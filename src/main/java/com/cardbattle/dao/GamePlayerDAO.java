package com.cardbattle.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import com.cardbattle.dto.GamePlayerVO;

/** game_players 테이블 접근. 트랜잭션을 위해 Connection을 인자로 받는다. */
public class GamePlayerDAO {

    public void insert(Connection conn, GamePlayerVO p) throws SQLException {
        String sql = "INSERT INTO game_players (game_id, room_player_id, seat_no, hp, shield, god, god_used, guard, alive) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, p.getGameId());
            ps.setLong(2, p.getRoomPlayerId());
            ps.setInt(3, p.getSeatNo());
            ps.setInt(4, p.getHp());
            ps.setInt(5, p.getShield());
            ps.setString(6, p.getGod());
            ps.setBoolean(7, p.isGodUsed());
            ps.setBoolean(8, p.isGuard());
            ps.setBoolean(9, p.isAlive());
            ps.executeUpdate();
        }
    }

    /** 게임 참가자를 좌석 순서로, 닉네임·봇 여부·회원 id와 함께 돌려준다. */
    public List<GamePlayerVO> findByGame(Connection conn, long gameId) throws SQLException {
        String sql = "SELECT gp.game_id, gp.room_player_id, gp.seat_no, gp.hp, gp.shield, gp.god, gp.god_used, gp.guard, "
                + "gp.alive, gp.rank_no, gp.left_user_id, rp.nickname, rp.is_bot, rp.user_id "
                + "FROM game_players gp JOIN room_players rp ON rp.room_player_id = gp.room_player_id "
                + "WHERE gp.game_id = ? ORDER BY gp.seat_no";
        List<GamePlayerVO> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    GamePlayerVO p = new GamePlayerVO();
                    p.setGameId(rs.getLong("game_id"));
                    p.setRoomPlayerId(rs.getLong("room_player_id"));
                    p.setSeatNo(rs.getInt("seat_no"));
                    p.setHp(rs.getInt("hp"));
                    p.setShield(rs.getInt("shield"));
                    p.setGod(rs.getString("god"));
                    p.setGodUsed(rs.getBoolean("god_used"));
                    p.setGuard(rs.getBoolean("guard"));
                    p.setAlive(rs.getBoolean("alive"));
                    int rank = rs.getInt("rank_no");
                    p.setRankNo(rs.wasNull() ? null : rank);
                    long left = rs.getLong("left_user_id");
                    p.setLeftUserId(rs.wasNull() ? null : left);
                    p.setNickname(rs.getString("nickname"));
                    p.setBot(rs.getBoolean("is_bot"));
                    long userId = rs.getLong("user_id");
                    p.setUserId(rs.wasNull() ? null : userId);
                    list.add(p);
                }
            }
        }
        return list;
    }

    /** 처리 뒤 바뀐 플레이어 상태(HP, 실드, 신 사용, 수호, 생존, 순위)를 한 번에 저장한다. */
    public void updateAll(Connection conn, List<GamePlayerVO> players) throws SQLException {
        String sql = "UPDATE game_players SET hp = ?, shield = ?, god_used = ?, guard = ?, alive = ?, rank_no = ? "
                + "WHERE game_id = ? AND room_player_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (GamePlayerVO p : players) {
                ps.setInt(1, p.getHp());
                ps.setInt(2, p.getShield());
                ps.setBoolean(3, p.isGodUsed());
                ps.setBoolean(4, p.isGuard());
                ps.setBoolean(5, p.isAlive());
                if (p.getRankNo() == null) {
                    ps.setNull(6, java.sql.Types.TINYINT);
                } else {
                    ps.setInt(6, p.getRankNo());
                }
                ps.setLong(7, p.getGameId());
                ps.setLong(8, p.getRoomPlayerId());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    /** 이탈한 사람이 컴퓨터에게 넘긴 자리로 표시한다 */
    public void markLeft(Connection conn, long gameId, long roomPlayerId, long userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE game_players SET left_user_id = ? WHERE game_id = ? AND room_player_id = ?")) {
            ps.setLong(1, userId);
            ps.setLong(2, gameId);
            ps.setLong(3, roomPlayerId);
            ps.executeUpdate();
        }
    }
}
