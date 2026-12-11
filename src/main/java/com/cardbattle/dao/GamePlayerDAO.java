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
                + "gp.alive, gp.rank_no, rp.nickname, rp.is_bot, rp.user_id "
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
}
