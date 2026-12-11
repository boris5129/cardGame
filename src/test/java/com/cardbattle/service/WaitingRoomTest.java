package com.cardbattle.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cardbattle.dto.RoomPlayerVO;
import com.cardbattle.game.God;
import com.cardbattle.support.TestDatabase;
import com.cardbattle.util.DBUtil;

/** 4단계 완료 기준: 신 선택·변경, 신 미선택 시 시작 거부, 봇 추가·제거, 합계 8명 제한, 방장 외 시작 거부 */
class WaitingRoomTest {

    private final RoomService roomService = new RoomService();

    private static long u1;
    private static long u2;

    @BeforeAll
    static void setUp() throws Exception {
        DBUtil.setDataSource(TestDatabase.recreate());
        u1 = userId("11");
        u2 = userId("22");
    }

    @BeforeEach
    void clearRooms() throws Exception {
        // game_results는 games를, games는 rooms를 참조하므로 먼저 지운다 (game_players 등은 CASCADE)
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement results = conn.prepareStatement("DELETE FROM game_results");
             PreparedStatement games = conn.prepareStatement("DELETE FROM games");
             PreparedStatement rooms = conn.prepareStatement("DELETE FROM rooms")) {
            results.executeUpdate();
            games.executeUpdate();
            rooms.executeUpdate();
        }
    }

    // ---------- 신 선택 ----------

    @Test
    void playerCanSelectAndChangeGod() throws Exception {
        long roomId = roomService.createRoom(u1, "신", 2, 0, 50);
        roomService.selectGod(u1, roomId, "FIRE");
        assertEquals("FIRE", player(roomId, u1).getGod());
        roomService.selectGod(u1, roomId, "LIGHT");
        assertEquals("LIGHT", player(roomId, u1).getGod());
    }

    @Test
    void sameGodCanBeChosenByManyPlayers() throws Exception {
        long roomId = roomService.createRoom(u1, "같은 신", 2, 0, 50);
        roomService.joinRoom(u2, roomId);
        roomService.selectGod(u1, roomId, "DARK");
        assertDoesNotThrow(() -> roomService.selectGod(u2, roomId, "DARK"));
    }

    @Test
    void selectGodRejectsUnknownGodAndNonMember() throws Exception {
        long roomId = roomService.createRoom(u1, "잘못된 신", 2, 0, 50);
        assertThrows(RoomException.class, () -> roomService.selectGod(u1, roomId, "THUNDER"));
        assertThrows(RoomException.class, () -> roomService.selectGod(u1, roomId, null));
        assertThrows(RoomException.class, () -> roomService.selectGod(u2, roomId, "FIRE"));
    }

    @Test
    void botsGetRandomGodWhenSeated() throws Exception {
        long roomId = roomService.createRoom(u1, "봇 신", 1, 3, 50);
        roomService.addBot(u1, roomId);
        List<RoomPlayerVO> bots = roomService.getPlayers(roomId).stream().filter(RoomPlayerVO::isBot).toList();
        assertEquals(4, bots.size());
        for (RoomPlayerVO bot : bots) {
            assertNotNull(bot.getGod());
            God.valueOf(bot.getGod());
        }
    }

    // ---------- 봇 추가·제거 ----------

    @Test
    void hostAddsBotUpToEightPlayers() throws Exception {
        long roomId = roomService.createRoom(u1, "봇 추가", 2, 5, 50);  // 전체 7
        roomService.addBot(u1, roomId);
        assertEquals(8, roomService.getRoom(roomId).getMaxPlayers());
        assertEquals(6, roomService.getRoom(roomId).getBotCount());
        List<RoomPlayerVO> players = roomService.getPlayers(roomId);
        assertEquals(7, players.size());  // 사람 1 + 봇 6
        assertEquals(players.size(), players.stream().map(RoomPlayerVO::getSeatNo).distinct().count());
        assertTrue(players.stream().allMatch(p -> p.getSeatNo() < 8));
        assertThrows(RoomException.class, () -> roomService.addBot(u1, roomId));  // 9명은 거부
    }

    @Test
    void addedBotGetsNextUnusedName() throws Exception {
        long roomId = roomService.createRoom(u1, "이름", 1, 2, 50);
        roomService.removeBot(u1, roomId);  // 봇2 제거
        roomService.addBot(u1, roomId);
        roomService.addBot(u1, roomId);
        assertEquals(List.of("봇1", "봇2", "봇3"), roomService.getPlayers(roomId).stream()
                .filter(RoomPlayerVO::isBot).map(RoomPlayerVO::getNickname).sorted().toList());
    }

    @Test
    void hostRemovesBotButKeepsAtLeastTwoPlayers() throws Exception {
        long roomId = roomService.createRoom(u1, "봇 제거", 1, 2, 50);  // 전체 3
        roomService.removeBot(u1, roomId);
        assertEquals(2, roomService.getRoom(roomId).getMaxPlayers());
        assertEquals(1, roomService.getRoom(roomId).getBotCount());
        assertEquals(2, roomService.getPlayers(roomId).size());
        assertThrows(RoomException.class, () -> roomService.removeBot(u1, roomId));  // 전체 1명은 거부
    }

    @Test
    void removeBotRejectsWhenNoBot() throws Exception {
        long roomId = roomService.createRoom(u1, "봇 없음", 3, 0, 50);
        assertThrows(RoomException.class, () -> roomService.removeBot(u1, roomId));
    }

    @Test
    void onlyHostCanChangeBotsAndStartHp() throws Exception {
        long roomId = roomService.createRoom(u1, "방장만", 2, 1, 50);
        roomService.joinRoom(u2, roomId);
        assertThrows(RoomException.class, () -> roomService.addBot(u2, roomId));
        assertThrows(RoomException.class, () -> roomService.removeBot(u2, roomId));
        assertThrows(RoomException.class, () -> roomService.updateStartHp(u2, roomId, 70));
    }

    @Test
    void hostChangesStartHpWithinRange() throws Exception {
        long roomId = roomService.createRoom(u1, "HP", 2, 0, 50);
        roomService.updateStartHp(u1, roomId, 99);
        assertEquals(99, roomService.getRoom(roomId).getStartHp());
        assertThrows(RoomException.class, () -> roomService.updateStartHp(u1, roomId, 19));
        assertThrows(RoomException.class, () -> roomService.updateStartHp(u1, roomId, 100));
    }

    // ---------- 시작 조건 ----------

    @Test
    void startRejectedWhenSomeoneHasNoGod() throws Exception {
        long roomId = roomService.createRoom(u1, "신 미선택", 2, 1, 50);
        roomService.joinRoom(u2, roomId);
        roomService.selectGod(u1, roomId, "FIRE");
        assertThrows(RoomException.class, () -> roomService.checkStart(u1, roomId));
        roomService.selectGod(u2, roomId, "WATER");
        assertDoesNotThrow(() -> roomService.checkStart(u1, roomId));
    }

    @Test
    void startRejectedForNonHost() throws Exception {
        long roomId = roomService.createRoom(u1, "방장 시작", 2, 0, 50);
        roomService.joinRoom(u2, roomId);
        roomService.selectGod(u1, roomId, "FIRE");
        roomService.selectGod(u2, roomId, "WIND");
        assertThrows(RoomException.class, () -> roomService.checkStart(u2, roomId));
        assertDoesNotThrow(() -> roomService.checkStart(u1, roomId));
    }

    @Test
    void startRejectedWhenOnlyOnePlayerIsPresent() throws Exception {
        long roomId = roomService.createRoom(u1, "혼자", 2, 0, 50);  // 사람 자리 2, 실제 1명
        roomService.selectGod(u1, roomId, "EARTH");
        assertThrows(RoomException.class, () -> roomService.checkStart(u1, roomId));
    }

    @Test
    void startAllowedWithEmptyHumanSeatsWhenTwoOrMorePresent() throws Exception {
        long roomId = roomService.createRoom(u1, "빈 자리", 4, 1, 50);  // 사람 1 + 봇 1 = 2명
        roomService.selectGod(u1, roomId, "EARTH");
        assertDoesNotThrow(() -> roomService.checkStart(u1, roomId));
    }

    // ---------- 도우미 ----------

    private RoomPlayerVO player(long roomId, long userId) throws Exception {
        return roomService.getPlayers(roomId).stream()
                .filter(p -> Long.valueOf(userId).equals(p.getUserId())).findFirst().orElseThrow();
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
