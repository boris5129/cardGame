package com.cardbattle.game;

/** 카드 제출 요청 (/game/play). id는 모두 game_card_id다. */
public class PlayRequest {

    private int seat;
    private long mainCardId;
    private Integer targetSeat;
    private Long magicCardId;
    private Long swapCardId;     // 카드 교환일 때 내가 줄 카드
    private boolean useGod;
    private Integer godTargetSeat;

    public int getSeat() { return seat; }
    public void setSeat(int seat) { this.seat = seat; }
    public long getMainCardId() { return mainCardId; }
    public void setMainCardId(long mainCardId) { this.mainCardId = mainCardId; }
    public Integer getTargetSeat() { return targetSeat; }
    public void setTargetSeat(Integer targetSeat) { this.targetSeat = targetSeat; }
    public Long getMagicCardId() { return magicCardId; }
    public void setMagicCardId(Long magicCardId) { this.magicCardId = magicCardId; }
    public Long getSwapCardId() { return swapCardId; }
    public void setSwapCardId(Long swapCardId) { this.swapCardId = swapCardId; }
    public boolean isUseGod() { return useGod; }
    public void setUseGod(boolean useGod) { this.useGod = useGod; }
    public Integer getGodTargetSeat() { return godTargetSeat; }
    public void setGodTargetSeat(Integer godTargetSeat) { this.godTargetSeat = godTargetSeat; }
}
