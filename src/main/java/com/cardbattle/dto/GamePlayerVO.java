package com.cardbattle.dto;

/**
 * game_players 테이블 매핑 객체.
 * nickname, bot, userId는 room_players에서 함께 읽어 오는 표시용 값이다 (저장하지 않음).
 */
public class GamePlayerVO {

    private long gameId;
    private long roomPlayerId;
    private int seatNo;
    private int hp;
    private int shield;
    private String god;
    private boolean godUsed;
    private boolean guard;
    private boolean alive;
    private Integer rankNo;
    private Long leftUserId;    // 이탈해 이 자리를 컴퓨터에게 넘긴 사람

    private String nickname;
    private boolean bot;
    private Long userId;

    public long getGameId() { return gameId; }
    public void setGameId(long gameId) { this.gameId = gameId; }
    public long getRoomPlayerId() { return roomPlayerId; }
    public void setRoomPlayerId(long roomPlayerId) { this.roomPlayerId = roomPlayerId; }
    public int getSeatNo() { return seatNo; }
    public void setSeatNo(int seatNo) { this.seatNo = seatNo; }
    public int getHp() { return hp; }
    public void setHp(int hp) { this.hp = hp; }
    public int getShield() { return shield; }
    public void setShield(int shield) { this.shield = shield; }
    public String getGod() { return god; }
    public void setGod(String god) { this.god = god; }
    public boolean isGodUsed() { return godUsed; }
    public void setGodUsed(boolean godUsed) { this.godUsed = godUsed; }
    public boolean isGuard() { return guard; }
    public void setGuard(boolean guard) { this.guard = guard; }
    public boolean isAlive() { return alive; }
    public void setAlive(boolean alive) { this.alive = alive; }
    public Integer getRankNo() { return rankNo; }
    public void setRankNo(Integer rankNo) { this.rankNo = rankNo; }
    public Long getLeftUserId() { return leftUserId; }
    public void setLeftUserId(Long leftUserId) { this.leftUserId = leftUserId; }
    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = nickname; }
    public boolean isBot() { return bot; }
    public void setBot(boolean bot) { this.bot = bot; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
}
