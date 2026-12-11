package com.cardbattle.service;

import static com.cardbattle.support.GameFixture.cardIds;
import static com.cardbattle.support.GameFixture.expire;
import static com.cardbattle.support.GameFixture.hand;
import static com.cardbattle.support.GameFixture.scalar;
import static com.cardbattle.support.GameFixture.text;
import static com.cardbattle.support.GameFixture.update;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cardbattle.game.GameConfig;
import com.cardbattle.service.GameService.PlayCommand;
import com.cardbattle.support.TestDatabase;
import com.cardbattle.util.DBUtil;

/**
 * 10단계 완료 기준: 봇 턴 자동 진행, 봇 방어 선택, 봇도 같은 검증 경로 사용.
 * 사람(11)은 0번 좌석, 봇은 그 뒤 좌석. 시작 HP 50.
 */
class BotServiceTest {

    private final RoomService roomService = new RoomService();
    private final GameService gameService = new GameService();
    private final BotService botService = new BotService();

    private static long u1;

    @BeforeAll
    static void setUp() throws Exception {
        DBUtil.setDataSource(TestDatabase.recreate());
        u1 = userId("11");
    }

    @BeforeEach
    void clean() throws Exception {
        try (Connection conn = DBUtil.getConnection()) {
            exec(conn, "DELETE FROM game_results");   // 끝난 게임의 전적 기록(11단계)이 games를 참조한다
            exec(conn, "DELETE FROM games");
            exec(conn, "DELETE FROM rooms");
        }
    }

    private long startGame(int bots) throws Exception {
        long roomId = roomService.createRoom(u1, "봇", 1, bots, 50);
        roomService.selectGod(u1, roomId, "EARTH");
        return gameService.startGame(u1, roomId);
    }

    /** 현재 턴(또는 방어 선택)이 시작된 지 seconds초 지난 것으로 만든다 */
    private static void elapsed(long gameId, int seconds) throws Exception {
        String phase = text("SELECT phase FROM games WHERE game_id = ?", gameId);
        int limit = "RESPONSE".equals(phase) ? GameConfig.RESPONSE_SECONDS : GameConfig.TURN_SECONDS;
        update("UPDATE games SET turn_deadline = TIMESTAMPADD(SECOND, " + (limit - seconds) + ", NOW()) WHERE game_id = ?", gameId);
    }

    @Test
    void botPlaysItsTurnAfterDelay() throws Exception {
        long gameId = startGame(2);
        hand(gameId, 0, "붕대");
        hand(gameId, 1, "단검");
        hand(gameId, 2, "붕대");
        update("UPDATE games SET current_seat = 1 WHERE game_id = ?", gameId);
        elapsed(gameId, 3);
        long version = scalar("SELECT state_version FROM games WHERE game_id = ?", gameId);

        assertEquals(1, botService.processBotActions());
        assertEquals(version + 1, scalar("SELECT state_version FROM games WHERE game_id = ?", gameId));
        assertEquals(2, scalar("SELECT turn_no FROM games WHERE game_id = ?", gameId));
        assertNotEquals(1, scalar("SELECT current_seat FROM games WHERE game_id = ?", gameId));
        // 단검 8 피해가 사람 또는 다른 봇에게
        assertEquals(150 - 8, scalar("SELECT SUM(hp) FROM game_players WHERE game_id = ?", gameId));
    }

    @Test
    void botWaitsAtLeastOneSecond() throws Exception {
        long gameId = startGame(2);
        update("UPDATE games SET current_seat = 1 WHERE game_id = ?", gameId);
        elapsed(gameId, 0);
        long version = scalar("SELECT state_version FROM games WHERE game_id = ?", gameId);
        assertEquals(0, botService.processBotActions());
        assertEquals(version, scalar("SELECT state_version FROM games WHERE game_id = ?", gameId));
    }

    @Test
    void humanTurnIsNotPlayedByBot() throws Exception {
        long gameId = startGame(2);
        update("UPDATE games SET current_seat = 0 WHERE game_id = ?", gameId);
        elapsed(gameId, 5);
        assertEquals(0, botService.processBotActions());
        assertEquals(1, scalar("SELECT turn_no FROM games WHERE game_id = ?", gameId));
    }

    @Test
    void botBlocksSingleAttack() throws Exception {
        long gameId = startGame(2);
        hand(gameId, 0, "장검");
        hand(gameId, 1, "방패", "붕대");
        hand(gameId, 2, "붕대");
        update("UPDATE games SET current_seat = 0 WHERE game_id = ?", gameId);
        gameService.playCard(u1, gameId, new PlayCommand(cardIds(gameId, 0).get(0), 1, null, null, false, null));
        assertEquals("RESPONSE", text("SELECT phase FROM games WHERE game_id = ?", gameId));
        elapsed(gameId, 2);

        assertEquals(1, botService.processBotActions());
        assertEquals("TURN", text("SELECT phase FROM games WHERE game_id = ?", gameId));
        assertEquals(50, scalar("SELECT hp FROM game_players WHERE game_id = ? AND seat_no = 1", gameId));
    }

    @Test
    void oneHumanAndSevenBotsPlayToTheEnd() throws Exception {
        long gameId = startGame(7);
        int steps = 0;
        int botActions = 0;
        while (!"FINISHED".equals(text("SELECT status FROM games WHERE game_id = ?", gameId)) && steps < 5000) {
            steps++;
            elapsed(gameId, 3);
            int acted = botService.processBotActions();
            botActions += acted;
            if (acted == 0) {
                // 사람 차례(또는 사람의 방어 선택)는 시간 초과로 넘긴다
                expire(gameId);
                gameService.processExpiredGames();
                // 12단계 기획(연속 3회 시간 초과 시 이탈)으로 사람이 빠지면 봇끼리 끝까지 가는지 볼 수 없다.
                // 이 테스트는 봇 진행을 보므로 사람은 자리를 지키는 것으로 둔다 (이탈 규칙은 GameLeaveTest에서 검증)
                GameService.resetTimeouts(gameId, u1);
            }
        }
        assertEquals("FINISHED", text("SELECT status FROM games WHERE game_id = ?", gameId));
        assertEquals(1, scalar("SELECT COUNT(*) FROM game_players WHERE game_id = ? AND alive", gameId));
        // 순위는 1..8이 하나씩
        assertEquals(8, scalar("SELECT COUNT(DISTINCT rank_no) FROM game_players WHERE game_id = ? AND rank_no BETWEEN 1 AND 8", gameId));
        assertTrue(scalar("SELECT COUNT(*) FROM game_players WHERE game_id = ? AND rank_no = 1 AND alive", gameId) == 1);
        // 봇 차례는 시간 초과가 아니라 봇이 직접 진행했다
        assertTrue(botActions > 0);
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
