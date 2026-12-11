package com.cardbattle.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * 한 사람에게 보여 줄 게임 상태. 내 손패만 카드 정보를 담고, 다른 사람은 handCount만 담는다.
 * 8단계부터 마감까지 남은 시간, 피로, 마지막으로 낸 카드, 방어 선택 대기, 최근 로그를 함께 담는다.
 */
public class GameStateView {

    private long gameId;
    private long roomId;
    private long stateVersion;
    private String status;
    private String phase;
    private int turnNo;
    private int currentSeat;
    private int direction;
    private int startHp;
    private int deckCount;
    private int mySeat;
    private List<Player> players = new ArrayList<>();
    private List<HandCard> myHand = new ArrayList<>();
    private long deadlineRemainingMs;
    private boolean fatigueActive;
    private int fatigueDamage;
    private Played lastPlayed;          // 없으면 null
    private Played pendingAttack;       // RESPONSE 단계가 아니면 null
    private boolean myChoiceNeeded;     // 내가 방어 선택을 해야 하는가
    private List<String> logs = new ArrayList<>();

    /** 낸 카드 요약 (마지막으로 낸 카드, 방어 선택을 기다리는 공격) */
    public record Played(String cardName, int bySeat, List<Integer> targetSeats) {
    }

    /** 좌석 하나 (공개 정보만) */
    public static class Player {
        private int seat;
        private String nickname;
        private boolean bot;
        private String god;
        private boolean godUsed;
        private boolean guard;
        private int hp;
        private int shield;
        private int handCount;
        private boolean alive;
        private Integer rankNo;

        public int getSeat() { return seat; }
        public void setSeat(int seat) { this.seat = seat; }
        public String getNickname() { return nickname; }
        public void setNickname(String nickname) { this.nickname = nickname; }
        public boolean isBot() { return bot; }
        public void setBot(boolean bot) { this.bot = bot; }
        public String getGod() { return god; }
        public void setGod(String god) { this.god = god; }
        public boolean isGodUsed() { return godUsed; }
        public void setGodUsed(boolean godUsed) { this.godUsed = godUsed; }
        public boolean isGuard() { return guard; }
        public void setGuard(boolean guard) { this.guard = guard; }
        public int getHp() { return hp; }
        public void setHp(int hp) { this.hp = hp; }
        public int getShield() { return shield; }
        public void setShield(int shield) { this.shield = shield; }
        public int getHandCount() { return handCount; }
        public void setHandCount(int handCount) { this.handCount = handCount; }
        public boolean isAlive() { return alive; }
        public void setAlive(boolean alive) { this.alive = alive; }
        public Integer getRankNo() { return rankNo; }
        public void setRankNo(Integer rankNo) { this.rankNo = rankNo; }
    }

    /** 내 손패 카드 한 장 */
    public static class HandCard {
        private long gameCardId;
        private int cardId;
        private String name;
        private String category;
        private String effect;
        private String targetType;
        private int power;
        private int effectValue;
        private String pairWith;
        private String description;

        public long getGameCardId() { return gameCardId; }
        public void setGameCardId(long gameCardId) { this.gameCardId = gameCardId; }
        public int getCardId() { return cardId; }
        public void setCardId(int cardId) { this.cardId = cardId; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getCategory() { return category; }
        public void setCategory(String category) { this.category = category; }
        public String getEffect() { return effect; }
        public void setEffect(String effect) { this.effect = effect; }
        public String getTargetType() { return targetType; }
        public void setTargetType(String targetType) { this.targetType = targetType; }
        public int getPower() { return power; }
        public void setPower(int power) { this.power = power; }
        public int getEffectValue() { return effectValue; }
        public void setEffectValue(int effectValue) { this.effectValue = effectValue; }
        public String getPairWith() { return pairWith; }
        public void setPairWith(String pairWith) { this.pairWith = pairWith; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
    }

    public long getGameId() { return gameId; }
    public long getRoomId() { return roomId; }
    public void setRoomId(long roomId) { this.roomId = roomId; }
    public void setGameId(long gameId) { this.gameId = gameId; }
    public long getStateVersion() { return stateVersion; }
    public void setStateVersion(long stateVersion) { this.stateVersion = stateVersion; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getPhase() { return phase; }
    public void setPhase(String phase) { this.phase = phase; }
    public int getTurnNo() { return turnNo; }
    public void setTurnNo(int turnNo) { this.turnNo = turnNo; }
    public int getCurrentSeat() { return currentSeat; }
    public void setCurrentSeat(int currentSeat) { this.currentSeat = currentSeat; }
    public int getDirection() { return direction; }
    public void setDirection(int direction) { this.direction = direction; }
    public int getStartHp() { return startHp; }
    public void setStartHp(int startHp) { this.startHp = startHp; }
    public int getDeckCount() { return deckCount; }
    public void setDeckCount(int deckCount) { this.deckCount = deckCount; }
    public int getMySeat() { return mySeat; }
    public void setMySeat(int mySeat) { this.mySeat = mySeat; }
    public List<Player> getPlayers() { return players; }
    public void setPlayers(List<Player> players) { this.players = players; }
    public List<HandCard> getMyHand() { return myHand; }
    public void setMyHand(List<HandCard> myHand) { this.myHand = myHand; }
    public long getDeadlineRemainingMs() { return deadlineRemainingMs; }
    public void setDeadlineRemainingMs(long deadlineRemainingMs) { this.deadlineRemainingMs = deadlineRemainingMs; }
    public boolean isFatigueActive() { return fatigueActive; }
    public void setFatigueActive(boolean fatigueActive) { this.fatigueActive = fatigueActive; }
    public int getFatigueDamage() { return fatigueDamage; }
    public void setFatigueDamage(int fatigueDamage) { this.fatigueDamage = fatigueDamage; }
    public Played getLastPlayed() { return lastPlayed; }
    public void setLastPlayed(Played lastPlayed) { this.lastPlayed = lastPlayed; }
    public Played getPendingAttack() { return pendingAttack; }
    public void setPendingAttack(Played pendingAttack) { this.pendingAttack = pendingAttack; }
    public boolean isMyChoiceNeeded() { return myChoiceNeeded; }
    public void setMyChoiceNeeded(boolean myChoiceNeeded) { this.myChoiceNeeded = myChoiceNeeded; }
    public List<String> getLogs() { return logs; }
    public void setLogs(List<String> logs) { this.logs = logs; }
}
