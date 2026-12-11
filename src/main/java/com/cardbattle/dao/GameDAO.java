package com.cardbattle.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;

import com.cardbattle.dto.GameVO;

/** games 테이블 접근. 트랜잭션을 위해 Connection을 인자로 받는다. */
public class GameDAO {

    /**
     * 게임을 만들고 새 game_id를 돌려준다.
     * 마감 시간은 DB 시계 기준 (지금 + deadlineSeconds초)으로 정해 서버·DB 시간대 차이를 피한다.
     */
    public long insert(Connection conn, GameVO game, int deadlineSeconds) throws SQLException {
        String sql = "INSERT INTO games (room_id, status, phase, start_hp, current_seat, direction, pending_skips, "
                + "turn_no, turn_deadline, state_version) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, DATE_ADD(NOW(), INTERVAL ? SECOND), ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, game.getRoomId());
            ps.setString(2, game.getStatus());
            ps.setString(3, game.getPhase());
            ps.setInt(4, game.getStartHp());
            ps.setInt(5, game.getCurrentSeat());
            ps.setInt(6, game.getDirection());
            ps.setInt(7, game.getPendingSkips());
            ps.setInt(8, game.getTurnNo());
            ps.setInt(9, deadlineSeconds);
            ps.setLong(10, game.getStateVersion());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    public GameVO findById(Connection conn, long gameId) throws SQLException {
        String sql = "SELECT game_id, room_id, status, phase, start_hp, current_seat, direction, pending_skips, turn_no, "
                + "turn_deadline, pending_game_card_id, pending_target_seat, state_version, winner_room_player_id, "
                + "started_at, ended_at FROM games WHERE game_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /** 방에서 진행 중인 게임의 id. 없으면 null. */
    public Long findPlayingIdByRoom(Connection conn, long roomId) throws SQLException {
        String sql = "SELECT game_id FROM games WHERE room_id = ? AND status = 'PLAYING' ORDER BY game_id DESC LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, roomId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : null;
            }
        }
    }

    private GameVO map(ResultSet rs) throws SQLException {
        GameVO g = new GameVO();
        g.setGameId(rs.getLong("game_id"));
        g.setRoomId(rs.getLong("room_id"));
        g.setStatus(rs.getString("status"));
        g.setPhase(rs.getString("phase"));
        g.setStartHp(rs.getInt("start_hp"));
        g.setCurrentSeat(rs.getInt("current_seat"));
        g.setDirection(rs.getInt("direction"));
        g.setPendingSkips(rs.getInt("pending_skips"));
        g.setTurnNo(rs.getInt("turn_no"));
        g.setTurnDeadline(toLocal(rs.getTimestamp("turn_deadline")));
        long pendingCard = rs.getLong("pending_game_card_id");
        g.setPendingGameCardId(rs.wasNull() ? null : pendingCard);
        int pendingTarget = rs.getInt("pending_target_seat");
        g.setPendingTargetSeat(rs.wasNull() ? null : pendingTarget);
        g.setStateVersion(rs.getLong("state_version"));
        long winner = rs.getLong("winner_room_player_id");
        g.setWinnerRoomPlayerId(rs.wasNull() ? null : winner);
        g.setStartedAt(toLocal(rs.getTimestamp("started_at")));
        g.setEndedAt(toLocal(rs.getTimestamp("ended_at")));
        return g;
    }

    private static LocalDateTime toLocal(Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }
}
