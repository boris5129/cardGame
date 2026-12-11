package com.cardbattle.service;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.cardbattle.dao.CardDAO;
import com.cardbattle.dao.GameCardDAO;
import com.cardbattle.dao.GameDAO;
import com.cardbattle.dao.GameLogDAO;
import com.cardbattle.dao.GamePlayerDAO;
import com.cardbattle.dao.RoomDAO;
import com.cardbattle.dao.RoomPlayerDAO;
import com.cardbattle.dto.GameCardVO;
import com.cardbattle.dto.GamePlayerVO;
import com.cardbattle.dto.GameStateView;
import com.cardbattle.dto.GameVO;
import com.cardbattle.dto.RoomPlayerVO;
import com.cardbattle.dto.RoomVO;
import com.cardbattle.game.DeckBuilder;
import com.cardbattle.game.GameConfig;
import com.cardbattle.util.DBUtil;

/**
 * 게임 시작과 상태 조회 (5단계). 카드 제출·방어 선택·타임아웃은 이후 단계에서 추가한다.
 * 여러 테이블을 바꾸는 작업은 하나의 트랜잭션으로 묶고, 방 행 잠금으로 중복 시작을 막는다.
 */
public class GameService {

    private static final Random RANDOM = new SecureRandom();

    private final RoomService roomService = new RoomService();
    private final RoomDAO roomDAO = new RoomDAO();
    private final RoomPlayerDAO roomPlayerDAO = new RoomPlayerDAO();
    private final CardDAO cardDAO = new CardDAO();
    private final GameDAO gameDAO = new GameDAO();
    private final GamePlayerDAO gamePlayerDAO = new GamePlayerDAO();
    private final GameCardDAO gameCardDAO = new GameCardDAO();
    private final GameLogDAO gameLogDAO = new GameLogDAO();
    private final DeckBuilder deckBuilder = new DeckBuilder();

    /**
     * 방장이 게임을 시작한다 (5.2).
     * 좌석을 0..n-1로 재배정(빈 사람 자리는 없어짐), 덱을 섞어 좌석 순서대로 5장씩, 첫 턴은 무작위 좌석, 시계 방향.
     */
    public long startGame(long userId, long roomId) throws RoomException, SQLException {
        Connection conn = DBUtil.getConnection();
        try {
            conn.setAutoCommit(false);
            // 같은 방 중복 시작을 막기 위해 방 행을 잠근다
            RoomVO room = roomDAO.findByIdForUpdate(conn, roomId);
            if (room == null) {
                throw new RoomException("방이 없습니다.");
            }
            List<RoomPlayerVO> roomPlayers = roomPlayerDAO.findByRoom(conn, roomId);  // 좌석 순서
            roomService.validateStartable(room, roomPlayers, userId);

            int n = roomPlayers.size();
            GameVO game = new GameVO();
            game.setRoomId(roomId);
            game.setStatus("PLAYING");
            game.setPhase("TURN");
            game.setStartHp(room.getStartHp());
            game.setCurrentSeat(RANDOM.nextInt(n));
            game.setDirection(1);
            game.setPendingSkips(0);
            game.setTurnNo(1);
            game.setStateVersion(1);
            long gameId = gameDAO.insert(conn, game, GameConfig.TURN_SECONDS);

            // 좌석 재배정: 대기실 좌석 순서를 유지한 채 0..n-1
            for (int seat = 0; seat < n; seat++) {
                RoomPlayerVO rp = roomPlayers.get(seat);
                GamePlayerVO gp = new GamePlayerVO();
                gp.setGameId(gameId);
                gp.setRoomPlayerId(rp.getRoomPlayerId());
                gp.setSeatNo(seat);
                gp.setHp(room.getStartHp());
                gp.setShield(0);
                gp.setGod(rp.getGod());
                gp.setAlive(true);
                gamePlayerDAO.insert(conn, gp);
            }

            // 덱 생성 → 셔플 → 배분
            Map<Integer, Integer> composition = cardDAO.findDeckComposition(conn);
            List<Integer> deck = deckBuilder.shuffle(deckBuilder.build(composition), RANDOM);
            DeckBuilder.Deal deal = deckBuilder.deal(deck, n, GameConfig.HAND_SIZE);
            List<GameCardVO> cards = new ArrayList<>();
            for (int seat = 0; seat < n; seat++) {
                long owner = roomPlayers.get(seat).getRoomPlayerId();
                for (int cardId : deal.hands().get(seat)) {
                    cards.add(new GameCardVO(gameId, cardId, "HAND", owner, 0));
                }
            }
            List<Integer> remaining = deal.remaining();
            for (int i = 0; i < remaining.size(); i++) {
                cards.add(new GameCardVO(gameId, remaining.get(i), "DECK", null, i));
            }
            gameCardDAO.insertAll(conn, cards);

            roomDAO.updateStatus(conn, roomId, "PLAYING");
            gameLogDAO.insert(conn, gameId, 1, "게임이 시작되었습니다. 첫 차례: "
                    + roomPlayers.get(game.getCurrentSeat()).getNickname());
            conn.commit();
            return gameId;
        } catch (RoomException | SQLException | RuntimeException e) {
            DBUtil.rollbackQuietly(conn);
            throw e;
        } finally {
            try {
                conn.setAutoCommit(true);
                conn.close();
            } catch (SQLException ignored) {
                // 커넥션 반납 실패는 결과에 영향을 주지 않는다
            }
        }
    }

