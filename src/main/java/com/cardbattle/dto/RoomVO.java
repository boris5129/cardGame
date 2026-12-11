package com.cardbattle.dto;

import java.time.LocalDateTime;

/** rooms 테이블 매핑 객체. playerCount는 목록 조회 때만 채우는 현재 인원(사람 + 봇)이다. */
public class RoomVO {

    private long roomId;
    private String title;
    private long hostUserId;
    private int maxPlayers;
    private int botCount;
    private int startHp;
    private String status;
    private LocalDateTime createdAt;
    private int playerCount;

    public long getRoomId() { return roomId; }
    public void setRoomId(long roomId) { this.roomId = roomId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public long getHostUserId() { return hostUserId; }
    public void setHostUserId(long hostUserId) { this.hostUserId = hostUserId; }
    public int getMaxPlayers() { return maxPlayers; }
    public void setMaxPlayers(int maxPlayers) { this.maxPlayers = maxPlayers; }
    public int getBotCount() { return botCount; }
    public void setBotCount(int botCount) { this.botCount = botCount; }
    public int getStartHp() { return startHp; }
    public void setStartHp(int startHp) { this.startHp = startHp; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public int getPlayerCount() { return playerCount; }
    public void setPlayerCount(int playerCount) { this.playerCount = playerCount; }
}
