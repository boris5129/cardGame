package com.cardbattle.game;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.cardbattle.dto.GamePlayerVO;

/**
 * 게임 상태를 메모리에 올려서 다루는 값 객체 (CLAUDE.md 2절).
 * players와 hands는 seat_no 순서이고 인덱스가 seat_no와 같다.
 * deck은 0번이 맨 위(다음에 뽑을 카드)다. logs에는 이번 처리에서 생긴 전투 로그가 쌓인다.
 */
public class GameState {

    private long gameId;
    private int currentSeat;
    private int direction = 1;   // 1 시계, -1 반시계
    private int pendingSkips;    // 다음 순서에서 건너뛸 생존자 수
    private int turnNo = 1;
    private int startHp;         // 최대 HP
    private String phase = "TURN";  // TURN 또는 RESPONSE
    private List<GamePlayerVO> players = new ArrayList<>();

    private int initialPlayers;     // 시작 인원 (피로 시작 턴 계산)
    private List<List<CardInstance>> hands = new ArrayList<>();
    private List<CardInstance> deck = new ArrayList<>();
    private List<CardInstance> discard = new ArrayList<>();
    private PendingAttack pending;  // RESPONSE 단계에서 처리 대기 중인 공격
    private Map<Integer, Response> responses = new LinkedHashMap<>();  // 좌석 → 방어 선택
    private boolean finished;
    private boolean abandoned;      // 사람이 모두 이탈해 끝난 게임 (승자 없음)
    private Integer winnerSeat;
    private List<String> logs = new ArrayList<>();

    public long getGameId() { return gameId; }
    public void setGameId(long gameId) { this.gameId = gameId; }
    public int getCurrentSeat() { return currentSeat; }
    public void setCurrentSeat(int currentSeat) { this.currentSeat = currentSeat; }
    public int getDirection() { return direction; }
    public void setDirection(int direction) { this.direction = direction; }
    public int getPendingSkips() { return pendingSkips; }
    public void setPendingSkips(int pendingSkips) { this.pendingSkips = pendingSkips; }
    public int getTurnNo() { return turnNo; }
    public void setTurnNo(int turnNo) { this.turnNo = turnNo; }
    public int getStartHp() { return startHp; }
    public void setStartHp(int startHp) { this.startHp = startHp; }
    public String getPhase() { return phase; }
    public void setPhase(String phase) { this.phase = phase; }
    public List<GamePlayerVO> getPlayers() { return players; }
    public void setPlayers(List<GamePlayerVO> players) { this.players = players; }
    public int getInitialPlayers() { return initialPlayers; }
    public void setInitialPlayers(int initialPlayers) { this.initialPlayers = initialPlayers; }
    public List<List<CardInstance>> getHands() { return hands; }
    public void setHands(List<List<CardInstance>> hands) { this.hands = hands; }
    public List<CardInstance> getDeck() { return deck; }
    public void setDeck(List<CardInstance> deck) { this.deck = deck; }
    public List<CardInstance> getDiscard() { return discard; }
    public void setDiscard(List<CardInstance> discard) { this.discard = discard; }
    public PendingAttack getPending() { return pending; }
    public void setPending(PendingAttack pending) { this.pending = pending; }
    public Map<Integer, Response> getResponses() { return responses; }
    public void setResponses(Map<Integer, Response> responses) { this.responses = responses; }
    public boolean isFinished() { return finished; }
    public void setFinished(boolean finished) { this.finished = finished; }
    public boolean isAbandoned() { return abandoned; }
    public void setAbandoned(boolean abandoned) { this.abandoned = abandoned; }
    public Integer getWinnerSeat() { return winnerSeat; }
    public void setWinnerSeat(Integer winnerSeat) { this.winnerSeat = winnerSeat; }
    public List<String> getLogs() { return logs; }
    public void setLogs(List<String> logs) { this.logs = logs; }

    /** 좌석의 플레이어 */
    public GamePlayerVO player(int seat) {
        return players.get(seat);
    }

    /** 좌석의 손패 */
    public List<CardInstance> hand(int seat) {
        return hands.get(seat);
    }

    /** 생존자 수 */
    public int aliveCount() {
        return (int) players.stream().filter(GamePlayerVO::isAlive).count();
    }
}
