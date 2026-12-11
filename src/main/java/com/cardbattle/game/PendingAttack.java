package com.cardbattle.game;

/**
 * 방어 선택을 기다리는 공격 (phase=RESPONSE). 8단계에서 games.pending_* 컬럼에 저장한다.
 * useGod은 신의 스킬 사용(신의 재현 포함)을 뜻하고, 방어 선택이 끝난 뒤 적용한다.
 */
public class PendingAttack {

    private int attackerSeat;
    private CardInstance card;
    private Integer targetSeat;     // 단일 공격 대상 (폭풍·화살비는 null)
    private CardInstance magic;
    private boolean useGod;
    private Integer godTargetSeat;

    public int getAttackerSeat() { return attackerSeat; }
    public void setAttackerSeat(int attackerSeat) { this.attackerSeat = attackerSeat; }
    public CardInstance getCard() { return card; }
    public void setCard(CardInstance card) { this.card = card; }
    public Integer getTargetSeat() { return targetSeat; }
    public void setTargetSeat(Integer targetSeat) { this.targetSeat = targetSeat; }
    public CardInstance getMagic() { return magic; }
    public void setMagic(CardInstance magic) { this.magic = magic; }
    public boolean isUseGod() { return useGod; }
    public void setUseGod(boolean useGod) { this.useGod = useGod; }
    public Integer getGodTargetSeat() { return godTargetSeat; }
    public void setGodTargetSeat(Integer godTargetSeat) { this.godTargetSeat = godTargetSeat; }
}
