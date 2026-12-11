package com.cardbattle.service;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.cardbattle.dao.CardDAO;
import com.cardbattle.dao.GameCardDAO;
import com.cardbattle.dao.GameDAO;
import com.cardbattle.dao.GameLogDAO;
import com.cardbattle.dao.GamePlayerDAO;
import com.cardbattle.dao.GameResponseDAO;
import com.cardbattle.dto.CardVO;
import com.cardbattle.dto.GameCardVO;
import com.cardbattle.dto.GamePlayerVO;
import com.cardbattle.dto.GameVO;
import com.cardbattle.game.CardInstance;
import com.cardbattle.game.GameConfig;
import com.cardbattle.game.GameState;
import com.cardbattle.game.PendingAttack;
import com.cardbattle.game.Response;

/**
 * DB의 게임 행들(games, game_players, game_cards, game_responses)을 메모리의 GameState로 읽고,
 * 규칙 처리가 끝난 GameState를 다시 저장한다. 규칙은 game 패키지가 처리하고, 여기서는 옮기기만 한다.
 * 같은 Connection(트랜잭션) 안에서 load → 처리 → save 순서로 쓴다.
 */
class GameStateStore {

    private final CardDAO cardDAO = new CardDAO();
    private final GameDAO gameDAO = new GameDAO();
    private final GamePlayerDAO gamePlayerDAO = new GamePlayerDAO();
    private final GameCardDAO gameCardDAO = new GameCardDAO();
    private final GameResponseDAO gameResponseDAO = new GameResponseDAO();
    private final GameLogDAO gameLogDAO = new GameLogDAO();

    /** 읽어 온 게임: DB 행과 그것으로 만든 GameState */
    record Loaded(GameVO game, GameState state) {
    }

    /** 게임을 읽는다. forUpdate면 games 행을 잠근다. 게임이 없으면 null. */
    Loaded load(Connection conn, long gameId, boolean forUpdate) throws SQLException {
        GameVO game = forUpdate ? gameDAO.findByIdForUpdate(conn, gameId) : gameDAO.findById(conn, gameId);
        if (game == null) {
            return null;
        }
        Map<Integer, CardVO> catalog = cardDAO.findAll(conn);
        List<GamePlayerVO> players = gamePlayerDAO.findByGame(conn, gameId);  // 좌석 순서 (0..n-1)

        GameState g = new GameState();
        g.setGameId(gameId);
        g.setStartHp(game.getStartHp());
        g.setCurrentSeat(game.getCurrentSeat());
        g.setDirection(game.getDirection());
        g.setPendingSkips(game.getPendingSkips());
        g.setTurnNo(game.getTurnNo());
        g.setPhase(game.getPhase());
        g.setPlayers(players);
        g.setInitialPlayers(players.size());
        g.setFinished("FINISHED".equals(game.getStatus()));

        Map<Long, Integer> seatOf = new HashMap<>();
        for (GamePlayerVO p : players) {
            seatOf.put(p.getRoomPlayerId(), p.getSeatNo());
            g.getHands().add(new ArrayList<>());
        }
        if (game.getWinnerRoomPlayerId() != null) {
            g.setWinnerSeat(seatOf.get(game.getWinnerRoomPlayerId()));
        }

        // 카드: 위치별, order_no 순서 (덱은 0번이 맨 위)
        Map<Long, CardInstance> byId = new HashMap<>();
        for (GameCardVO c : gameCardDAO.findAll(conn, gameId)) {
            CardInstance ci = new CardInstance(c.getGameCardId(), catalog.get(c.getCardId()));
            byId.put(ci.gameCardId(), ci);
            switch (c.getLocation()) {
                case "HAND" -> g.hand(seatOf.get(c.getOwnerRoomPlayerId())).add(ci);
                case "DECK" -> g.getDeck().add(ci);
                default -> g.getDiscard().add(ci);
            }
        }

        // 방어 선택 대기 중인 공격 (공격한 사람은 아직 현재 턴 좌석이다)
        if ("RESPONSE".equals(game.getPhase()) && game.getPendingGameCardId() != null) {
            PendingAttack a = new PendingAttack();
            a.setAttackerSeat(game.getCurrentSeat());
            a.setCard(byId.get(game.getPendingGameCardId()));
            a.setTargetSeat(game.getPendingTargetSeat());
            a.setMagic(game.getPendingMagicGameCardId() == null ? null : byId.get(game.getPendingMagicGameCardId()));
            a.setUseGod(game.isPendingUseGod());
            a.setGodTargetSeat(game.getPendingGodTargetSeat());
            g.setPending(a);
            for (GameResponseDAO.Row row : gameResponseDAO.findByGame(conn, gameId)) {
                Response r = new Response();
                r.setChoice(row.choice());
                r.setMagic(row.magicGameCardId() == null ? null : byId.get(row.magicGameCardId()));
                g.getResponses().put(row.seatNo(), r);
            }
        }
        return new Loaded(game, g);
    }