    /** 방에서 진행 중인 게임 id. 없으면 null. 대기실이 게임 화면으로 넘어갈 때 쓴다. */
    public Long findPlayingGameId(long roomId) throws SQLException {
        try (Connection conn = DBUtil.getConnection()) {
            return gameDAO.findPlayingIdByRoom(conn, roomId);
        }
    }

    /** 요청한 사람 기준의 게임 상태. 본인 손패만 카드 정보를 담는다. 참가자가 아니면 거부한다. */
    public GameStateView getState(long userId, long gameId) throws GameException, SQLException {
        try (Connection conn = DBUtil.getConnection()) {
            GameVO game = gameDAO.findById(conn, gameId);
            if (game == null) {
                throw new GameException("게임이 없습니다.");
            }
            List<GamePlayerVO> players = gamePlayerDAO.findByGame(conn, gameId);
            GamePlayerVO me = players.stream()
                    .filter(p -> Long.valueOf(userId).equals(p.getUserId())).findFirst().orElse(null);
            if (me == null) {
                throw new GameException("이 게임의 참가자가 아닙니다.");
            }
            Map<Long, Integer> handCounts = gameCardDAO.countHands(conn, gameId);

            GameStateView view = new GameStateView();
            view.setGameId(game.getGameId());
            view.setStateVersion(game.getStateVersion());
            view.setStatus(game.getStatus());
            view.setPhase(game.getPhase());
            view.setTurnNo(game.getTurnNo());
            view.setCurrentSeat(game.getCurrentSeat());
            view.setDirection(game.getDirection());
            view.setStartHp(game.getStartHp());
            view.setDeckCount(gameCardDAO.countByLocation(conn, gameId, "DECK"));
            view.setMySeat(me.getSeatNo());
            for (GamePlayerVO p : players) {
                GameStateView.Player v = new GameStateView.Player();
                v.setSeat(p.getSeatNo());
                v.setNickname(p.getNickname());
                v.setBot(p.isBot());
                v.setGod(p.getGod());
                v.setGodUsed(p.isGodUsed());
                v.setHp(p.getHp());
                v.setShield(p.getShield());
                v.setHandCount(handCounts.getOrDefault(p.getRoomPlayerId(), 0));
                v.setAlive(p.isAlive());
                v.setRankNo(p.getRankNo());
                view.getPlayers().add(v);
            }
            view.setMyHand(gameCardDAO.findHand(conn, gameId, me.getRoomPlayerId()));
            return view;
        }
    }
}
