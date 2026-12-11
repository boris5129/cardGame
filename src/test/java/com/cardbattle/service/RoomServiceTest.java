package com.cardbattle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import com.cardbattle.dto.RoomVO;
import com.cardbattle.support.TestDatabase;
import com.cardbattle.util.DBUtil;

/** 3단계 완료 기준: 방 생성 인원·HP 검증, 입장, 정원 초과 거부, 방장 퇴장 시 위임 (CLAUDE.md 5.1) */
class RoomServiceTest {

    private final RoomService roomService = new RoomService();

    // 테스트 계정 11~88의 user_id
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

    // ---------- 방 만들기 ----------

    @Test
    void createRoomPutsHostAndBotsIntoSeats() throws Exception {
        long roomId = roomService.createRoom(u1, "첫 방", 2, 3, 50);
        RoomVO room = roomService.getRoom(roomId);
        assertEquals("첫 방", room.getTitle());
        assertEquals(u1, room.getHostUserId());
        assertEquals(5, room.getMaxPlayers());
        assertEquals(3, room.getBotCount());
        assertEquals(50, room.getStartHp());
        assertEquals("WAITING", room.getStatus());

        List<RoomPlayerVO> players = roomService.getPlayers(roomId);
        assertEquals(4, players.size());
        assertEquals(u1, players.get(0).getUserId());
        assertEquals("테스트1", players.get(0).getNickname());
        assertEquals(0, players.get(0).getSeatNo());
        assertEquals(List.of("봇1", "봇2", "봇3"),
                players.stream().filter(RoomPlayerVO::isBot).map(RoomPlayerVO::getNickname).toList());
        assertTrue(players.stream().filter(RoomPlayerVO::isBot).allMatch(p -> p.getUserId() == null));
    }

    @Test
    void createRoomAcceptsBoundaryValues() throws Exception {
        roomService.createRoom(u1, "최소", 1, 1, 20);
        roomService.createRoom(u2, "최대", 1, 7, 99);
        roomService.createRoom(u3, "사람만", 8, 0, 50);
        assertEquals(3, roomService.listRooms().size());
    }

    @Test
    void createRoomRejectsWrongPlayerCounts() {
        assertThrows(RoomException.class, () -> roomService.createRoom(u1, "혼자", 1, 0, 50));  // 합계 1
        assertThrows(RoomException.class, () -> roomService.createRoom(u1, "초과", 2, 7, 50));  // 합계 9
        assertThrows(RoomException.class, () -> roomService.createRoom(u1, "사람0", 0, 2, 50)); // 사람 0
        assertThrows(RoomException.class, () -> roomService.createRoom(u1, "봇음수", 3, -1, 50));
    }

    @Test
    void createRoomRejectsStartHpOutOfRange() {
        assertThrows(RoomException.class, () -> roomService.createRoom(u1, "HP19", 2, 0, 19));
        assertThrows(RoomException.class, () -> roomService.createRoom(u1, "HP100", 2, 0, 100));
    }

    @Test
    void createRoomRejectsBlankOrLongTitle() {
        assertThrows(RoomException.class, () -> roomService.createRoom(u1, "  ", 2, 0, 50));
        assertThrows(RoomException.class, () -> roomService.createRoom(u1, "가".repeat(51), 2, 0, 50));
    }

    // ---------- 입장 ----------

    @Test
    void joinRoomTakesEmptySeat() throws Exception {
        long roomId = roomService.createRoom(u1, "입장", 3, 1, 50);
        roomService.joinRoom(u2, roomId);
        List<RoomPlayerVO> players = roomService.getPlayers(roomId);
        assertEquals(3, players.size());
        RoomPlayerVO joined = players.stream().filter(p -> Long.valueOf(u2).equals(p.getUserId())).findFirst().orElseThrow();
        assertEquals("테스트2", joined.getNickname());
        assertTrue(joined.getSeatNo() >= 0 && joined.getSeatNo() < 4);
        assertEquals(players.size(), players.stream().map(RoomPlayerVO::getSeatNo).distinct().count());
    }

