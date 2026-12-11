package com.cardbattle.service;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.cardbattle.dao.RoomDAO;
import com.cardbattle.dao.RoomPlayerDAO;
import com.cardbattle.dao.UserDAO;
import com.cardbattle.dto.RoomPlayerVO;
import com.cardbattle.dto.RoomVO;
import com.cardbattle.dto.UserVO;
import com.cardbattle.game.GameConfig;
import com.cardbattle.util.DBUtil;

/**
 * 방 생성·입장·퇴장과 방장 위임 (CLAUDE.md 5.1).
 * 좌석: 방장은 0번, 봇은 마지막 좌석부터 채우고, 사람은 비어 있는 가장 작은 번호에 앉는다.
 * 봇 추가·제거와 신 선택은 4단계(대기실)에서 추가한다.
 */
public class RoomService {

    private static final String WAITING = "WAITING";
    private static final String PLAYING = "PLAYING";

    private final RoomDAO roomDAO = new RoomDAO();
    private final RoomPlayerDAO roomPlayerDAO = new RoomPlayerDAO();
    private final UserDAO userDAO = new UserDAO();

    /** 방을 만들고 방장과 봇을 자리에 앉힌다. 새 room_id를 돌려준다. */
    public long createRoom(long userId, String title, int humanCount, int botCount, int startHp)
            throws RoomException, SQLException {
        String cleanTitle = validateTitle(title);
        validateCounts(humanCount, botCount);
        validateStartHp(startHp);

        Connection conn = DBUtil.getConnection();
        try {
            conn.setAutoCommit(false);
            UserVO user = requireUser(conn, userId);
            if (roomPlayerDAO.findActiveRoomIdOfUser(conn, userId) != null) {
                throw new RoomException("이미 다른 방에 들어가 있습니다. 그 방에서 나온 뒤 만들어 주세요.");
            }
            int maxPlayers = humanCount + botCount;
            RoomVO room = new RoomVO();
            room.setTitle(cleanTitle);
            room.setHostUserId(userId);
            room.setMaxPlayers(maxPlayers);
            room.setBotCount(botCount);
            room.setStartHp(startHp);
            long roomId = roomDAO.insert(conn, room);

            roomPlayerDAO.insert(conn, human(roomId, user, 0));
            for (int i = 1; i <= botCount; i++) {
                // 봇은 뒤쪽 좌석부터: 봇1이 (max - botCount)번, 마지막 봇이 (max - 1)번
                roomPlayerDAO.insert(conn, bot(roomId, i, maxPlayers - botCount + i - 1));
            }
            conn.commit();
            return roomId;
        } catch (RoomException | SQLException | RuntimeException e) {
            DBUtil.rollbackQuietly(conn);
            throw e;
        } finally {
            close(conn);
        }
    }

    /** 방에 들어간다. 같은 방에 이미 있으면 아무것도 바꾸지 않는다. */
    public void joinRoom(long userId, long roomId) throws RoomException, SQLException {
        Connection conn = DBUtil.getConnection();
        try {
            conn.setAutoCommit(false);
            // 같은 방 동시 입장 시 좌석·정원 검사가 겹치지 않도록 방 행을 잠근다
            RoomVO room = roomDAO.findByIdForUpdate(conn, roomId);
            if (room == null) {
                throw new RoomException("방이 없습니다.");
            }
            UserVO user = requireUser(conn, userId);
            Long activeRoomId = roomPlayerDAO.findActiveRoomIdOfUser(conn, userId);
            if (activeRoomId != null && activeRoomId == roomId) {
                conn.commit();
                return;
            }
            if (activeRoomId != null) {
                throw new RoomException("이미 다른 방에 들어가 있습니다. 그 방에서 나온 뒤 입장해 주세요.");
            }
            if (!WAITING.equals(room.getStatus())) {
                throw new RoomException("게임이 진행 중인 방에는 들어갈 수 없습니다.");
            }
            List<RoomPlayerVO> players = roomPlayerDAO.findByRoom(conn, roomId);
            long humans = players.stream().filter(p -> !p.isBot()).count();
            int humanSeats = room.getMaxPlayers() - room.getBotCount();
            if (humans >= humanSeats) {
                throw new RoomException("사람 자리가 모두 찼습니다.");
            }
            int seat = firstEmptySeat(players, room.getMaxPlayers());
            if (seat < 0) {
                throw new RoomException("빈 자리가 없습니다.");
            }
            roomPlayerDAO.insert(conn, human(roomId, user, seat));
            conn.commit();
        } catch (RoomException | SQLException | RuntimeException e) {
            DBUtil.rollbackQuietly(conn);
            throw e;
        } finally {
            close(conn);
        }
    }

    /**
     * 대기실에서 나간다. 방장이 나가면 가장 먼저 들어온 사람에게 위임하고, 사람이 없으면 방을 지운다.
     * 게임 중 이탈은 12단계(5.9 이탈 규칙)에서 처리한다.
     */
    public void leaveRoom(long userId, long roomId) throws RoomException, SQLException {
        Connection conn = DBUtil.getConnection();
        try {
            conn.setAutoCommit(false);
            RoomVO room = roomDAO.findByIdForUpdate(conn, roomId);
            if (room == null) {
                throw new RoomException("방이 없습니다.");
            }
            List<RoomPlayerVO> players = roomPlayerDAO.findByRoom(conn, roomId);
            boolean member = players.stream().anyMatch(p -> Long.valueOf(userId).equals(p.getUserId()));
            if (!member) {
                throw new RoomException("이 방의 참가자가 아닙니다.");
            }
            if (PLAYING.equals(room.getStatus())) {
                throw new RoomException("게임 중에는 대기실 나가기를 할 수 없습니다.");
            }
            roomPlayerDAO.deleteUser(conn, roomId, userId);

            // 남은 사람 중 가장 먼저 들어온 사람 (입장 시각이 같으면 먼저 생긴 행)
            RoomPlayerVO nextHost = players.stream()
                    .filter(p -> !p.isBot() && !Long.valueOf(userId).equals(p.getUserId()))
                    .min((a, b) -> {
                        int byTime = a.getJoinedAt().compareTo(b.getJoinedAt());
                        return byTime != 0 ? byTime : Long.compare(a.getRoomPlayerId(), b.getRoomPlayerId());
                    })
                    .orElse(null);
            if (nextHost == null) {
                roomDAO.delete(conn, roomId);
            } else if (room.getHostUserId() == userId) {
                roomDAO.updateHost(conn, roomId, nextHost.getUserId());
            }
            conn.commit();
        } catch (RoomException | SQLException | RuntimeException e) {
            DBUtil.rollbackQuietly(conn);
            throw e;
        } finally {
            close(conn);
        }
    }

