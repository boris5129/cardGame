package com.cardbattle.game;

/** 신(속성) 6종 (CLAUDE.md 5.4). 이름은 rooms/game_players의 ENUM 값과 같다. */
public enum God {
    FIRE("화염의 신"),
    WATER("물의 신"),
    EARTH("땅의 신"),
    WIND("바람의 신"),
    LIGHT("빛의 신"),
    DARK("어둠의 신");

    private final String displayName;

    God(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    /** 문자열을 신으로 바꾼다. 맞는 신이 없으면 null. */
    public static God parse(String value) {
        if (value == null) {
            return null;
        }
        for (God g : values()) {
            if (g.name().equals(value)) {
                return g;
            }
        }
        return null;
    }
}
