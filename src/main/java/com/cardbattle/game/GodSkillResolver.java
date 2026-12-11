package com.cardbattle.game;

import com.cardbattle.dto.CardVO;
import com.cardbattle.dto.GamePlayerVO;

/**
 * 신(FIRE/WATER/EARTH/WIND/LIGHT/DARK)의 스킬 (5.4, 순수 로직).
 * 같은 종류의 카드와 함께만 쓰고, 막기 카드나 빛의 수호로 막을 수 없다. 실드는 일반 피해처럼 먼저 흡수한다.
 */
public class GodSkillResolver {

    /** 신과 함께 낸 메인 카드의 종류가 맞는가: 공격 신은 공격 카드, 회복·방어 신은 갑옷류·치유 카드 */
    public boolean matches(God god, CardVO main) {
        return switch (god) {
            case FIRE, WIND, DARK -> CardRules.isAttack(main);
            case WATER, EARTH, LIGHT -> CardRules.isArmor(main) || CardRules.isHeal(main);
        };
    }

    /** 대상을 골라야 하는 신인가 (화염, 어둠) */
    public boolean needsTarget(God god) {
        return god == God.FIRE || god == God.DARK;
    }

    /** 신의 스킬 사용 검증: 종류 짝과 대상 */
    public void validate(GameState g, int actorSeat, CardVO main, Integer godTarget) throws RuleException {
        God god = God.parse(g.player(actorSeat).getGod());
        if (god == null) {
            throw new RuleException("신이 정해지지 않았습니다.");
        }
        if (!matches(god, main)) {
            throw new RuleException(god.getDisplayName() + "의 힘은 이 카드와 함께 쓸 수 없습니다.");
        }
        if (needsTarget(god)) {
            if (godTarget == null || !CardRules.isAliveOther(g, actorSeat, godTarget)) {
                throw new RuleException("신의 스킬 대상을 올바르게 골라 주세요.");
            }
        }
    }

    /**
     * 스킬을 적용한다. 대상이 필요한 신인데 대상이 이미 탈락했으면 취소하고 false를 돌려준다 (소모하지 않음).
     */
    public boolean apply(GameState g, int actorSeat, Integer godTarget) {
        GamePlayerVO actor = g.player(actorSeat);
        God god = God.parse(actor.getGod());
        int hp = g.getStartHp();
        if (needsTarget(god) && (godTarget == null || !g.player(godTarget).isAlive())) {
            g.getLogs().add(actor.getNickname() + "의 " + god.getDisplayName() + " 스킬은 대상이 없어 취소되었습니다.");
            return false;
        }
        switch (god) {
            case FIRE -> {
                GamePlayerVO target = g.player(godTarget);
                CardRules.damage(target, GameConfig.scale(GameConfig.GOD_FIRE_DAMAGE, hp));
                g.getLogs().add(actor.getNickname() + "의 화염의 신: " + target.getNickname() + "에게 큰 피해");
            }
            case WATER -> {
                CardRules.heal(actor, GameConfig.scale(GameConfig.GOD_WATER_HEAL, hp), hp);
                g.getLogs().add(actor.getNickname() + "의 물의 신: 치유");
            }
            case EARTH -> {
                CardRules.addShield(actor, GameConfig.scale(GameConfig.GOD_EARTH_SHIELD, hp));
                g.getLogs().add(actor.getNickname() + "의 땅의 신: 실드");
            }
            case WIND -> {
                int dmg = GameConfig.scale(GameConfig.GOD_WIND_DAMAGE, hp);
                for (GamePlayerVO p : g.getPlayers()) {
                    if (p.isAlive() && p.getSeatNo() != actorSeat) {
                        CardRules.damage(p, dmg);
                    }
                }
                g.getLogs().add(actor.getNickname() + "의 바람의 신: 전체 공격");
            }
            case LIGHT -> {
                actor.setGuard(true);
                g.getLogs().add(actor.getNickname() + "의 빛의 신: 수호");
            }
            case DARK -> {
                GamePlayerVO target = g.player(godTarget);
                int lost = CardRules.damage(target, GameConfig.scale(GameConfig.GOD_DARK_DAMAGE, hp));
                CardRules.heal(actor, lost, hp);
                g.getLogs().add(actor.getNickname() + "의 어둠의 신: " + target.getNickname() + "의 체력 흡수");
            }
        }
        actor.setGodUsed(true);
        return true;
    }
}
