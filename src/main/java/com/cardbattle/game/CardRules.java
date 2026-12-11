package com.cardbattle.game;

import com.cardbattle.dto.CardVO;
import com.cardbattle.dto.GamePlayerVO;

/** 카드 분류와 피해·실드·회복 공통 규칙 (순수 로직) */
public final class CardRules {

    private CardRules() {
    }

    public static boolean isAttack(CardVO c) {
        return "ATTACK".equals(c.getCategory());
    }

    /** 갑옷류: 내 턴에 실드를 얻는 방어 카드 */
    public static boolean isArmor(CardVO c) {
        return "DEFENSE".equals(c.getCategory()) && "SHIELD".equals(c.getEffect());
    }

    /** 막기 카드: 방패, 강철 방패 */
    public static boolean isBlock(CardVO c) {
        return "BLOCK".equals(c.getEffect()) || "BLOCK_DRAW".equals(c.getEffect());
    }

    public static boolean isHeal(CardVO c) {
        return "HEAL".equals(c.getCategory());
    }

    public static boolean isMagic(CardVO c) {
        return "MAGIC".equals(c.getCategory());
    }

    /** 자기 턴에 낼 수 있는 메인 카드: 공격, 갑옷류, 치유 */
    public static boolean isMainCard(CardVO c) {
        return isAttack(c) || isArmor(c) || isHeal(c);
    }

    public static boolean isAliveOther(GameState g, int actorSeat, int seat) {
        return seat >= 0 && seat < g.getPlayers().size() && seat != actorSeat && g.player(seat).isAlive();
    }

    /**
     * 피해를 준다. 실드가 먼저 흡수하고 남은 피해가 HP를 깎는다 (HP는 0 밑으로 내려가지 않음).
     * 실제로 깎인 HP를 돌려준다 (흡혈 회복량).
     */
    public static int damage(GamePlayerVO p, int amount) {
        int absorbed = Math.min(p.getShield(), amount);
        p.setShield(p.getShield() - absorbed);
        int rest = amount - absorbed;
        int before = p.getHp();
        p.setHp(Math.max(0, before - rest));
        return before - p.getHp();
    }

    /** HP를 직접 깎는다 (피로: 실드를 무시) */
    public static void damageIgnoringShield(GamePlayerVO p, int amount) {
        p.setHp(Math.max(0, p.getHp() - amount));
    }

    /** 회복. 최대 HP(시작 HP)를 넘지 못한다. */
    public static void heal(GamePlayerVO p, int amount, int maxHp) {
        p.setHp(Math.min(maxHp, p.getHp() + amount));
    }

    /** 실드 추가. 최대 10을 넘지 못한다. */
    public static void addShield(GamePlayerVO p, int amount) {
        p.setShield(Math.min(GameConfig.SHIELD_MAX, p.getShield() + amount));
    }
}
