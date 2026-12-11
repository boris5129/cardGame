package com.cardbattle.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import com.cardbattle.dto.RoomVO;

/** rooms 테이블 접근. 트랜잭션을 위해 Connection을 인자로 받는다. */
public class RoomDAO {

    private static final String COLUMNS =
            "r.room_id, r.title, r.host_user_id, r.max_players, r.bot_count, r.start_hp, r.status, r.created_at";

    /** 방을 만들고 새 room_id를 돌려준다. */
    public long insert(Connection conn, RoomVO room) throws SQLException {
        String sql = "INSERT INTO rooms (title, host_user_id, max_players, bot_count, start_hp) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, room.getTitle());
            ps.setLong(2, room.getHostUserId());
            ps.setInt(3, room.getMaxPlayers());
            ps.setInt(4, room.getBotCount());
            ps.setInt(5, room.getStartHp());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    /** 방 하나를 찾는다. 없으면 null. */
    public RoomVO findById(Connection conn, long roomId) throws SQLException {
        return findOne(conn, "SELECT " + COLUMNS + " FROM rooms r WHERE r.room_id = ?", roomId);
    }

    /** 같은 방에 대한 동시 입장·퇴장을 막기 위해 행 잠금을 걸고 읽는다. 트랜잭션 안에서 호출한다. */
    public RoomVO findByIdForUpdate(Connection conn, long roomId) throws SQLException {
        return findOne(conn, "SELECT " + COLUMNS + " FROM rooms r WHERE r.room_id = ? FOR UPDATE", roomId);
    }

    /** 로비 목록: 지정한 상태의 방을 최신순으로, 현재 인원과 함께 돌려준다. */
    public List<RoomVO> findByStatuses(Connection conn, String status1, String status2) throws SQLException {
        String sql = "SELECT " + COLUMNS + ", "
                + "(SELECT COUNT(*) FROM room_players p WHERE p.room_id = r.room_id) AS player_count "
                + "FROM rooms r WHERE r.status IN (?, ?) ORDER BY r.room_id DESC";
        List<RoomVO> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status1);
            ps.setString(2, status2);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    RoomVO room = map(rs);
                    room.setPlayerCount(rs.getInt("player_count"));
                    list.add(room);
                }
            }
        }
        return list;
    }

    public void updateHost(Connection conn, long roomId, long hostUserId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE rooms SET host_user_id = ? WHERE room_id = ?")) {
            ps.setLong(1, hostUserId);
            ps.setLong(2, roomId);
            ps.executeUpdate();
        }
    }

    /** 컴퓨터 수와 전체 인원을 함께 바꾼다 (사람 자리 수는 그대로). */
    public void updateBotCount(Connection conn, long roomId, int botCount, int maxPlayers) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE rooms SET bot_count = ?, max_players = ? WHERE room_id = ?")) {
            ps.setInt(1, botCount);
            ps.setInt(2, maxPlayers);
            ps.setLong(3, roomId);
            ps.executeUpdate();
        }
    }

    public void updateStartHp(Connection conn, long roomId, int startHp) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE rooms SET start_hp = ? WHERE room_id = ?")) {
            ps.setInt(1, startHp);
            ps.setLong(2, roomId);
            ps.executeUpdate();
        }
    }

    public void updateStatus(Connection conn, long roomId, String status) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE rooms SET status = ? WHERE room_id = ?")) {
            ps.setString(1, status);
            ps.setLong(2, roomId);
            ps.executeUpdate();
        }
    }

    /** 방을 지운다. room_players는 ON DELETE CASCADE로 함께 지워진다. */
    public void delete(Connection conn, long roomId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM rooms WHERE room_id = ?")) {
            ps.setLong(1, roomId);
            ps.executeUpdate();
        }
    }

    private RoomVO findOne(Connection conn, String sql, long roomId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, roomId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    private RoomVO map(ResultSet rs) throws SQLException {
        RoomVO r = new RoomVO();
        r.setRoomId(rs.getLong("room_id"));
        r.setTitle(rs.getString("title"));
        r.setHostUserId(rs.getLong("host_user_id"));
        r.setMaxPlayers(rs.getInt("max_players"));
        r.setBotCount(rs.getInt("bot_count"));
        r.setStartHp(rs.getInt("start_hp"));
        r.setStatus(rs.getString("status"));
        Timestamp created = rs.getTimestamp("created_at");
        r.setCreatedAt(created == null ? null : created.toLocalDateTime());
        return r;
    }
}
