package com.cardbattle.service;

import static com.cardbattle.support.GameFixture.cardIds;
import static com.cardbattle.support.GameFixture.cardNames;
import static com.cardbattle.support.GameFixture.expire;
import static com.cardbattle.support.GameFixture.hand;
import static com.cardbattle.support.GameFixture.scalar;
import static com.cardbattle.support.GameFixture.text;
import static com.cardbattle.support.GameFixture.update;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cardbattle.service.GameService.PlayCommand;
import com.cardbattle.support.TestDatabase;
import com.cardbattle.util.DBUtil;

/**
 * 9단계 완료 기준: 마감 지난 턴 자동 제출(막기·마법 카드 제외), 마감 지난 방어 선택은 받기 처리, 마감 전 미처리.
 * 좌석: 11=0, 22=1. 시작 HP 50.
 */
class GameTimeoutTest {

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
            exec(conn, "DELETE FROM game_results");   // 끝난 게임의 전적 기록(11단계)이 games를 참조한다
            exec(conn, "DELETE FROM games");
            exec(conn, "DELETE FROM rooms");
        }
    }

    private long startGame() throws Exception {
        long roomId = roomService.createRoom(u1, "타이머", 2, 0, 50);
        roomService.joinRoom(u2, roomId);
        roomService.selectGod(u1, roomId, "EARTH");
        roomService.selectGod(u2, roomId, "EARTH");
        long gameId = gameService.startGame(u1, roomId);
        update("UPDATE games SET current_seat = 0 WHERE game_id = ?", gameId);
        return gameId;
    }

    @Test
    void expiredTurnIsAutoPlayedWithMainCard() throws Exception {
        long gameId = startGame();
        hand(gameId, 0, "방패", "관통", "단검");
        hand(gameId, 1, "붕대");
        expire(gameId);
        assertEquals(1, gameService.processExpiredGames());
        assertEquals(42, hp(gameId, 1));
        assertTrue(cardNames(gameId, 0).contains("방패"));
        assertTrue(cardNames(gameId, 0).contains("관통"));
        assertEquals(1, scalar("SELECT current_seat FROM games WHERE game_id = ?", gameId));
        // 새 턴의 마감 시간이 다시 정해져서 바로 또 처리되지 않는다
        assertTrue(gameService.getState(u1, gameId).getDeadlineRemainingMs() > 0);
        assertEquals(0, gameService.processExpiredGames());
    }

    @Test
    void expiredTurnWithoutMainCardDiscardsOne() throws Exception {
        long gameId = startGame();
        hand(gameId, 0, "방패", "관통");
        hand(gameId, 1, "붕대");
        expire(gameId);
        assertEquals(1, gameService.processExpiredGames());
        assertEquals(1, cardIds(gameId, 0).size());
        assertEquals(1, scalar("SELECT current_seat FROM games WHERE game_id = ?", gameId));
    }

    @Test
    void expiredResponseIsTaken() throws Exception {
        long gameId = startGame();
        hand(gameId, 0, "단검");
        hand(gameId, 1, "방패", "붕대");
        gameService.playCard(u1, gameId, new PlayCommand(cardIds(gameId, 0).get(0), 1, null, null, false, null));
        assertEquals("RESPONSE", text("SELECT phase FROM games WHERE game_id = ?", gameId));
        expire(gameId);
        assertEquals(1, gameService.processExpiredGames());
        assertEquals("TURN", text("SELECT phase FROM games WHERE game_id = ?", gameId));
        assertEquals(42, hp(gameId, 1));
        assertTrue(cardNames(gameId, 1).contains("방패"));   // 받기 처리라 방패는 그대로
    }

    @Test
    void gameBeforeDeadlineIsNotTouched() throws Exception {
        long gameId = startGame();
        long version = scalar("SELECT state_version FROM games WHERE game_id = ?", gameId);
        assertEquals(0, gameService.processExpiredGames());
        assertEquals(version, scalar("SELECT state_version FROM games WHERE game_id = ?", gameId));
        assertEquals(50, hp(gameId, 1));
    }

    @Test
    void finishedGameIsNotTouched() throws Exception {
        long gameId = startGame();
        update("UPDATE games SET status = 'FINISHED' WHERE game_id = ?", gameId);
        expire(gameId);
        assertEquals(0, gameService.processExpiredGames());
    }

    @Test
    void playAfterDeadlineIsRejected() throws Exception {
        long gameId = startGame();
        hand(gameId, 0, "단검");
        hand(gameId, 1, "붕대");
        expire(gameId);
        long dagger = cardIds(gameId, 0).get(0);
        assertThrows(GameException.class, () ->
                gameService.playCard(u1, gameId, new PlayCommand(dagger, 1, null, null, false, null)));
        assertEquals(50, hp(gameId, 1));
        assertFalse(cardIds(gameId, 0).isEmpty());
    }

    private static int hp(long gameId, int seat) throws Exception {
        return (int) scalar("SELECT hp FROM game_players WHERE game_id = ? AND seat_no = " + seat, gameId);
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
