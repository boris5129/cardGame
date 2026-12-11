package com.cardbattle.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

import com.cardbattle.dto.RoomPlayerVO;

/** room_players 테이블 접근. 트랜잭션을 위해 Connection을 인자로 받는다. */
public class RoomPlayerDAO {

    private static final String COLUMNS =
            "p.room_player_id, p.room_id, p.user_id, p.is_bot, p.seat_no, p.nickname, p.god, p.joined_at";

    public void insert(Connection conn, RoomPlayerVO p) throws SQLException {
        String sql = "INSERT INTO room_players (room_id, user_id, is_bot, seat_no, nickname, god) VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, p.getRoomId());
            if (p.getUserId() == null) {
                ps.setNull(2, Types.BIGINT);
            } else {
                ps.setLong(2, p.getUserId());
            }
            ps.setBoolean(3, p.isBot());
            ps.setInt(4, p.getSeatNo());
            ps.setString(5, p.getNickname());
            if (p.getGod() == null) {
                ps.setNull(6, Types.VARCHAR);
            } else {
                ps.setString(6, p.getGod());
            }
            ps.executeUpdate();
        }
    }

    /** 방의 참가자를 좌석 순서로 돌려준다. */
    public List<RoomPlayerVO> findByRoom(Connection conn, long roomId) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM room_players p WHERE p.room_id = ? ORDER BY p.seat_no";
        List<RoomPlayerVO> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, roomId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(map(rs));
                }
            }
        }
        return list;
    }

    /** 사람이 들어가 있는 대기·진행 중 방의 room_id. 없으면 null. */
    public Long findActiveRoomIdOfUser(Connection conn, long userId) throws SQLException {
        String sql = "SELECT p.room_id FROM room_players p JOIN rooms r ON r.room_id = p.room_id "
                + "WHERE p.user_id = ? AND r.status IN ('WAITING', 'PLAYING') LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : null;
            }
        }
    }

    public void deleteUser(Connection conn, long roomId, long userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "DELETE FROM room_players WHERE room_id = ? AND user_id = ?")) {
            ps.setLong(1, roomId);
            ps.setLong(2, userId);
            ps.executeUpdate();
        }
    }

    /** 사람 참가자의 신을 바꾼다. 바뀐 행 수를 돌려준다. */
    public int updateGod(Connection conn, long roomId, long userId, String god) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE room_players SET god = ? WHERE room_id = ? AND user_id = ?")) {
            ps.setString(1, god);
            ps.setLong(2, roomId);
            ps.setLong(3, userId);
            return ps.executeUpdate();
        }
    }

    public void deleteById(Connection conn, long roomPlayerId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM room_players WHERE room_player_id = ?")) {
            ps.setLong(1, roomPlayerId);
            ps.executeUpdate();
        }
    }

    private RoomPlayerVO map(ResultSet rs) throws SQLException {
        RoomPlayerVO p = new RoomPlayerVO();
        p.setRoomPlayerId(rs.getLong("room_player_id"));
        p.setRoomId(rs.getLong("room_id"));
        long userId = rs.getLong("user_id");
        p.setUserId(rs.wasNull() ? null : userId);
        p.setBot(rs.getBoolean("is_bot"));
        p.setSeatNo(rs.getInt("seat_no"));
        p.setNickname(rs.getString("nickname"));
        p.setGod(rs.getString("god"));
        Timestamp joined = rs.getTimestamp("joined_at");
        p.setJoinedAt(joined == null ? null : joined.toLocalDateTime());
        return p;
    }

    /** 게임 중 이탈한 사람의 자리를 컴퓨터로 바꾼다 (신은 그대로) */
    public void convertToBot(Connection conn, long roomPlayerId, String nickname) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE room_players SET user_id = NULL, is_bot = TRUE, nickname = ? WHERE room_player_id = ?")) {
            ps.setString(1, nickname);
            ps.setLong(2, roomPlayerId);
            ps.executeUpdate();
        }
    }
}
