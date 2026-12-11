package com.cardbattle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cardbattle.dto.GameStateView;
import com.cardbattle.service.GameService.PlayCommand;
import com.cardbattle.support.TestDatabase;
import com.cardbattle.util.DBUtil;

/**
 * 8단계 완료 기준: 자기 턴 아님·손패에 없는 카드·잘못된 대상·자기 턴 막기 카드 단독 사용 거부,
 * 마법 카드 단독·잘못된 짝 거부, 막기 카드 보유 대상만 RESPONSE 진입, 관통 시 RESPONSE 생략,
 * 피해반사 반사 피해, 폭풍 다중 대상 응답 후 일괄 적용, state_version 증가, 응답에 상대 손패 미포함.
 * 시작 HP 50이라 카드 수치는 보정 없이 그대로다. 좌석: 11=0, 22=1, 33=2.
 */
class GamePlayTest {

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

    /** 사람 2명(또는 3명) 게임을 시작하고 0번 좌석 차례로 맞춘다. */
    private long startGame(int humans) throws Exception {
        long roomId = roomService.createRoom(u1, "플레이", humans, 0, 50);
        roomService.joinRoom(u2, roomId);
        roomService.selectGod(u1, roomId, "EARTH");
        roomService.selectGod(u2, roomId, "EARTH");
        if (humans == 3) {
            roomService.joinRoom(u3, roomId);
            roomService.selectGod(u3, roomId, "EARTH");
        }
        long gameId = gameService.startGame(u1, roomId);
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("UPDATE games SET current_seat = 0 WHERE game_id = ?")) {
            ps.setLong(1, gameId);
            ps.executeUpdate();
        }
        return gameId;
    }

    // ---------- 거부 ----------

    @Test
    void rejectsWhenNotMyTurn() throws Exception {
        long gameId = startGame(2);
        hand(gameId, 0, "단검");
        hand(gameId, 1, "단검");
        long card = cardIds(gameId, 1).get(0);
        assertThrows(GameException.class, () -> gameService.playCard(u2, gameId, play(card, 0)));
    }

    @Test
    void rejectsCardNotInMyHand() throws Exception {
        long gameId = startGame(2);
        hand(gameId, 0, "단검");
        hand(gameId, 1, "창");
        long othersCard = cardIds(gameId, 1).get(0);
        assertThrows(GameException.class, () -> gameService.playCard(u1, gameId, play(othersCard, 1)));
        assertThrows(GameException.class, () -> gameService.playCard(u1, gameId, play(999_999L, 1)));
    }

    @Test
    void rejectsInvalidTarget() throws Exception {
        long gameId = startGame(2);
        hand(gameId, 0, "단검");
        hand(gameId, 1, "붕대");
        long dagger = cardIds(gameId, 0).get(0);
        assertThrows(GameException.class, () -> gameService.playCard(u1, gameId, play(dagger, 0)));   // 자기 자신
        assertThrows(GameException.class, () -> gameService.playCard(u1, gameId, play(dagger, 5)));   // 없는 좌석
        assertThrows(GameException.class, () -> gameService.playCard(u1, gameId, play(dagger, null))); // 대상 없음
    }

    @Test
    void rejectsBlockCardOnMyTurn() throws Exception {
        long gameId = startGame(2);
        hand(gameId, 0, "방패", "단검");
        hand(gameId, 1, "붕대");
        long shield = cardIds(gameId, 0).get(0);
        assertThrows(GameException.class, () -> gameService.playCard(u1, gameId, play(shield, null)));
    }

    @Test
    void rejectsMagicAloneAndWrongPair() throws Exception {
        long gameId = startGame(2);
        hand(gameId, 0, "관통", "붕대");
        hand(gameId, 1, "붕대");
        List<Long> ids = cardIds(gameId, 0);
        long pierce = ids.get(0);
        long bandage = ids.get(1);
        // 마법 카드 단독
        assertThrows(GameException.class, () -> gameService.playCard(u1, gameId, play(pierce, 1)));
        // 관통은 공격 카드와만
        assertThrows(GameException.class, () -> gameService.playCard(u1, gameId,
                new PlayCommand(bandage, null, pierce, null, false, null)));
        assertEquals(1, version(gameId));  // 거부된 요청은 아무것도 바꾸지 않는다
    }

    @Test
    void rejectsNonParticipant() throws Exception {
        long gameId = startGame(2);
        hand(gameId, 0, "단검");
        long dagger = cardIds(gameId, 0).get(0);
        assertThrows(GameException.class, () -> gameService.playCard(u3, gameId, play(dagger, 1)));
        assertThrows(GameException.class, () -> gameService.respond(u3, gameId, false, null));
    }

    // ---------- 카드 내기 ----------

    @Test
    void attackWithoutBlockCardAppliesAtOnceAndPassesTurn() throws Exception {
        long gameId = startGame(2);
        hand(gameId, 0, "단검");
        hand(gameId, 1, "붕대");
        gameService.playCard(u1, gameId, play(cardIds(gameId, 0).get(0), 1));

        assertEquals(42, hp(gameId, 1));
        GameStateView s = gameService.getState(u1, gameId);
        assertEquals("TURN", s.getPhase());
        assertEquals(1, s.getCurrentSeat());
        assertEquals(2, s.getTurnNo());
        assertEquals(5, s.getMyHand().size());          // 낸 사람은 5장까지 드로우
        assertEquals(2, s.getStateVersion());
        assertTrue(s.getDeadlineRemainingMs() > 0);
        assertEquals("단검", s.getLastPlayed().cardName());
        assertEquals(List.of(1), s.getLastPlayed().targetSeats());
        assertFalse(s.getLogs().isEmpty());
    }

    @Test
    void healAndArmorApplyToSelf() throws Exception {
        long gameId = startGame(2);
        hand(gameId, 0, "쇠 갑옷");
        hand(gameId, 1, "붕대");
        gameService.playCard(u1, gameId, play(cardIds(gameId, 0).get(0), null));
        GameStateView s = gameService.getState(u1, gameId);
        assertEquals(5, s.getPlayers().get(0).getShield());
    }

    @Test
    void onlyTargetsWithBlockCardEnterResponse() throws Exception {
        long gameId = startGame(3);
        hand(gameId, 0, "단검");
        hand(gameId, 1, "방패");
        hand(gameId, 2, "방패");
        gameService.playCard(u1, gameId, play(cardIds(gameId, 0).get(0), 1));

        GameStateView attacker = gameService.getState(u1, gameId);
        assertEquals("RESPONSE", attacker.getPhase());
        assertEquals(0, attacker.getCurrentSeat());       // 방어 선택이 끝날 때까지 턴은 넘어가지 않는다
        assertEquals(List.of(1), responders(gameId));     // 단일 공격 대상만 (2번은 대상이 아님)
        assertTrue(gameService.getState(u2, gameId).isMyChoiceNeeded());
        assertFalse(gameService.getState(u3, gameId).isMyChoiceNeeded());
        assertEquals("단검", attacker.getPendingAttack().cardName());
        assertEquals(50, hp(gameId, 1));                  // 아직 피해 없음
        // 방어 선택 중에는 카드를 낼 수 없다
        hand(gameId, 0, "창");
        long spear = cardIds(gameId, 0).get(0);
        assertThrows(GameException.class, () -> gameService.playCard(u1, gameId, play(spear, 2)));
        // 대상이 아닌 사람은 고를 수 없다
        assertThrows(GameException.class, () -> gameService.respond(u3, gameId, true, null));

        gameService.respond(u2, gameId, false, null);     // 받기
        assertEquals(42, hp(gameId, 1));
        assertEquals("TURN", phase(gameId));
        assertEquals(0, responders(gameId).size());
    }

    @Test
    void blockCancelsDamage() throws Exception {
        long gameId = startGame(2);
        hand(gameId, 0, "장검");
        hand(gameId, 1, "방패", "붕대");
        gameService.playCard(u1, gameId, play(cardIds(gameId, 0).get(0), 1));
        gameService.respond(u2, gameId, true, null);
        assertEquals(50, hp(gameId, 1));
        assertEquals(1, cardIds(gameId, 1).size());   // 방패를 쓰고 붕대만 남음
        assertEquals(1, currentSeat(gameId));
    }

    @Test
    void pierceSkipsResponse() throws Exception {
        long gameId = startGame(2);
        hand(gameId, 0, "단검", "관통");
        hand(gameId, 1, "방패");
        List<Long> ids = cardIds(gameId, 0);
        gameService.playCard(u1, gameId, new PlayCommand(ids.get(0), 1, ids.get(1), null, false, null));
        assertEquals("TURN", phase(gameId));
        assertEquals(42, hp(gameId, 1));
    }

    @Test
    void reflectDamagesAttacker() throws Exception {
        long gameId = startGame(2);
        hand(gameId, 0, "장검");
        hand(gameId, 1, "방패", "피해반사");
        gameService.playCard(u1, gameId, play(cardIds(gameId, 0).get(0), 1));
        long reflect = cardIds(gameId, 1).get(1);
        gameService.respond(u2, gameId, true, reflect);
        assertEquals(50, hp(gameId, 1));
        assertEquals(38, hp(gameId, 0));   // 장검 12가 공격한 사람에게
    }

    @Test
    void stormWaitsForAllRespondersThenAppliesTogether() throws Exception {
        long gameId = startGame(3);
        hand(gameId, 0, "폭풍");
        hand(gameId, 1, "방패", "붕대");
        hand(gameId, 2, "강철 방패", "붕대");
        gameService.playCard(u1, gameId, play(cardIds(gameId, 0).get(0), null));
        assertEquals(List.of(1, 2), responders(gameId));
        long v1 = version(gameId);

        gameService.respond(u2, gameId, true, null);       // 1번 막기
        assertEquals("RESPONSE", phase(gameId));
        assertEquals(50, hp(gameId, 2));                   // 모두 고르기 전에는 적용하지 않는다
        assertEquals(v1 + 1, version(gameId));
        assertThrows(GameException.class, () -> gameService.respond(u2, gameId, false, null));  // 두 번 고를 수 없다

        gameService.respond(u3, gameId, false, null);      // 2번 받기
        assertEquals("TURN", phase(gameId));
        assertEquals(50, hp(gameId, 1));
        assertEquals(44, hp(gameId, 2));                   // 폭풍 6
        assertEquals(v1 + 2, version(gameId));
        assertEquals(1, currentSeat(gameId));
    }

    @Test
    void stateVersionUnchangedReturnsNothing() throws Exception {
        long gameId = startGame(2);
        long v = version(gameId);
        assertNull(gameService.getState(u1, gameId, v));
        hand(gameId, 0, "붕대");
        hand(gameId, 1, "붕대");
        gameService.playCard(u1, gameId, play(cardIds(gameId, 0).get(0), null));
        GameStateView s = gameService.getState(u1, gameId, v);
        assertEquals(v + 1, s.getStateVersion());
    }

    @Test
    void stateContainsOnlyMyHand() throws Exception {
        long gameId = startGame(3);
        hand(gameId, 0, "단검", "창");
        hand(gameId, 1, "방패", "붕대", "치유");
        hand(gameId, 2, "붕대");
        GameStateView s = gameService.getState(u2, gameId);
        assertEquals(cardIds(gameId, 1), s.getMyHand().stream().map(GameStateView.HandCard::getGameCardId).toList());
        assertEquals(List.of(2, 3, 1), s.getPlayers().stream().map(GameStateView.Player::getHandCount).toList());
    }

    @Test
    void noMainCardMeansDiscardOneAndPass() throws Exception {
        long gameId = startGame(2);
        hand(gameId, 0, "방패", "관통");
        hand(gameId, 1, "붕대");
        long shield = cardIds(gameId, 0).get(0);
        gameService.playCard(u1, gameId, play(shield, null));
        assertEquals(1, cardIds(gameId, 0).size());
        assertEquals(1, currentSeat(gameId));
    }

    // ---------- 도우미 ----------

    private static PlayCommand play(long cardId, Integer target) {
        return new PlayCommand(cardId, target, null, null, false, null);
    }

    /** 좌석의 손패를 지정한 카드들로 바꾼다 (기존 손패는 덱 맨 아래로). */
    private static void hand(long gameId, int seat, String... names) throws Exception {
        try (Connection conn = DBUtil.getConnection()) {
            long owner = roomPlayerId(conn, gameId, seat);
            try (PreparedStatement ps = conn.prepareStatement("UPDATE game_cards SET location = 'DECK', "
                    + "owner_room_player_id = NULL, order_no = 1000 + game_card_id WHERE game_id = ? AND owner_room_player_id = ?")) {
                ps.setLong(1, gameId);
                ps.setLong(2, owner);
                ps.executeUpdate();
            }
            for (int i = 0; i < names.length; i++) {
                long id;
                try (PreparedStatement ps = conn.prepareStatement("SELECT g.game_card_id FROM game_cards g "
                        + "JOIN cards c ON c.card_id = g.card_id WHERE g.game_id = ? AND c.name = ? AND g.location <> 'HAND' "
                        + "ORDER BY g.game_card_id LIMIT 1")) {
                    ps.setLong(1, gameId);
                    ps.setString(2, names[i]);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalStateException("남은 카드 없음: " + names[i]);
                        }
                        id = rs.getLong(1);
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement("UPDATE game_cards SET location = 'HAND', "
                        + "owner_room_player_id = ?, order_no = ? WHERE game_card_id = ?")) {
                    ps.setLong(1, owner);
                    ps.setInt(2, i);
                    ps.setLong(3, id);
                    ps.executeUpdate();
                }
            }
        }
    }

    /** 좌석의 손패 game_card_id (손패 순서) */
    private static List<Long> cardIds(long gameId, int seat) throws Exception {
        List<Long> ids = new ArrayList<>();
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT game_card_id FROM game_cards WHERE game_id = ? "
                     + "AND location = 'HAND' AND owner_room_player_id = ? ORDER BY order_no, game_card_id")) {
            ps.setLong(1, gameId);
            ps.setLong(2, roomPlayerId(conn, gameId, seat));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getLong(1));
                }
            }
        }
        return ids;
    }

    private static List<Integer> responders(long gameId) throws Exception {
        List<Integer> seats = new ArrayList<>();
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT seat_no FROM game_responses WHERE game_id = ? ORDER BY seat_no")) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    seats.add(rs.getInt(1));
                }
            }
        }
        return seats;
    }

    private static int hp(long gameId, int seat) throws Exception {
        return (int) scalar("SELECT hp FROM game_players WHERE game_id = ? AND seat_no = " + seat, gameId);
    }

    private static long version(long gameId) throws Exception {
        return scalar("SELECT state_version FROM games WHERE game_id = ?", gameId);
    }

    private static int currentSeat(long gameId) throws Exception {
        return (int) scalar("SELECT current_seat FROM games WHERE game_id = ?", gameId);
    }

    private static String phase(long gameId) throws Exception {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT phase FROM games WHERE game_id = ?")) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getString(1);
            }
        }
    }

    private static long roomPlayerId(Connection conn, long gameId, int seat) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT room_player_id FROM game_players WHERE game_id = ? AND seat_no = ?")) {
            ps.setLong(1, gameId);
            ps.setInt(2, seat);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static long scalar(String sql, long gameId) throws Exception {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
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
