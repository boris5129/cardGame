package com.cardbattle.dto;

import java.time.LocalDateTime;

/** games 테이블 1:1 매핑 객체 */
public class GameVO {

    private long gameId;
    private long roomId;
    private String status;
    private String phase;
    private int startHp;
    private int currentSeat;
    private int direction;
    private int pendingSkips;
    private int turnNo;
    private LocalDateTime turnDeadline;
    private Long pendingGameCardId;
    private Integer pendingTargetSeat;
    private Long pendingMagicGameCardId;
    private boolean pendingUseGod;
    private Integer pendingGodTargetSeat;
    private long stateVersion;
    private Long winnerRoomPlayerId;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private long deadlineRemainingMs;   // 조회할 때 DB 시계로 계산한 마감까지 남은 시간 (저장하지 않음)

    public long getGameId() { return gameId; }
    public void setGameId(long gameId) { this.gameId = gameId; }
    public long getRoomId() { return roomId; }
    public void setRoomId(long roomId) { this.roomId = roomId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getPhase() { return phase; }
    public void setPhase(String phase) { this.phase = phase; }
    public int getStartHp() { return startHp; }
    public void setStartHp(int startHp) { this.startHp = startHp; }
    public int getCurrentSeat() { return currentSeat; }
    public void setCurrentSeat(int currentSeat) { this.currentSeat = currentSeat; }
    public int getDirection() { return direction; }
    public void setDirection(int direction) { this.direction = direction; }
    public int getPendingSkips() { return pendingSkips; }
    public void setPendingSkips(int pendingSkips) { this.pendingSkips = pendingSkips; }
    public int getTurnNo() { return turnNo; }
    public void setTurnNo(int turnNo) { this.turnNo = turnNo; }
    public LocalDateTime getTurnDeadline() { return turnDeadline; }
    public void setTurnDeadline(LocalDateTime turnDeadline) { this.turnDeadline = turnDeadline; }
    public Long getPendingGameCardId() { return pendingGameCardId; }
    public void setPendingGameCardId(Long pendingGameCardId) { this.pendingGameCardId = pendingGameCardId; }
    public Integer getPendingTargetSeat() { return pendingTargetSeat; }
    public void setPendingTargetSeat(Integer pendingTargetSeat) { this.pendingTargetSeat = pendingTargetSeat; }
    public long getStateVersion() { return stateVersion; }
    public void setStateVersion(long stateVersion) { this.stateVersion = stateVersion; }
    public Long getWinnerRoomPlayerId() { return winnerRoomPlayerId; }
    public void setWinnerRoomPlayerId(Long winnerRoomPlayerId) { this.winnerRoomPlayerId = winnerRoomPlayerId; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }
    public LocalDateTime getEndedAt() { return endedAt; }
    public void setEndedAt(LocalDateTime endedAt) { this.endedAt = endedAt; }
    public Long getPendingMagicGameCardId() { return pendingMagicGameCardId; }
    public void setPendingMagicGameCardId(Long pendingMagicGameCardId) { this.pendingMagicGameCardId = pendingMagicGameCardId; }
    public boolean isPendingUseGod() { return pendingUseGod; }
    public void setPendingUseGod(boolean pendingUseGod) { this.pendingUseGod = pendingUseGod; }
    public Integer getPendingGodTargetSeat() { return pendingGodTargetSeat; }
    public void setPendingGodTargetSeat(Integer pendingGodTargetSeat) { this.pendingGodTargetSeat = pendingGodTargetSeat; }
    public long getDeadlineRemainingMs() { return deadlineRemainingMs; }
    public void setDeadlineRemainingMs(long deadlineRemainingMs) { this.deadlineRemainingMs = deadlineRemainingMs; }
}
