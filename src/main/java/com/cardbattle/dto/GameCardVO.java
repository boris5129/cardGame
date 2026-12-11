package com.cardbattle.dto;

/** game_cards 테이블 1:1 매핑 객체 (카드 인스턴스 하나) */
public class GameCardVO {

    private long gameCardId;
    private long gameId;
    private int cardId;
    private String location;
    private Long ownerRoomPlayerId;
    private int orderNo;

    public GameCardVO() {
    }

    public GameCardVO(long gameId, int cardId, String location, Long ownerRoomPlayerId, int orderNo) {
        this.gameId = gameId;
        this.cardId = cardId;
        this.location = location;
        this.ownerRoomPlayerId = ownerRoomPlayerId;
        this.orderNo = orderNo;
    }

    public long getGameCardId() { return gameCardId; }
    public void setGameCardId(long gameCardId) { this.gameCardId = gameCardId; }
    public long getGameId() { return gameId; }
    public void setGameId(long gameId) { this.gameId = gameId; }
    public int getCardId() { return cardId; }
    public void setCardId(int cardId) { this.cardId = cardId; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public Long getOwnerRoomPlayerId() { return ownerRoomPlayerId; }
    public void setOwnerRoomPlayerId(Long ownerRoomPlayerId) { this.ownerRoomPlayerId = ownerRoomPlayerId; }
    public int getOrderNo() { return orderNo; }
    public void setOrderNo(int orderNo) { this.orderNo = orderNo; }
}
