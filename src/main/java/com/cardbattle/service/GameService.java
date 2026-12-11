package com.cardbattle.service;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

import com.cardbattle.dao.CardDAO;
import com.cardbattle.dao.GameCardDAO;
import com.cardbattle.dao.GameDAO;
import com.cardbattle.dao.GameLogDAO;
import com.cardbattle.dao.GameResultDAO;
import com.cardbattle.dao.GamePlayerDAO;
import com.cardbattle.dao.RoomDAO;
import com.cardbattle.dao.RoomPlayerDAO;
import com.cardbattle.dao.UserDAO;
import com.cardbattle.dto.CardVO;
import com.cardbattle.dto.GameCardVO;
import com.cardbattle.dto.GamePlayerVO;
import com.cardbattle.dto.GameStateView;
import com.cardbattle.dto.GameVO;
import com.cardbattle.dto.RoomPlayerVO;
import com.cardbattle.dto.RoomVO;
import com.cardbattle.game.BotStrategy;
import com.cardbattle.game.CardEffectResolver;
import com.cardbattle.game.CardInstance;
import com.cardbattle.game.CardRules;
import com.cardbattle.game.DeckBuilder;
import com.cardbattle.game.GameConfig;
import com.cardbattle.game.GameState;
import com.cardbattle.game.PendingAttack;
import com.cardbattle.game.PlayRequest;
import com.cardbattle.game.RespondRequest;
import com.cardbattle.game.Response;
import com.cardbattle.game.RuleException;
import com.cardbattle.game.TurnManager;
import com.cardbattle.util.DBUtil;

