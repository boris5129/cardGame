package com.cardbattle.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * 한 사람에게 보여 줄 게임 상태. 내 손패만 카드 정보를 담고, 다른 사람은 handCount만 담는다.
 * 8단계(/game/state 폴링)에서 phase, pendingAttack, 로그 등을 더한다.
 */
public class GameStateView {

    private long gameId;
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

    /** 좌석 하나 (공개 정보만) */
    public static class Player {
        private int seat;
        private String nickname;
        private boolean bot;
        private String god;
        private boolean godUsed;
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
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
    }

    public long getGameId() { return gameId; }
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
}