    /** 로비 방 목록: 대기·진행 중 방만 (끝난 방은 대기로 돌아가므로 FINISHED는 보이지 않는다) */
    public List<RoomVO> listRooms() throws SQLException {
        try (Connection conn = DBUtil.getConnection()) {
            return roomDAO.findByStatuses(conn, WAITING, PLAYING);
        }
    }

    public RoomVO getRoom(long roomId) throws SQLException {
        try (Connection conn = DBUtil.getConnection()) {
            return roomDAO.findById(conn, roomId);
        }
    }

    public List<RoomPlayerVO> getPlayers(long roomId) throws SQLException {
        try (Connection conn = DBUtil.getConnection()) {
            return roomPlayerDAO.findByRoom(conn, roomId);
        }
    }

    /** 내가 들어가 있는 대기·진행 중 방. 없으면 null. */
    public Long findMyRoomId(long userId) throws SQLException {
        try (Connection conn = DBUtil.getConnection()) {
            return roomPlayerDAO.findActiveRoomIdOfUser(conn, userId);
        }
    }

    /** 로비에 표시할 내 전적 (세션 값은 오래될 수 있어 DB에서 다시 읽는다) */
    public UserVO getMyRecord(long userId) throws SQLException {
        try (Connection conn = DBUtil.getConnection()) {
            UserVO user = userDAO.findById(conn, userId);
            if (user != null) {
                user.setPasswordHash(null);
            }
            return user;
        }
    }

    // ---------- 검증 ----------

    private String validateTitle(String title) throws RoomException {
        String t = title == null ? "" : title.trim();
        if (t.isEmpty()) {
            throw new RoomException("방 제목을 입력해 주세요.");
        }
        if (t.length() > GameConfig.ROOM_TITLE_MAX) {
            throw new RoomException("방 제목은 " + GameConfig.ROOM_TITLE_MAX + "자 이하로 입력해 주세요.");
        }
        return t;
    }

    private void validateCounts(int humanCount, int botCount) throws RoomException {
        if (humanCount < GameConfig.MIN_HUMANS) {
            throw new RoomException("사람은 방장 포함 " + GameConfig.MIN_HUMANS + "명 이상이어야 합니다.");
        }
        if (botCount < GameConfig.MIN_BOTS || botCount > GameConfig.MAX_BOTS) {
            throw new RoomException("컴퓨터 수는 " + GameConfig.MIN_BOTS + "~" + GameConfig.MAX_BOTS + "명입니다.");
        }
        int total = humanCount + botCount;
        if (total < GameConfig.MIN_PLAYERS || total > GameConfig.MAX_PLAYERS) {
            throw new RoomException("사람 수와 컴퓨터 수의 합은 "
                    + GameConfig.MIN_PLAYERS + "~" + GameConfig.MAX_PLAYERS + "명입니다.");
        }
    }

    private void validateStartHp(int startHp) throws RoomException {
        if (startHp < GameConfig.START_HP_MIN || startHp > GameConfig.START_HP_MAX) {
            throw new RoomException("시작 HP는 " + GameConfig.START_HP_MIN + "~" + GameConfig.START_HP_MAX + "입니다.");
        }
    }

    // ---------- 도우미 ----------

    private UserVO requireUser(Connection conn, long userId) throws SQLException, RoomException {
        UserVO user = userDAO.findById(conn, userId);
        if (user == null) {
            throw new RoomException("회원 정보를 찾을 수 없습니다.");
        }
        return user;
    }

    private static int firstEmptySeat(List<RoomPlayerVO> players, int maxPlayers) {
        Set<Integer> taken = new HashSet<>();
        for (RoomPlayerVO p : players) {
            taken.add(p.getSeatNo());
        }
        for (int seat = 0; seat < maxPlayers; seat++) {
            if (!taken.contains(seat)) {
                return seat;
            }
        }
        return -1;
    }

    private static RoomPlayerVO human(long roomId, UserVO user, int seat) {
        RoomPlayerVO p = new RoomPlayerVO();
        p.setRoomId(roomId);
        p.setUserId(user.getUserId());
        p.setBot(false);
        p.setSeatNo(seat);
        p.setNickname(user.getNickname());
        return p;
    }

    private static RoomPlayerVO bot(long roomId, int number, int seat) {
        RoomPlayerVO p = new RoomPlayerVO();
        p.setRoomId(roomId);
        p.setUserId(null);
        p.setBot(true);
        p.setSeatNo(seat);
        p.setNickname(GameConfig.BOT_NICKNAME_PREFIX + number);
        return p;
    }

    private static void close(Connection conn) {
        try {
            conn.setAutoCommit(true);
            conn.close();
        } catch (SQLException ignored) {
            // 커넥션 반납 실패는 원래 결과에 영향을 주지 않는다
        }
    }
}
