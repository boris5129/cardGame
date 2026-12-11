package com.cardbattle.service;

import static com.cardbattle.support.GameFixture.cardIds;
import static com.cardbattle.support.GameFixture.expire;
import static com.cardbattle.support.GameFixture.hand;
import static com.cardbattle.support.GameFixture.scalar;
import static com.cardbattle.support.GameFixture.text;
import static com.cardbattle.support.GameFixture.update;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cardbattle.dto.GameStateView;
import com.cardbattle.service.GameService.PlayCommand;
import com.cardbattle.support.TestDatabase;
import com.cardbattle.util.DBUtil;

/**
 * 11단계 완료 기준: 최후 1인 승리, 순위 기록, 사람만 game_results 기록, users 전적 갱신.
 * 좌석: 11=0, 22=1 (봇은 그 뒤). 시작 HP 50.
 */
class GameEndTest {

    private final RoomService roomService = new RoomService();
    private final GameService gameService = new GameService();

    private static long u1;
    private static long u2;

    @BeforeAll
    static void setUp() throws Exception {
        DBUtil.setDataSource(TestDatabase.recreate());
        u1 = userId("11");
        u2 = userId("22");
    }

    @BeforeEach
    void clean() throws Exception {
        try (Connection conn = DBUtil.getConnection()) {
            exec(conn, "DELETE FROM game_results");
            exec(conn, "DELETE FROM games");
            exec(conn, "DELETE FROM rooms");
            exec(conn, "UPDATE users SET total_games = 0, wins = 0");
        }
    }

    private long roomId;

    private long startGame(int humans, int bots) throws Exception {
        roomId = roomService.createRoom(u1, "종료", humans, bots, 50);
        roomService.selectGod(u1, roomId, "EARTH");
        if (humans == 2) {
            roomService.joinRoom(u2, roomId);
            roomService.selectGod(u2, roomId, "EARTH");
        }
        long gameId = gameService.startGame(u1, roomId);
        update("UPDATE games SET current_seat = 0 WHERE game_id = ?", gameId);
        return gameId;
    }

    private void play(long gameId, long userId, int seat, int target) throws Exception {
        gameService.playCard(userId, gameId, new PlayCommand(cardIds(gameId, seat).get(0), target, null, null, false, null));
    }

    @Test
    void lastSurvivorWinsAndHumansAreRecorded() throws Exception {
        long gameId = startGame(2, 0);
        hand(gameId, 0, "단검");
        hand(gameId, 1, "붕대");
        update("UPDATE game_players SET hp = 5 WHERE seat_no = 1 AND game_id = ?", gameId);
        play(gameId, u1, 0, 1);

        assertEquals("FINISHED", text("SELECT status FROM games WHERE game_id = ?", gameId));
        assertEquals(1, scalar("SELECT rank_no FROM game_players WHERE seat_no = 0 AND game_id = ?", gameId));
        assertEquals(2, scalar("SELECT rank_no FROM game_players WHERE seat_no = 1 AND game_id = ?", gameId));
        assertEquals(scalar("SELECT room_player_id FROM game_players WHERE seat_no = 0 AND game_id = ?", gameId),
                scalar("SELECT winner_room_player_id FROM games WHERE game_id = ?", gameId));
        assertEquals(2, scalar("SELECT COUNT(*) FROM game_results WHERE game_id = ?", gameId));
        assertEquals(1, scalar("SELECT rank_no FROM game_results WHERE user_id = " + u1 + " AND game_id = ?", gameId));
        assertEquals(2, scalar("SELECT rank_no FROM game_results WHERE user_id = " + u2 + " AND game_id = ?", gameId));
        assertEquals(1, record(u1, "total_games"));
        assertEquals(1, record(u1, "wins"));
        assertEquals(1, record(u2, "total_games"));
        assertEquals(0, record(u2, "wins"));
        // 방은 대기실로 돌아간다
        assertEquals("WAITING", text("SELECT status FROM rooms WHERE room_id = ?", roomId));
    }

    @Test
    void botsAreNotRecorded() throws Exception {
        long gameId = startGame(1, 1);
        hand(gameId, 0, "단검");
        hand(gameId, 1, "붕대");
        update("UPDATE game_players SET hp = 5 WHERE seat_no = 1 AND game_id = ?", gameId);
        play(gameId, u1, 0, 1);
        assertEquals(1, scalar("SELECT COUNT(*) FROM game_results WHERE game_id = ?", gameId));
        assertEquals(1, record(u1, "wins"));
    }

    @Test
    void humanLosingToBotGetsGameButNoWin() throws Exception {
        long gameId = startGame(1, 1);
        hand(gameId, 0, "붕대");
        hand(gameId, 1, "단검");
        update("UPDATE game_players SET hp = 3 WHERE seat_no = 0 AND game_id = ?", gameId);
        update("UPDATE games SET current_seat = 1 WHERE game_id = ?", gameId);
        expire(gameId);
        gameService.processExpiredGames();   // 봇 차례 시간 초과 자동 제출: 단검 → 사람
        assertEquals("FINISHED", text("SELECT status FROM games WHERE game_id = ?", gameId));
        assertEquals(2, scalar("SELECT rank_no FROM game_results WHERE user_id = " + u1 + " AND game_id = ?", gameId));
        assertEquals(1, record(u1, "total_games"));
        assertEquals(0, record(u1, "wins"));
    }

    @Test
    void finishedGameIsRecordedOnlyOnce() throws Exception {
        long gameId = startGame(2, 0);
        hand(gameId, 0, "단검");
        hand(gameId, 1, "붕대");
        update("UPDATE game_players SET hp = 5 WHERE seat_no = 1 AND game_id = ?", gameId);
        play(gameId, u1, 0, 1);
        assertThrows(GameException.class, () -> gameService.respond(u2, gameId, false, null));
        expire(gameId);
        assertEquals(0, gameService.processExpiredGames());
        assertEquals(2, scalar("SELECT COUNT(*) FROM game_results WHERE game_id = ?", gameId));
        assertEquals(1, record(u1, "total_games"));
    }

    @Test
    void stateShowsRanksAndRoomForResultScreen() throws Exception {
        long gameId = startGame(2, 0);
        hand(gameId, 0, "단검");
        hand(gameId, 1, "붕대");
        update("UPDATE game_players SET hp = 5 WHERE seat_no = 1 AND game_id = ?", gameId);
        play(gameId, u1, 0, 1);
        GameStateView s = gameService.getState(u2, gameId);
        assertEquals("FINISHED", s.getStatus());
        assertEquals(roomId, s.getRoomId());
        assertEquals(1, s.getPlayers().get(0).getRankNo());
        assertEquals(2, s.getPlayers().get(1).getRankNo());
        assertEquals(0, s.getDeadlineRemainingMs());
    }

    private static int record(long userId, String column) throws Exception {
        return (int) scalar("SELECT " + column + " FROM users WHERE user_id = ?", userId);
    }

    private static void exec(Connection conn, String sql) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.executeUpdate();
        }
    }

    private static long userId(String loginId) throws Exception {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT user_id FROM users WHERE login_id = ?")) {
            ps.setString(1, loginId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }
}
