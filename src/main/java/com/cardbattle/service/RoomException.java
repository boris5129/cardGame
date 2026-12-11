package com.cardbattle.service;

/** 방 규칙 위반. 메시지는 화면에 그대로 보여 줄 수 있는 문장으로 쓴다. */
public class RoomException extends Exception {

    private static final long serialVersionUID = 1L;

    public RoomException(String message) {
        super(message);
    }
}
