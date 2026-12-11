package com.cardbattle.service;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import com.cardbattle.dao.RoomDAO;
import com.cardbattle.dao.RoomPlayerDAO;
import com.cardbattle.dao.UserDAO;
import com.cardbattle.dto.RoomPlayerVO;
import com.cardbattle.dto.RoomVO;
import com.cardbattle.dto.UserVO;
import com.cardbattle.game.GameConfig;
import com.cardbattle.game.God;
import com.cardbattle.util.DBUtil;

/**
 * 방 생성·입장·퇴장과 방장 위임 (CLAUDE.md 5.1).
 * 좌석: 방장은 0번, 봇은 마지막 좌석부터 채우고, 사람은 비어 있는 가장 작은 번호에 앉는다.
 * 대기실(4단계): 신 선택, 방장의 봇 추가·제거와 시작 HP 변경, 시작 조건 검사.
 * 봇 추가·제거는 사람 자리 수를 그대로 두고 전체 인원을 함께 늘리고 줄인다 (5.1).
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

    // ---------- 대기실 (4단계) ----------

    /** 내 신을 고르거나 바꾼다. 같은 신을 여럿이 골라도 된다. */
    public void selectGod(long userId, long roomId, String god) throws RoomException, SQLException {
        God parsed = God.parse(god);
        if (parsed == null) {
            throw new RoomException("신을 올바르게 골라 주세요.");
        }
        inTransaction(conn -> {
            RoomVO room = lockWaitingRoom(conn, roomId);
            requireMember(conn, room, userId);
            roomPlayerDAO.updateGod(conn, roomId, userId, parsed.name());
        });
    }

    /** 방장이 봇을 1명 추가한다. 봇 수 +1, 전체 인원 +1 (최대 8명). */
    public void addBot(long userId, long roomId) throws RoomException, SQLException {
        inTransaction(conn -> {
            RoomVO room = lockWaitingRoom(conn, roomId);
            requireHost(room, userId);
            int maxPlayers = room.getMaxPlayers() + 1;
            int botCount = room.getBotCount() + 1;
            if (maxPlayers > GameConfig.MAX_PLAYERS || botCount > GameConfig.MAX_BOTS) {
                throw new RoomException("전체 인원은 " + GameConfig.MAX_PLAYERS + "명을 넘을 수 없습니다.");
            }
            List<RoomPlayerVO> players = roomPlayerDAO.findByRoom(conn, roomId);
            roomDAO.updateBotCount(conn, roomId, botCount, maxPlayers);
            roomPlayerDAO.insert(conn, bot(roomId, nextBotNumber(players), firstEmptySeat(players, maxPlayers)));
        });
    }

    /** 방장이 가장 나중 번호의 봇을 1명 뺀다. 봇 수 -1, 전체 인원 -1 (최소 2명). */
    public void removeBot(long userId, long roomId) throws RoomException, SQLException {
        inTransaction(conn -> {
            RoomVO room = lockWaitingRoom(conn, roomId);
            requireHost(room, userId);
            List<RoomPlayerVO> players = roomPlayerDAO.findByRoom(conn, roomId);
            RoomPlayerVO lastBot = players.stream().filter(RoomPlayerVO::isBot)
                    .max((a, b) -> Integer.compare(botNumber(a), botNumber(b))).orElse(null);
            if (lastBot == null) {
                throw new RoomException("뺄 컴퓨터가 없습니다.");
            }
            int maxPlayers = room.getMaxPlayers() - 1;
            if (maxPlayers < GameConfig.MIN_PLAYERS) {
                throw new RoomException("전체 인원은 " + GameConfig.MIN_PLAYERS + "명 이상이어야 합니다.");
            }
            roomPlayerDAO.deleteById(conn, lastBot.getRoomPlayerId());
            roomDAO.updateBotCount(conn, roomId, room.getBotCount() - 1, maxPlayers);
        });
    }

    /** 방장이 시작 HP를 바꾼다 (20~99). */
    public void updateStartHp(long userId, long roomId, int startHp) throws RoomException, SQLException {
        validateStartHp(startHp);
        inTransaction(conn -> {
            RoomVO room = lockWaitingRoom(conn, roomId);
            requireHost(room, userId);
            roomDAO.updateStartHp(conn, roomId, startHp);
        });
    }

    /**
     * 게임을 시작할 수 있는지 검사한다: 방장만, 대기 중, 실제 인원 2명 이상, 전원 신 선택.
     * 빈 사람 자리는 시작할 때 없어진다 (5.1). 게임 생성은 5단계에서 이 검사 뒤에 붙인다.
     */
    public void checkStart(long userId, long roomId) throws RoomException, SQLException {
        try (Connection conn = DBUtil.getConnection()) {
            RoomVO room = roomDAO.findById(conn, roomId);
            if (room == null) {
                throw new RoomException("방이 없습니다.");
            }
            validateStartable(room, roomPlayerDAO.findByRoom(conn, roomId), userId);
        }
    }

    /** 시작 조건 검사 본체. GameService가 방을 잠근 트랜잭션 안에서도 같은 검사를 쓴다. */
    void validateStartable(RoomVO room, List<RoomPlayerVO> players, long userId) throws RoomException {
        requireHost(room, userId);
        if (!WAITING.equals(room.getStatus())) {
            throw new RoomException("이미 게임이 진행 중입니다.");
        }
        if (players.size() < GameConfig.MIN_PLAYERS) {
            throw new RoomException("사람과 컴퓨터를 합쳐 " + GameConfig.MIN_PLAYERS + "명 이상이어야 시작할 수 있습니다.");
        }
        List<String> noGod = players.stream().filter(p -> p.getGod() == null).map(RoomPlayerVO::getNickname).toList();
        if (!noGod.isEmpty()) {
            throw new RoomException("아직 신을 고르지 않은 사람이 있습니다: " + String.join(", ", noGod));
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

    /** 트랜잭션 안에서 실행할 작업 */
    private interface TxWork {
        void run(Connection conn) throws RoomException, SQLException;
    }

    private void inTransaction(TxWork work) throws RoomException, SQLException {
        Connection conn = DBUtil.getConnection();
        try {
            conn.setAutoCommit(false);
            work.run(conn);
            conn.commit();
        } catch (RoomException | SQLException | RuntimeException e) {
            DBUtil.rollbackQuietly(conn);
            throw e;
        } finally {
            close(conn);
        }
    }

    /** 대기 중인 방을 잠그고 읽는다. 없거나 게임 중이면 거부한다. */
    private RoomVO lockWaitingRoom(Connection conn, long roomId) throws RoomException, SQLException {
        RoomVO room = roomDAO.findByIdForUpdate(conn, roomId);
        if (room == null) {
            throw new RoomException("방이 없습니다.");
        }
        if (!WAITING.equals(room.getStatus())) {
            throw new RoomException("게임이 진행 중이라 바꿀 수 없습니다.");
        }
        return room;
    }

    private void requireHost(RoomVO room, long userId) throws RoomException {
        if (room.getHostUserId() != userId) {
            throw new RoomException("방장만 할 수 있습니다.");
        }
    }

    private void requireMember(Connection conn, RoomVO room, long userId) throws RoomException, SQLException {
        boolean member = roomPlayerDAO.findByRoom(conn, room.getRoomId()).stream()
                .anyMatch(p -> Long.valueOf(userId).equals(p.getUserId()));
        if (!member) {
            throw new RoomException("이 방의 참가자가 아닙니다.");
        }
    }

    /** 봇 닉네임(봇N)의 번호. 형식이 다르면 0. */
    private static int botNumber(RoomPlayerVO p) {
        try {
            return Integer.parseInt(p.getNickname().substring(GameConfig.BOT_NICKNAME_PREFIX.length()));
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** 아직 쓰지 않은 가장 작은 봇 번호 */
    private static int nextBotNumber(List<RoomPlayerVO> players) {
        Set<Integer> used = new HashSet<>();
        for (RoomPlayerVO p : players) {
            if (p.isBot()) {
                used.add(botNumber(p));
            }
        }
        int n = 1;
        while (used.contains(n)) {
            n++;
        }
        return n;
    }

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
        // 컴퓨터의 신은 자리에 들어갈 때 무작위로 정한다 (5.2)
        God[] gods = God.values();
        p.setGod(gods[ThreadLocalRandom.current().nextInt(gods.length)].name());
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
