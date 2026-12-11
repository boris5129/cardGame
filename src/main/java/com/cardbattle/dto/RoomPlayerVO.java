package com.cardbattle.dto;

import java.time.LocalDateTime;

/** room_players 테이블 1:1 매핑 객체. userId가 null이면 봇이다. */
public class RoomPlayerVO {

    private long roomPlayerId;
    private long roomId;
    private Long userId;
    private boolean bot;
    private int seatNo;
    private String nickname;
    private String god;
    private LocalDateTime joinedAt;

    public long getRoomPlayerId() { return roomPlayerId; }
    public void setRoomPlayerId(long roomPlayerId) { this.roomPlayerId = roomPlayerId; }
    public long getRoomId() { return roomId; }
    public void setRoomId(long roomId) { this.roomId = roomId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public boolean isBot() { return bot; }
    public void setBot(boolean bot) { this.bot = bot; }
    public int getSeatNo() { return seatNo; }
    public void setSeatNo(int seatNo) { this.seatNo = seatNo; }
    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = nickname; }
    public String getGod() { return god; }
    public void setGod(String god) { this.god = god; }
    public LocalDateTime getJoinedAt() { return joinedAt; }
    public void setJoinedAt(LocalDateTime joinedAt) { this.joinedAt = joinedAt; }
}
