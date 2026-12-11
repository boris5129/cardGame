package com.cardbattle.game;

/** 방어 선택 요청 (/game/respond). block=false면 받기(TAKE). */
public class RespondRequest {

    private int seat;
    private boolean block;
    private Long magicCardId;   // 막기와 함께 낼 방어 마법 (피해반사, 방어력 강화)

    public int getSeat() { return seat; }
    public void setSeat(int seat) { this.seat = seat; }
    public boolean isBlock() { return block; }
    public void setBlock(boolean block) { this.block = block; }
    public Long getMagicCardId() { return magicCardId; }
    public void setMagicCardId(Long magicCardId) { this.magicCardId = magicCardId; }
}
