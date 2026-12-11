package com.cardbattle.service;

/** 게임 규칙 위반이나 권한 없음. 메시지는 화면에 그대로 보여 줄 수 있는 문장으로 쓴다. */
public class GameException extends Exception {

    private static final long serialVersionUID = 1L;

    public GameException(String message) {
        super(message);
    }
}
