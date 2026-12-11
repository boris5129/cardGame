package com.cardbattle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cardbattle.dto.GameStateView;
import com.cardbattle.support.TestDatabase;
import com.cardbattle.util.DBUtil;

/** 5단계 완료 기준: 덱 장수 = deck_composition 합계, 손패 5장, 중복 배분 없음, seat 0..n-1 재배정, HP = 시작 HP */
class GameStartTest {

    private final RoomService roomService = new RoomService();
    private final GameService gameService = new GameService();

    private static long u1;
    private static long u2;
    private static long u3;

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
            exec(conn, "DELETE FROM game_results");   // 끝난 게임의 전적 기록(11단계)이 games를 참조한다
            exec(conn, "DELETE FROM games");
            exec(conn, "DELETE FROM rooms");
        }
    }

    /** 방장 + 22 입장 + 봇 n명, 사람 모두 신 선택 */
    private long readyRoom(int humanSeats, int bots, int startHp) throws Exception {
        long roomId = roomService.createRoom(u1, "게임", humanSeats, bots, startHp);
        roomService.joinRoom(u2, roomId);
        roomService.selectGod(u1, roomId, "FIRE");
        roomService.selectGod(u2, roomId, "WATER");
        return roomId;
    }

    @Test
    void startGameDealsFromFullDeck() throws Exception {
        long roomId = readyRoom(3, 2, 60);  // 사람 자리 3 중 2명, 봇 2 → 실제 4명
        long gameId = gameService.startGame(u1, roomId);

        try (Connection conn = DBUtil.getConnection()) {
            assertEquals(deckTotal(conn), count(conn, "SELECT COUNT(*) FROM game_cards WHERE game_id = ?", gameId));
            assertEquals(64, count(conn, "SELECT COUNT(*) FROM game_cards WHERE game_id = ?", gameId));
            // 카드 종류별 장수도 구성과 같다
            assertEquals(0, count(conn, "SELECT COUNT(*) FROM deck_composition d WHERE d.copies <> "
                    + "(SELECT COUNT(*) FROM game_cards g WHERE g.game_id = ? AND g.card_id = d.card_id)", gameId));
            // 손패 5장씩, 덱은 나머지
            assertEquals(4 * 5, count(conn, "SELECT COUNT(*) FROM game_cards WHERE game_id = ? AND location = 'HAND'", gameId));
            assertEquals(64 - 20, count(conn, "SELECT COUNT(*) FROM game_cards WHERE game_id = ? AND location = 'DECK'", gameId));
            assertEquals(0, count(conn, "SELECT COUNT(*) FROM game_cards WHERE game_id = ? AND location = 'DISCARD'", gameId));
            // 손패에는 반드시 주인이 있고, 덱에는 주인이 없다
            assertEquals(0, count(conn, "SELECT COUNT(*) FROM game_cards WHERE game_id = ? "
                    + "AND ((location = 'HAND') <> (owner_room_player_id IS NOT NULL))", gameId));
            // 덱 순서 번호는 겹치지 않는다
            assertEquals(44, count(conn, "SELECT COUNT(DISTINCT order_no) FROM game_cards WHERE game_id = ? AND location = 'DECK'", gameId));

            Map<Integer, Integer> handBySeat = new HashMap<>();
            List<Integer> seats = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT gp.seat_no, gp.hp, gp.shield, gp.alive, gp.god, gp.god_used, "
                    + "(SELECT COUNT(*) FROM game_cards c WHERE c.game_id = gp.game_id AND c.location = 'HAND' "
                    + " AND c.owner_room_player_id = gp.room_player_id) AS hand "
                    + "FROM game_players gp WHERE gp.game_id = ? ORDER BY gp.seat_no")) {
                ps.setLong(1, gameId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        seats.add(rs.getInt("seat_no"));
                        handBySeat.put(rs.getInt("seat_no"), rs.getInt("hand"));
                        assertEquals(60, rs.getInt("hp"));
                        assertEquals(0, rs.getInt("shield"));
                        assertTrue(rs.getBoolean("alive"));
                        assertNotNull(rs.getString("god"));
                        assertFalse(rs.getBoolean("god_used"));
                    }
                }
            }
            assertEquals(List.of(0, 1, 2, 3), seats);  // 빈 사람 자리는 없어지고 0..n-1로 재배정
            handBySeat.values().forEach(h -> assertEquals(5, h));
        }
    }

    @Test
    void startGameSetsGameAndRoomState() throws Exception {
        long roomId = readyRoom(2, 1, 50);
        long gameId = gameService.startGame(u1, roomId);
        assertEquals("PLAYING", roomService.getRoom(roomId).getStatus());
        GameStateView state = gameService.getState(u1, gameId);
        assertEquals("PLAYING", state.getStatus());
        assertEquals("TURN", state.getPhase());
        assertEquals(1, state.getDirection());
        assertEquals(1, state.getTurnNo());
        assertEquals(50, state.getStartHp());
        assertTrue(state.getCurrentSeat() >= 0 && state.getCurrentSeat() < 3);
        assertEquals(64 - 15, state.getDeckCount());
        assertEquals(gameId, gameService.findPlayingGameId(roomId));
    }

    @Test
    void godIsCopiedFromWaitingRoom() throws Exception {
        long roomId = readyRoom(2, 0, 50);
        long gameId = gameService.startGame(u1, roomId);
        GameStateView state = gameService.getState(u2, gameId);
        assertEquals(List.of("FIRE", "WATER"), state.getPlayers().stream().map(GameStateView.Player::getGod).toList());
    }

    @Test
    void stateShowsOnlyMyHand() throws Exception {
        long roomId = readyRoom(2, 1, 50);
        long gameId = gameService.startGame(u1, roomId);
        GameStateView mine = gameService.getState(u1, gameId);
        assertEquals(5, mine.getMyHand().size());
        mine.getPlayers().forEach(p -> assertEquals(5, p.getHandCount()));
        GameStateView other = gameService.getState(u2, gameId);
        // 두 사람의 손패 카드 인스턴스는 겹치지 않는다
        List<Long> a = mine.getMyHand().stream().map(GameStateView.HandCard::getGameCardId).toList();
        other.getMyHand().forEach(c -> assertFalse(a.contains(c.getGameCardId())));
        // 참가자가 아니면 볼 수 없다
        assertThrows(GameException.class, () -> gameService.getState(u3, gameId));
    }

    @Test
    void startGameRejectsNonHostMissingGodAndDoubleStart() throws Exception {
        long roomId = roomService.createRoom(u1, "거부", 2, 1, 50);
        roomService.joinRoom(u2, roomId);
        roomService.selectGod(u1, roomId, "FIRE");
        assertThrows(RoomException.class, () -> gameService.startGame(u1, roomId));  // 22 신 미선택
        roomService.selectGod(u2, roomId, "DARK");
        assertThrows(RoomException.class, () -> gameService.startGame(u2, roomId));  // 방장 아님
        gameService.startGame(u1, roomId);
        assertThrows(RoomException.class, () -> gameService.startGame(u1, roomId));  // 이미 진행 중
    }

    @Test
    void eightPlayersGetFortyCards() throws Exception {
        long roomId = readyRoom(2, 6, 50);
        long gameId = gameService.startGame(u1, roomId);
        GameStateView state = gameService.getState(u1, gameId);
        assertEquals(8, state.getPlayers().size());
        assertEquals(64 - 40, state.getDeckCount());
    }

    // ---------- 도우미 ----------

    private static int deckTotal(Connection conn) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement("SELECT SUM(copies) FROM deck_composition");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static int count(Connection conn, String sql, long gameId) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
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