    /**
     * 처리 결과를 저장한다. 턴이 넘어갔거나 단계가 바뀌었으면 마감 시간을 새로 정한다.
     * logTurnNo는 이번 처리의 로그에 붙일 턴 번호(처리 전 턴)다.
     */
    void save(Connection conn, Loaded before, GameState g, int logTurnNo) throws SQLException {
        GameVO old = before.game();
        long gameId = old.getGameId();

        GameVO next = new GameVO();
        next.setGameId(gameId);
        next.setStatus(g.isFinished() ? "FINISHED" : "PLAYING");
        next.setPhase(g.getPhase());
        next.setCurrentSeat(g.getCurrentSeat());
        next.setDirection(g.getDirection());
        next.setPendingSkips(g.getPendingSkips());
        next.setTurnNo(g.getTurnNo());
        PendingAttack a = g.getPending();
        if (a != null) {
            next.setPendingGameCardId(a.getCard().gameCardId());
            next.setPendingTargetSeat(a.getTargetSeat());
            next.setPendingMagicGameCardId(a.getMagic() == null ? null : a.getMagic().gameCardId());
            next.setPendingUseGod(a.isUseGod());
            next.setPendingGodTargetSeat(a.getGodTargetSeat());
        }
        if (g.getWinnerSeat() != null) {
            next.setWinnerRoomPlayerId(g.player(g.getWinnerSeat()).getRoomPlayerId());
        }

        Integer deadline = null;
        if (!g.getPhase().equals(old.getPhase()) || g.getTurnNo() != old.getTurnNo()) {
            deadline = "RESPONSE".equals(g.getPhase()) ? GameConfig.RESPONSE_SECONDS : GameConfig.TURN_SECONDS;
        }
        gameDAO.updateState(conn, next, deadline);
        gamePlayerDAO.updateAll(conn, g.getPlayers());

        // 카드 위치: 손패·덱·버린 더미 순서를 order_no로 저장
        List<GameCardVO> cards = new ArrayList<>();
        for (GamePlayerVO p : g.getPlayers()) {
            List<CardInstance> hand = g.hand(p.getSeatNo());
            for (int i = 0; i < hand.size(); i++) {
                cards.add(card(hand.get(i), "HAND", p.getRoomPlayerId(), i));
            }
        }
        for (int i = 0; i < g.getDeck().size(); i++) {
            cards.add(card(g.getDeck().get(i), "DECK", null, i));
        }
        for (int i = 0; i < g.getDiscard().size(); i++) {
            cards.add(card(g.getDiscard().get(i), "DISCARD", null, i));
        }
        gameCardDAO.updateLocations(conn, cards);

        List<GameResponseDAO.Row> rows = new ArrayList<>();
        if (a != null) {
            g.getResponses().forEach((seat, r) -> rows.add(new GameResponseDAO.Row(seat, r.getChoice(),
                    r.getMagic() == null ? null : r.getMagic().gameCardId())));
        }
        gameResponseDAO.replaceAll(conn, gameId, rows);

        for (String log : g.getLogs()) {
            gameLogDAO.insert(conn, gameId, logTurnNo, log.length() > 200 ? log.substring(0, 200) : log);
        }
    }

    private static GameCardVO card(CardInstance ci, String location, Long owner, int order) {
        GameCardVO c = new GameCardVO(0, ci.card().getCardId(), location, owner, order);
        c.setGameCardId(ci.gameCardId());
        return c;
    }
}
