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

    /** 방어 선택 제한 시간(초) */
    public static final int RESPONSE_SECONDS = 15;

    /** 시간 초과 확인 주기(초) */
    public static final int TIMEOUT_CHECK_SECONDS = 1;

    /** 봇 턴 지연: 1~2초 (5.10) */
    public static final int BOT_TURN_DELAY_MIN_MS = 1000;
    public static final int BOT_TURN_DELAY_MAX_MS = 2000;
    /** 봇 방어 선택 지연: 1초 */
    public static final int BOT_RESPONSE_DELAY_MS = 1000;

    /** 폴링이 이 시간(초) 넘게 없으면 이탈 (5.9) */
    public static final int POLL_TIMEOUT_SECONDS = 20;
    /** 자기 턴 시간 초과가 연속 이 횟수면 이탈 (5.9) */
    public static final int MAX_CONSECUTIVE_TIMEOUTS = 3;
    /** 실드 최대치 (시작 HP 보정을 하지 않는다) */
    public static final int SHIELD_MAX = 10;

    /** 카드·신·피로 수치의 기준 시작 HP. 시작 HP가 다르면 round(수치 × 시작HP ÷ 50), 최소 1로 보정한다 */
    public static final int SCALE_BASE_HP = 50;

    /** 피로: 시작 인원 × 8턴을 넘으면 시작, 기본 피해 3(보정), 한 바퀴마다 +1(보정 안 함) */
    public static final int FATIGUE_TURNS_PER_PLAYER = 8;
    public static final int FATIGUE_BASE_DAMAGE = 3;
    public static final int FATIGUE_STEP = 1;

    /** 신의 스킬 수치 (시작 HP 50 기준, 5.4 표) */
    public static final int GOD_FIRE_DAMAGE = 20;
    public static final int GOD_WATER_HEAL = 25;
    public static final int GOD_EARTH_SHIELD = 10;
    public static final int GOD_WIND_DAMAGE = 8;
    public static final int GOD_DARK_DAMAGE = 12;

    /** 봇 닉네임 접두어 (봇1~봇7) */
    public static final String BOT_NICKNAME_PREFIX = "봇";

    private GameConfig() {
    }

    /** 시작 HP 보정: round(value × startHp ÷ 50), 0은 0, 그 외는 최소 1 */
    public static int scale(int value, int startHp) {
        if (value <= 0) {
            return 0;
        }
        return Math.max(1, (int) Math.round(value * (double) startHp / SCALE_BASE_HP));
    }
}
