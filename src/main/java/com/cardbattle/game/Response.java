package com.cardbattle.game;

/** 방어 선택 대상 한 명의 선택 (game_responses 한 행). magic은 막기와 함께 낸 방어 마법. */
public class Response {

    public static final String WAITING = "WAITING";
    public static final String BLOCK = "BLOCK";
    public static final String TAKE = "TAKE";

    private String choice = WAITING;
    private CardInstance magic;

    public String getChoice() { return choice; }
    public void setChoice(String choice) { this.choice = choice; }
    public CardInstance getMagic() { return magic; }
    public void setMagic(CardInstance magic) { this.magic = magic; }
}
