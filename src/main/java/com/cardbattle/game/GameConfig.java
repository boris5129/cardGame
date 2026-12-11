package com.cardbattle.game;

/**
 * 규칙 상수 모음 (CLAUDE.md "규칙 상수"). 수치를 바꿀 때는 여기만 고친다.
 * 이후 단계에서 필요한 상수(손패, 제한 시간, 실드 최대 등)는 그 단계에서 추가한다.
 */
public final class GameConfig {

    /** 방 인원 (사람 + 컴퓨터) */
    public static final int MIN_PLAYERS = 2;
    public static final int MAX_PLAYERS = 8;
    /** 사람은 방장 포함 1명 이상 */
    public static final int MIN_HUMANS = 1;
    /** 컴퓨터 수 */
    public static final int MIN_BOTS = 0;
    public static final int MAX_BOTS = 7;

    /** 시작 HP (최대 HP로도 사용) */
    public static final int START_HP_MIN = 20;
    public static final int START_HP_MAX = 99;
    public static final int START_HP_DEFAULT = 50;

    /** 방 제목 최대 길이 (rooms.title VARCHAR(50)) */
    public static final int ROOM_TITLE_MAX = 50;

    /** 손패 장수 */
    public static final int HAND_SIZE = 5;
    /** 턴 제한 시간(초). 시간 초과 자동 처리는 9단계에서 추가한다 */
    public static final int TURN_SECONDS = 15;

    /** 봇 닉네임 접두어 (봇1~봇7) */
    public static final String BOT_NICKNAME_PREFIX = "봇";

    private GameConfig() {
    }
}
