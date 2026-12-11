package com.cardbattle.service;

import static com.cardbattle.support.GameFixture.cardIds;
import static com.cardbattle.support.GameFixture.expire;
import static com.cardbattle.support.GameFixture.hand;
import static com.cardbattle.support.GameFixture.scalar;
import static com.cardbattle.support.GameFixture.text;
import static com.cardbattle.support.GameFixture.update;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cardbattle.service.GameService.PlayCommand;
import com.cardbattle.support.TestDatabase;
import com.cardbattle.util.DBUtil;

/**
 * 12단계 완료 기준: 같은 턴 동시 제출 중 하나만 성공, 이탈 시 봇 교체와 꼴등 기록 (5.9).
 * 좌석: 11=0, 22=1, 33=2 (입장 순서), 봇은 그 뒤. 시작 HP 50.
 */
class GameLeaveTest {

    private final RoomService roomService = new RoomService();
    private final GameService gameService = new GameService();

    private static long u1;
    private static long u2;
    private static long u3;
    private long roomId;

    @BeforeAll
    static void setUp() throws Exception {
        DBUtil.setDataSource(TestDatabase.recreate());
        u1 = userId("11");
        u2 = userId("22");
        u3 = userId("33");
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

    private long startGame(int humans, int bots) throws Exception {
        roomId = roomService.createRoom(u1, "이탈", humans, bots, 50);
        roomService.selectGod(u1, roomId, "EARTH");
        if (humans >= 2) {
            roomService.joinRoom(u2, roomId);
            roomService.selectGod(u2, roomId, "EARTH");
        }
        if (humans >= 3) {
            roomService.joinRoom(u3, roomId);
            roomService.selectGod(u3, roomId, "EARTH");
        }
        long gameId = gameService.startGame(u1, roomId);
        update("UPDATE games SET current_seat = 0 WHERE game_id = ?", gameId);
        return gameId;
    }

    // ---------- 동시 제출 ----------

    @Test
    void onlyOneOfConcurrentSubmitsSucceeds() throws Exception {
        long gameId = startGame(2, 0);
        hand(gameId, 0, "붕대", "치유", "성수", "가죽 갑옷", "쇠 갑옷");
        hand(gameId, 1, "붕대");
        List<Long> ids = cardIds(gameId, 0);
        ExecutorService pool = Executors.newFixedThreadPool(ids.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (long id : ids) {
            // 서비스 객체가 달라도(다른 요청) 같은 게임이면 막혀야 한다
            GameService service = new GameService();
            Callable<Boolean> task = () -> {
                start.await();
                try {
                    service.playCard(u1, gameId, new PlayCommand(id, null, null, null, false, null));
                    return true;
                } catch (GameException e) {
                    return false;
                }
            };
            results.add(pool.submit(task));
        }
        start.countDown();
        int ok = 0;
        for (Future<Boolean> f : results) {
            if (f.get()) {
                ok++;
            }
        }
        pool.shutdown();
        assertEquals(1, ok);
        assertEquals(2, scalar("SELECT turn_no FROM games WHERE game_id = ?", gameId));
        assertEquals(2, scalar("SELECT state_version FROM games WHERE game_id = ?", gameId));
    }

    // ---------- 나가기 ----------

    @Test
    void leaverIsReplacedByBotAndRecordedLast() throws Exception {
        long gameId = startGame(2, 1);
        gameService.leaveGame(u2, gameId);

        assertEquals("PLAYING", text("SELECT status FROM games WHERE game_id = ?", gameId));
        assertEquals(1, scalar("SELECT is_bot FROM room_players rp JOIN game_players gp ON gp.room_player_id = rp.room_player_id "
                + "WHERE gp.seat_no = 1 AND gp.game_id = ?", gameId));
        assertTrue(text("SELECT rp.nickname FROM room_players rp JOIN game_players gp ON gp.room_player_id = rp.room_player_id "
                + "WHERE gp.seat_no = 1 AND gp.game_id = ?", gameId).startsWith("봇"));
        assertEquals(2, scalar("SELECT bot_count FROM rooms WHERE room_id = ?", roomId));
        assertEquals(3, scalar("SELECT rank_no FROM game_results WHERE user_id = " + u2 + " AND game_id = ?", gameId));
        assertEquals(1, record(u2, "total_games"));
        assertEquals(0, record(u2, "wins"));
        assertNull(roomService.findMyRoomId(u2));   // 다른 방에 들어갈 수 있다
        // 나간 사람은 더 이상 카드를 낼 수 없다
        assertThrows(GameException.class, () -> gameService.getState(u2, gameId));
    }

    @Test
    void earlierLeaverGetsLowerRank() throws Exception {
        long gameId = startGame(3, 1);   // 4명
        gameService.leaveGame(u3, gameId);
        gameService.leaveGame(u2, gameId);
        assertEquals(4, scalar("SELECT rank_no FROM game_results WHERE user_id = " + u3 + " AND game_id = ?", gameId));
        assertEquals(3, scalar("SELECT rank_no FROM game_results WHERE user_id = " + u2 + " AND game_id = ?", gameId));
        assertEquals("PLAYING", text("SELECT status FROM games WHERE game_id = ?", gameId));
    }

    @Test
    void hostLeavingPassesHostToEarliestHuman() throws Exception {
        long gameId = startGame(3, 0);
        gameService.leaveGame(u1, gameId);
        assertEquals(u2, scalar("SELECT host_user_id FROM rooms WHERE room_id = ?", roomId));
    }

    @Test
    void lastHumanLeavingIsRecordedAndClosesRoom() throws Exception {
        // 기획 확정(5.9): 마지막 사람도 꼴등 패배로 기록하고, 방은 삭제 대신 FINISHED로 닫는다
        long gameId = startGame(1, 1);
        gameService.leaveGame(u1, gameId);
        assertEquals("FINISHED", text("SELECT status FROM games WHERE game_id = ?", gameId));
        assertEquals("FINISHED", text("SELECT status FROM rooms WHERE room_id = ?", roomId));
        assertEquals(2, scalar("SELECT rank_no FROM game_results WHERE user_id = " + u1 + " AND game_id = ?", gameId));
        assertEquals(1, record(u1, "total_games"));
        assertNull(roomService.findMyRoomId(u1));
    }

    @Test
    void lastHumanLeavingAfterAnotherLeaver() throws Exception {
        long gameId = startGame(2, 1);
        gameService.leaveGame(u2, gameId);
        gameService.leaveGame(u1, gameId);
        assertEquals("FINISHED", text("SELECT status FROM games WHERE game_id = ?", gameId));
        assertEquals("FINISHED", text("SELECT status FROM rooms WHERE room_id = ?", roomId));
        assertEquals(3, scalar("SELECT rank_no FROM game_results WHERE user_id = " + u2 + " AND game_id = ?", gameId));
        assertEquals(2, scalar("SELECT rank_no FROM game_results WHERE user_id = " + u1 + " AND game_id = ?", gameId));
        assertEquals(1, record(u1, "total_games"));
        assertEquals(1, record(u2, "total_games"));
    }

    @Test
    void remainingPlayersAreReRankedWithoutTakeoverSeats() throws Exception {
        // 4명(11, 22, 33, 봇). 33이 나가 2번 자리는 컴퓨터가 이어받는다. 폭풍으로 셋이 동시에 탈락
        long gameId = startGame(3, 1);
        gameService.leaveGame(u3, gameId);
        hand(gameId, 0, "폭풍");
        hand(gameId, 1, "붕대");
        hand(gameId, 2, "붕대");
        hand(gameId, 3, "붕대");
        update("UPDATE game_players SET hp = 2 WHERE seat_no = 1 AND game_id = ?", gameId);
        update("UPDATE game_players SET hp = 4 WHERE seat_no = 2 AND game_id = ?", gameId);
        update("UPDATE game_players SET hp = 3 WHERE seat_no = 3 AND game_id = ?", gameId);
        gameService.playCard(u1, gameId, new PlayCommand(cardIds(gameId, 0).get(0), null, null, null, false, null));

        assertEquals("FINISHED", text("SELECT status FROM games WHERE game_id = ?", gameId));
        // 게임 안 순위: 11=1, 이어받은 컴퓨터=2, 봇=3, 22=4 → 이어받은 자리를 빼고 다시: 11=1, 봇=2, 22=3
        assertEquals(1, scalar("SELECT rank_no FROM game_results WHERE user_id = " + u1 + " AND game_id = ?", gameId));
        assertEquals(3, scalar("SELECT rank_no FROM game_results WHERE user_id = " + u2 + " AND game_id = ?", gameId));
        assertEquals(4, scalar("SELECT rank_no FROM game_results WHERE user_id = " + u3 + " AND game_id = ?", gameId));
        assertEquals(3, scalar("SELECT COUNT(DISTINCT rank_no) FROM game_results WHERE game_id = ?", gameId));
        assertEquals(1, record(u1, "wins"));
    }

    // ---------- 접속 끊김 ----------

    @Test
    void noPollingForTwentySecondsMeansLeave() throws Exception {
        long gameId = startGame(2, 1);
        long now = System.currentTimeMillis();
        GameService.markPolled(gameId, u1, now);
        GameService.markPolled(gameId, u2, now - 21_000);
        assertEquals(1, gameService.processDisconnects());
        assertEquals(1, scalar("SELECT COUNT(*) FROM game_results WHERE user_id = " + u2 + " AND game_id = ?", gameId));
        assertEquals(0, scalar("SELECT COUNT(*) FROM game_results WHERE user_id = " + u1 + " AND game_id = ?", gameId));
    }

    @Test
    void recentPollingKeepsPlayer() throws Exception {
        long gameId = startGame(2, 1);
        long now = System.currentTimeMillis();
        GameService.markPolled(gameId, u1, now - 5_000);
        GameService.markPolled(gameId, u2, now - 19_000);
        assertEquals(0, gameService.processDisconnects());
    }

    // ---------- 연속 시간 초과 ----------

    private void timeoutOnSeat1(long gameId) throws Exception {
        hand(gameId, 0, "붕대");
        hand(gameId, 1, "붕대");
        hand(gameId, 2, "붕대");
        update("UPDATE games SET current_seat = 1, phase = 'TURN' WHERE game_id = ?", gameId);
        expire(gameId);
        gameService.processExpiredGames();
    }

    @Test
    void threeTimeoutsInARowMeansLeave() throws Exception {
        long gameId = startGame(2, 1);
        timeoutOnSeat1(gameId);
        timeoutOnSeat1(gameId);
        assertEquals(0, scalar("SELECT COUNT(*) FROM game_results WHERE game_id = ?", gameId));
        timeoutOnSeat1(gameId);
        assertEquals(3, scalar("SELECT rank_no FROM game_results WHERE user_id = " + u2 + " AND game_id = ?", gameId));
    }

    @Test
    void playingYourselfResetsTimeoutCount() throws Exception {
        long gameId = startGame(2, 1);
        timeoutOnSeat1(gameId);
        timeoutOnSeat1(gameId);
        update("UPDATE games SET current_seat = 1, turn_deadline = DATE_ADD(NOW(), INTERVAL 15 SECOND) WHERE game_id = ?", gameId);
        hand(gameId, 1, "붕대");
        gameService.playCard(u2, gameId, new PlayCommand(cardIds(gameId, 1).get(0), null, null, null, false, null));
        timeoutOnSeat1(gameId);
        assertEquals(0, scalar("SELECT COUNT(*) FROM game_results WHERE game_id = ?", gameId));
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
