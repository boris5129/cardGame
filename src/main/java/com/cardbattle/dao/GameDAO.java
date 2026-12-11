package com.cardbattle.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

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
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, TIMESTAMPADD(SECOND, ?, NOW()), ?)";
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

    private static final String SELECT = "SELECT game_id, room_id, status, phase, start_hp, current_seat, direction, "
            + "pending_skips, turn_no, turn_deadline, pending_game_card_id, pending_target_seat, pending_magic_game_card_id, "
            + "pending_use_god, pending_god_target_seat, state_version, winner_room_player_id, started_at, ended_at, "
            + "GREATEST(0, FLOOR(TIMESTAMPDIFF(MICROSECOND, NOW(3), turn_deadline) / 1000)) AS remaining_ms "
            + "FROM games WHERE game_id = ?";

    public GameVO findById(Connection conn, long gameId) throws SQLException {
        return find(conn, SELECT, gameId);
    }

    /** 카드 제출·방어 선택 처리 중 다른 요청이 같은 게임을 바꾸지 못하게 행을 잠근다. */
    public GameVO findByIdForUpdate(Connection conn, long gameId) throws SQLException {
        return find(conn, SELECT + " FOR UPDATE", gameId);
    }

    private GameVO find(Connection conn, String sql, long gameId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /**
     * 처리 결과를 저장하고 state_version을 1 올린다.
     * deadlineSeconds가 null이면 마감 시간을 그대로 두고, 값이 있으면 DB 시계 기준 지금 + 그 초로 다시 정한다.
     * 게임이 끝나면(status=FINISHED) ended_at을 기록한다.
     */
    public void updateState(Connection conn, GameVO g, Integer deadlineSeconds) throws SQLException {
        // MySQL과 개발용 H2 모두에서 도는 문법만 쓴다 (IF, DATE_ADD 대신 마감 시간 컬럼을 조건부로 넣고 TIMESTAMPADD, CASE 사용)
        String sql = "UPDATE games SET status = ?, phase = ?, current_seat = ?, direction = ?, pending_skips = ?, turn_no = ?, "
                + (deadlineSeconds == null ? "" : "turn_deadline = TIMESTAMPADD(SECOND, ?, NOW()), ")
                + "pending_game_card_id = ?, pending_target_seat = ?, pending_magic_game_card_id = ?, pending_use_god = ?, "
                + "pending_god_target_seat = ?, winner_room_player_id = ?, "
                + "ended_at = CASE WHEN ? = 'FINISHED' THEN NOW() ELSE ended_at END, state_version = state_version + 1 WHERE game_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            int i = 1;
            ps.setString(i++, g.getStatus());
            ps.setString(i++, g.getPhase());
            ps.setInt(i++, g.getCurrentSeat());
            ps.setInt(i++, g.getDirection());
            ps.setInt(i++, g.getPendingSkips());
            ps.setInt(i++, g.getTurnNo());
            if (deadlineSeconds != null) {
                ps.setInt(i++, deadlineSeconds);
            }
            setLong(ps, i++, g.getPendingGameCardId());
            setInt(ps, i++, g.getPendingTargetSeat());
            setLong(ps, i++, g.getPendingMagicGameCardId());
            ps.setBoolean(i++, g.isPendingUseGod());
            setInt(ps, i++, g.getPendingGodTargetSeat());
            setLong(ps, i++, g.getWinnerRoomPlayerId());
            ps.setString(i++, g.getStatus());
            ps.setLong(i, g.getGameId());
            ps.executeUpdate();
        }
    }

    private static void setInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }

    private static void setLong(PreparedStatement ps, int index, Long value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.BIGINT);
        } else {
            ps.setLong(index, value);
        }
    }

    /** 마감 시간이 지난 진행 중 게임 id (타임아웃 스케줄러용) */
    public List<Long> findExpiredPlayingIds(Connection conn) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT game_id FROM games WHERE status = 'PLAYING' AND turn_deadline <= NOW() ORDER BY game_id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                ids.add(rs.getLong(1));
            }
        }
        return ids;
    }

    /** 봇이 행동할 수 있는 게임: 현재 턴이 살아 있는 봇이거나, 방어 선택을 기다리는 봇이 있다 */
    public record BotCandidate(long gameId, String phase, long remainingMs) {
    }

    public List<BotCandidate> findBotCandidates(Connection conn) throws SQLException {
        String sql = "SELECT g.game_id, g.phase, "
                + "GREATEST(0, FLOOR(TIMESTAMPDIFF(MICROSECOND, NOW(3), g.turn_deadline) / 1000)) AS remaining_ms "
                + "FROM games g WHERE g.status = 'PLAYING' AND ("
                + " (g.phase = 'TURN' AND EXISTS (SELECT 1 FROM game_players gp "
                + "   JOIN room_players rp ON rp.room_player_id = gp.room_player_id "
                + "   WHERE gp.game_id = g.game_id AND gp.seat_no = g.current_seat AND gp.alive AND rp.is_bot))"
                + " OR (g.phase = 'RESPONSE' AND EXISTS (SELECT 1 FROM game_responses r "
                + "   JOIN game_players gp ON gp.game_id = r.game_id AND gp.seat_no = r.seat_no "
                + "   JOIN room_players rp ON rp.room_player_id = gp.room_player_id "
                + "   WHERE r.game_id = g.game_id AND r.choice = 'WAITING' AND rp.is_bot))"
                + ") ORDER BY g.game_id";
        List<BotCandidate> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new BotCandidate(rs.getLong(1), rs.getString(2), rs.getLong(3)));
            }
        }
        return list;
    }

    /** 진행 중 게임의 사람 참가자 (접속 끊김 확인용) */
    public record PlayingHuman(long gameId, long userId) {
    }

    public List<PlayingHuman> findPlayingHumans(Connection conn) throws SQLException {
        String sql = "SELECT g.game_id, rp.user_id FROM games g "
                + "JOIN game_players gp ON gp.game_id = g.game_id "
                + "JOIN room_players rp ON rp.room_player_id = gp.room_player_id "
                + "WHERE g.status = 'PLAYING' AND rp.user_id IS NOT NULL ORDER BY g.game_id";
        List<PlayingHuman> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new PlayingHuman(rs.getLong(1), rs.getLong(2)));
            }
        }
        return list;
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
        long pendingMagic = rs.getLong("pending_magic_game_card_id");
        g.setPendingMagicGameCardId(rs.wasNull() ? null : pendingMagic);
        g.setPendingUseGod(rs.getBoolean("pending_use_god"));
        int godTarget = rs.getInt("pending_god_target_seat");
        g.setPendingGodTargetSeat(rs.wasNull() ? null : godTarget);
        g.setStateVersion(rs.getLong("state_version"));
        long winner = rs.getLong("winner_room_player_id");
        g.setWinnerRoomPlayerId(rs.wasNull() ? null : winner);
        g.setStartedAt(toLocal(rs.getTimestamp("started_at")));
        g.setEndedAt(toLocal(rs.getTimestamp("ended_at")));
        g.setDeadlineRemainingMs(rs.getLong("remaining_ms"));
        return g;
    }

    private static LocalDateTime toLocal(Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }
}