/**
 * 게임 시작, 상태 조회, 카드 제출, 방어 선택, 시간 초과 처리.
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
    private final GameStateStore store = new GameStateStore();
    private final GameResultDAO gameResultDAO = new GameResultDAO();
    private final UserDAO userDAO = new UserDAO();
    private final TurnManager turnManager = new TurnManager();
    private final CardEffectResolver resolver = new CardEffectResolver(RANDOM);
    private final BotStrategy botStrategy = new BotStrategy(RANDOM);

    /** 게임별 락: 같은 게임의 요청을 한 번에 하나씩 처리한다 (DB 행 잠금과 함께 사용) */
    private static final Map<Long, ReentrantLock> LOCKS = new ConcurrentHashMap<>();
    /**
     * 마지막으로 낸 카드 (화면 가운데 표시용). 스키마에 저장 칸이 없어 서버 메모리에만 둔다.
     * 서버를 다시 켜면 다음 카드를 낼 때까지 비어 있다.
     */
    private static final Map<Long, GameStateView.Played> LAST_PLAYED = new ConcurrentHashMap<>();
    private static final int LOG_LINES = 20;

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

    /** 요청한 사람 기준의 게임 상태 (since 없이 항상 전체). */
    public GameStateView getState(long userId, long gameId) throws GameException, SQLException {
        return getState(userId, gameId, null);
    }

    /**
     * 요청한 사람 기준의 게임 상태. 본인 손패만 카드 정보를 담는다. 참가자가 아니면 거부한다.
     * since가 서버의 state_version과 같으면 바뀐 것이 없다는 뜻으로 null을 돌려준다.
     */
    public GameStateView getState(long userId, long gameId, Long since) throws GameException, SQLException {
        try (Connection conn = DBUtil.getConnection()) {
            GameVO game = gameDAO.findById(conn, gameId);
            if (game == null) {
                throw new GameException("게임이 없습니다.");
            }
            List<GamePlayerVO> players = gamePlayerDAO.findByGame(conn, gameId);
            GamePlayerVO me = findMe(players, userId);
            if (since != null && since == game.getStateVersion()) {
                return null;
            }
            GameStateStore.Loaded loaded = store.load(conn, gameId, false);
            GameState g = loaded.state();
            game = loaded.game();
            int mySeat = me.getSeatNo();

            GameStateView view = new GameStateView();
            view.setGameId(game.getGameId());
            view.setRoomId(game.getRoomId());
            view.setStateVersion(game.getStateVersion());
            view.setStatus(game.getStatus());
            view.setPhase(game.getPhase());
            view.setTurnNo(game.getTurnNo());
            view.setCurrentSeat(game.getCurrentSeat());
            view.setDirection(game.getDirection());
            view.setStartHp(game.getStartHp());
            view.setDeckCount(g.getDeck().size());
            view.setMySeat(mySeat);
            view.setDeadlineRemainingMs("PLAYING".equals(game.getStatus()) ? game.getDeadlineRemainingMs() : 0);
            int fatigue = g.isFinished() ? 0 : turnManager.fatigueDamage(g);
            view.setFatigueActive(fatigue > 0);
            view.setFatigueDamage(fatigue);
            for (GamePlayerVO p : g.getPlayers()) {
                GameStateView.Player v = new GameStateView.Player();
                v.setSeat(p.getSeatNo());
                v.setNickname(p.getNickname());
                v.setBot(p.isBot());
                v.setGod(p.getGod());
                v.setGodUsed(p.isGodUsed());
                v.setGuard(p.isGuard());
                v.setHp(p.getHp());
                v.setShield(p.getShield());
                v.setHandCount(g.hand(p.getSeatNo()).size());  // 다른 사람은 장수만
                v.setAlive(p.isAlive());
                v.setRankNo(p.getRankNo());
                view.getPlayers().add(v);
            }
            for (CardInstance ci : g.hand(mySeat)) {
                view.getMyHand().add(toHandCard(ci));
            }
            view.setLastPlayed(LAST_PLAYED.get(gameId));
            PendingAttack a = g.getPending();
            if (a != null) {
                view.setPendingAttack(new GameStateView.Played(a.getCard().card().getName(), a.getAttackerSeat(),
                        attackTargets(g, a.getAttackerSeat(), a.getCard().card(), a.getTargetSeat())));
                Response mine = g.getResponses().get(mySeat);
                view.setMyChoiceNeeded(mine != null && Response.WAITING.equals(mine.getChoice()));
            }
            view.setLogs(gameLogDAO.findRecent(conn, gameId, LOG_LINES));
            return view;
        }
    }

    // =====================================================================
    // 카드 제출과 방어 선택 (8단계)
    // =====================================================================

    /** /game/play 요청 값. id는 모두 game_card_id. 좌석은 로그인한 사람으로 서버가 정한다. */
    public record PlayCommand(long gameCardId, Integer targetSeat, Long magicGameCardId, Long swapGameCardId,
                              boolean useGod, Integer godTargetSeat) {
    }

    /**
     * 카드를 낸다 (2절 카드 제출 처리 순서). 게임별 락과 하나의 트랜잭션 안에서 처리한다.
     * 낼 수 있는 메인 카드가 하나도 없으면 고른 카드 1장을 버리고 턴을 넘긴다 (5.3).
     */
    public void playCard(long userId, long gameId, PlayCommand cmd) throws GameException, SQLException {
        mutate(gameId, userId, (g, seat, game) -> {
            // 마감 시간 검증은 서버 시계 기준 (턴 단계에서만, 방어 선택 단계는 규칙 처리에서 거부된다)
            if ("TURN".equals(g.getPhase()) && seat == g.getCurrentSeat() && game.getDeadlineRemainingMs() <= 0) {
                throw new RuleException("제한 시간이 지났습니다.");
            }
            boolean noMainCard = g.hand(seat).stream().noneMatch(c -> CardRules.isMainCard(c.card()));
            if (noMainCard && "TURN".equals(g.getPhase()) && !g.isFinished()) {
                resolver.discardAndPass(g, seat, cmd.gameCardId());
                return true;
            }
            PlayRequest r = new PlayRequest();
            r.setSeat(seat);
            r.setMainCardId(cmd.gameCardId());
            r.setTargetSeat(cmd.targetSeat());
            r.setMagicCardId(cmd.magicGameCardId());
            r.setSwapCardId(cmd.swapGameCardId());
            r.setUseGod(cmd.useGod());
            r.setGodTargetSeat(cmd.godTargetSeat());
            applyPlay(g, r, gameId);
            return true;
        });
    }

    /** 카드를 내고 화면 가운데 표시용 "마지막으로 낸 카드"를 기록한다. 사람과 봇이 같이 쓴다. */
    private void applyPlay(GameState g, PlayRequest r, long gameId) throws RuleException {
        int seat = r.getSeat();
        CardInstance main = g.hand(seat).stream().filter(c -> c.gameCardId() == r.getMainCardId()).findFirst().orElse(null);
        CardInstance magic = r.getMagicCardId() == null ? null
                : g.hand(seat).stream().filter(c -> c.gameCardId() == r.getMagicCardId()).findFirst().orElse(null);
        List<Integer> targets = main == null ? List.of() : attackTargets(g, seat, main.card(), r.getTargetSeat());
        resolver.play(g, r);
        LAST_PLAYED.put(gameId, new GameStateView.Played(main.card().getName()
                + (magic != null ? " + " + magic.card().getName() : ""), seat, targets));
    }

    /**
     * 봇 행동 한 번 (BotService가 부른다). 현재 턴이 봇이면 카드를 내고, 방어 선택을 기다리는 봇이 있으면 고른다.
     * 사람과 같은 CardEffectResolver 검증을 거친다. 행동했으면 true.
     */
    boolean processBotTurn(long gameId) throws GameException, SQLException {
        return mutate(gameId, null, (g, seat, game) -> {
            if (g.isFinished()) {
                return false;
            }
            if ("RESPONSE".equals(g.getPhase())) {
                boolean acted = false;
                for (int s : new ArrayList<>(g.getResponses().keySet())) {
                    Response resp = g.getResponses().get(s);
                    if (!"RESPONSE".equals(g.getPhase()) || resp == null) {
                        break;
                    }
                    if (g.player(s).isBot() && Response.WAITING.equals(resp.getChoice())) {
                        resolver.respond(g, botStrategy.decideResponse(g, s));
                        acted = true;
                    }
                }
                return acted;
            }
            int current = g.getCurrentSeat();
            // 마감이 지났으면 시간 초과 처리에 맡긴다
            if (!g.player(current).isBot() || game.getDeadlineRemainingMs() <= 0) {
                return false;
            }
            BotStrategy.TurnDecision d = botStrategy.decideTurn(g, current);
            if (d.play() != null) {
                applyPlay(g, d.play(), gameId);
                return true;
            }
            if (d.discardCardId() != null) {
                resolver.discardAndPass(g, current, d.discardCardId());
                return true;
            }
            return false;
        });
    }

    /** 방어 선택 (2절 방어 선택 처리). block=false면 받기. */
    public void respond(long userId, long gameId, boolean block, Long magicGameCardId) throws GameException, SQLException {
        mutate(gameId, userId, (g, seat, game) -> {
            RespondRequest r = new RespondRequest();
            r.setSeat(seat);
            r.setBlock(block);
            r.setMagicCardId(magicGameCardId);
            resolver.respond(g, r);
            return true;
        });
    }

    /** 마감 시간이 지난 진행 중 게임을 처리하고 처리한 게임 수를 돌려준다 (스케줄러가 1초마다 부른다). */
    public int processExpiredGames() throws SQLException {
        List<Long> ids;
        try (Connection conn = DBUtil.getConnection()) {
            ids = gameDAO.findExpiredPlayingIds(conn);
        }
        int processed = 0;
        for (long gameId : ids) {
            try {
                if (processTimeout(gameId)) {
                    processed++;
                }
            } catch (GameException e) {
                // 그 사이 다른 요청이 먼저 처리했거나 규칙상 처리할 수 없는 상태: 다음 주기에 다시 본다
            }
        }
        return processed;
    }

    /**
     * 한 게임의 시간 초과 처리. 락을 잡은 뒤 마감 시간을 다시 확인한다 (그 사이 카드를 냈으면 처리하지 않음).
     * TURN이면 자동 제출, RESPONSE면 아직 고르지 않은 대상을 받기로 처리한다.
     */
    private boolean processTimeout(long gameId) throws GameException, SQLException {
        return mutate(gameId, null, (g, seat, game) -> {
            if (g.isFinished() || game.getDeadlineRemainingMs() > 0) {
                return false;
            }
            if ("RESPONSE".equals(g.getPhase())) {
                resolver.timeoutResponses(g);
            } else {
                resolver.autoPlay(g);
            }
            return true;
        });
    }

    /** 게임 상태를 바꾸는 처리 한 번. false를 돌려주면 바꾼 것이 없어 저장하지 않는다. */
    @FunctionalInterface
    private interface Mutation {
        boolean apply(GameState g, int seat, GameVO game) throws RuleException;
    }

    /**
     * 게임별 락 → 트랜잭션 → games 행 잠금 → 읽기 → 규칙 처리 → 저장(state_version + 1) → 커밋.
     * userId가 null이면 서버가 하는 처리(시간 초과)이고 seat은 -1이다. 처리했으면 true.
     */
    private boolean mutate(long gameId, Long userId, Mutation mutation) throws GameException, SQLException {
        ReentrantLock lock = LOCKS.computeIfAbsent(gameId, id -> new ReentrantLock());
        lock.lock();
        Connection conn = DBUtil.getConnection();
        try {
            conn.setAutoCommit(false);
            GameStateStore.Loaded loaded = store.load(conn, gameId, true);
            if (loaded == null) {
                throw new GameException("게임이 없습니다.");
            }
            GameState g = loaded.state();
            int seat = userId == null ? -1 : findMe(g.getPlayers(), userId).getSeatNo();
            if (g.isFinished()) {
                throw new GameException("게임이 끝났습니다.");
            }
            int turnBefore = g.getTurnNo();
            boolean changed;
            try {
                changed = mutation.apply(g, seat, loaded.game());
            } catch (RuleException e) {
                throw new GameException(e.getMessage());
            }
            if (!changed) {
                conn.rollback();
                return false;
            }
            store.save(conn, loaded, g, turnBefore);
            if (g.isFinished()) {
                finishGame(conn, loaded.game().getRoomId(), g);
            }
            conn.commit();
            return true;
        } catch (GameException | SQLException | RuntimeException e) {
            DBUtil.rollbackQuietly(conn);
            throw e;
        } finally {
            try {
                conn.setAutoCommit(true);
                conn.close();
            } catch (SQLException ignored) {
                // 커넥션 반납 실패는 결과에 영향을 주지 않는다
            }
            lock.unlock();
        }
    }

    /**
     * 게임 종료 처리 (같은 트랜잭션, 5.8·5.11): 사람만 game_results에 순위를 기록하고 users 전적을 갱신한다
     * (판수 +1, 1등만 승수 +1). 방은 WAITING으로 돌아가 같은 인원이 대기실에 남는다 (5.1).
     */
    private void finishGame(Connection conn, long roomId, GameState g) throws SQLException {
        for (GamePlayerVO p : g.getPlayers()) {
            if (p.isBot() || p.getUserId() == null || p.getRankNo() == null) {
                continue;
            }
            gameResultDAO.insert(conn, g.getGameId(), p.getUserId(), p.getRankNo());
            userDAO.addGameRecord(conn, p.getUserId(), p.getRankNo() == 1);
        }
        roomDAO.updateStatus(conn, roomId, "WAITING");
    }

    // =====================================================================
    // 도우미
    // =====================================================================

    private static GamePlayerVO findMe(List<GamePlayerVO> players, long userId) throws GameException {
        return players.stream().filter(p -> Long.valueOf(userId).equals(p.getUserId())).findFirst()
                .orElseThrow(() -> new GameException("이 게임의 참가자가 아닙니다."));
    }

    /** 공격 대상 좌석 (표시용): 단일이면 그 좌석, 폭풍·화살비면 자신 외 생존자, 공격이 아니면 없음 */
    private static List<Integer> attackTargets(GameState g, int attacker, CardVO card, Integer target) {
        List<Integer> list = new ArrayList<>();
        if (!CardRules.isAttack(card)) {
            return list;
        }
        if ("SINGLE".equals(card.getTargetType())) {
            if (target != null) {
                list.add(target);
            }
            return list;
        }
        for (GamePlayerVO p : g.getPlayers()) {
            if (p.isAlive() && p.getSeatNo() != attacker) {
                list.add(p.getSeatNo());
            }
        }
        return list;
    }

    private static GameStateView.HandCard toHandCard(CardInstance ci) {
        CardVO c = ci.card();
        GameStateView.HandCard h = new GameStateView.HandCard();
        h.setGameCardId(ci.gameCardId());
        h.setCardId(c.getCardId());
        h.setName(c.getName());
        h.setCategory(c.getCategory());
        h.setEffect(c.getEffect());
        h.setTargetType(c.getTargetType());
        h.setPower(c.getPower());
        h.setEffectValue(c.getEffectValue());
        h.setPairWith(c.getPairWith());
        h.setDescription(c.getDescription());
        return h;
    }
}
