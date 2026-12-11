package com.cardbattle.dto;

import java.io.Serializable;
import java.time.LocalDateTime;

/** users 테이블 1:1 매핑 객체. 세션에 올릴 때는 passwordHash를 비운다. */
public class UserVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private long userId;
    private String loginId;
    private String passwordHash;
    private String nickname;
    private int totalGames;
    private int wins;
    private LocalDateTime createdAt;

    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }
    public String getLoginId() { return loginId; }
    public void setLoginId(String loginId) { this.loginId = loginId; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = nickname; }
    public int getTotalGames() { return totalGames; }
    public void setTotalGames(int totalGames) { this.totalGames = totalGames; }
    public int getWins() { return wins; }
    public void setWins(int wins) { this.wins = wins; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
