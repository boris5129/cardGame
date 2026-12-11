package com.cardbattle.game;

import java.util.ArrayList;
import java.util.List;

import com.cardbattle.dto.GamePlayerVO;

/**
 * 게임 상태를 메모리에 올려서 다루는 값 객체 (CLAUDE.md 2절).
 * players는 seat_no 순서이고 인덱스가 seat_no와 같다.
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
}
