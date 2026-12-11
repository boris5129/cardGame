package com.cardbattle.dto;

/** cards 테이블 1:1 매핑 객체 (카드 마스터) */
public class CardVO {

    private int cardId;
    private String name;
    private String category;    // ATTACK, DEFENSE, HEAL, MAGIC
    private String effect;
    private String pairWith;    // MAGIC만: ATTACK, DEFENSE, ANY
    private String targetType;  // SINGLE, ALL_OTHERS, SELF, NONE
    private int power;
    private int effectValue;
    private String description;

    public int getCardId() { return cardId; }
    public void setCardId(int cardId) { this.cardId = cardId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getEffect() { return effect; }
    public void setEffect(String effect) { this.effect = effect; }
    public String getPairWith() { return pairWith; }
    public void setPairWith(String pairWith) { this.pairWith = pairWith; }
    public String getTargetType() { return targetType; }
    public void setTargetType(String targetType) { this.targetType = targetType; }
    public int getPower() { return power; }
    public void setPower(int power) { this.power = power; }
    public int getEffectValue() { return effectValue; }
    public void setEffectValue(int effectValue) { this.effectValue = effectValue; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