    @Test
    void joinRoomRejectsWhenHumanSeatsAreFull() throws Exception {
        long roomId = roomService.createRoom(u1, "2인", 2, 2, 50);  // 사람 자리 2
        roomService.joinRoom(u2, roomId);
        assertThrows(RoomException.class, () -> roomService.joinRoom(u3, roomId));
    }

    @Test
    void joinRoomRejectsPlayingRoom() throws Exception {
        long roomId = roomService.createRoom(u1, "진행 중", 3, 0, 50);
        setStatus(roomId, "PLAYING");
        assertThrows(RoomException.class, () -> roomService.joinRoom(u2, roomId));
    }

    @Test
    void joinRoomRejectsMissingRoom() {
        assertThrows(RoomException.class, () -> roomService.joinRoom(u2, 999_999L));
    }

    @Test
    void sameUserCannotBeInTwoRooms() throws Exception {
        long a = roomService.createRoom(u1, "A", 3, 0, 50);
        long b = roomService.createRoom(u2, "B", 3, 0, 50);
        assertThrows(RoomException.class, () -> roomService.joinRoom(u1, b));
        assertThrows(RoomException.class, () -> roomService.createRoom(u1, "C", 3, 0, 50));
        // 같은 방에 다시 들어오면 자리를 그대로 둔다
        roomService.joinRoom(u1, a);
        assertEquals(1, roomService.getPlayers(a).size());
    }

    // ---------- 퇴장과 방장 위임 ----------

    @Test
    void leaveRoomRemovesPlayer() throws Exception {
        long roomId = roomService.createRoom(u1, "퇴장", 3, 0, 50);
        roomService.joinRoom(u2, roomId);
        roomService.leaveRoom(u2, roomId);
        assertEquals(1, roomService.getPlayers(roomId).size());
        assertEquals(u1, roomService.getRoom(roomId).getHostUserId());
    }

    @Test
    void hostLeavingDelegatesToEarliestJoinedHuman() throws Exception {
        long roomId = roomService.createRoom(u1, "위임", 3, 2, 50);
        roomService.joinRoom(u2, roomId);
        roomService.joinRoom(u3, roomId);
        roomService.leaveRoom(u1, roomId);
        assertEquals(u2, roomService.getRoom(roomId).getHostUserId());
        assertEquals(4, roomService.getPlayers(roomId).size());  // 사람 2 + 봇 2
    }

    @Test
    void lastHumanLeavingDeletesRoomWithBots() throws Exception {
        long roomId = roomService.createRoom(u1, "삭제", 2, 3, 50);
        roomService.leaveRoom(u1, roomId);
        assertNull(roomService.getRoom(roomId));
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM room_players WHERE room_id = ?")) {
            ps.setLong(1, roomId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                assertEquals(0, rs.getInt(1));
            }
        }
    }

    @Test
    void leaveRoomRejectsNonMember() throws Exception {
        long roomId = roomService.createRoom(u1, "남의 방", 3, 0, 50);
        assertThrows(RoomException.class, () -> roomService.leaveRoom(u2, roomId));
    }

    // ---------- 목록 ----------

    @Test
    void listRoomsShowsPlayerCountAndHidesFinished() throws Exception {
        long a = roomService.createRoom(u1, "목록A", 3, 2, 50);
        roomService.joinRoom(u2, a);
        long b = roomService.createRoom(u3, "목록B", 2, 0, 50);
        setStatus(b, "FINISHED");
        List<RoomVO> rooms = roomService.listRooms();
        assertEquals(1, rooms.size());
        assertEquals("목록A", rooms.get(0).getTitle());
        assertEquals(4, rooms.get(0).getPlayerCount());
        assertEquals(5, rooms.get(0).getMaxPlayers());
    }

    // ---------- 도우미 ----------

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

    private static void setStatus(long roomId, String status) throws Exception {
        try (Connection conn = DBUtil.getConnection();
             PreparedStatement ps = conn.prepareStatement("UPDATE rooms SET status = ? WHERE room_id = ?")) {
            ps.setString(1, status);
            ps.setLong(2, roomId);
            ps.executeUpdate();
        }
    }
}
