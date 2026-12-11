package com.cardbattle.game;

/** 게임 규칙 위반. 메시지는 화면에 그대로 보여 줄 수 있는 문장으로 쓴다. */
public class RuleException extends Exception {

    private static final long serialVersionUID = 1L;

    public RuleException(String message) {
        super(message);
    }
}
