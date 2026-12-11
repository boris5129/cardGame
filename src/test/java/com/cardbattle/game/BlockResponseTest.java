package com.cardbattle.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** 7단계 완료 기준: 막기 시 피해·대상 효과 무효 (5.5 방어 대응) */
class BlockResponseTest {

    private final CardEffectResolver resolver = new CardEffectResolver(new Random(5));

    @Test
    void attackOnPlayerWithBlockCardWaitsForChoice() throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, "장검").hand(1, "방패");
        resolver.play(t.state, t.play(0, "장검", 1));
        assertEquals("RESPONSE", t.state.getPhase());
        assertEquals(Set.of(1), t.state.getResponses().keySet());
        assertEquals(50, t.p(1).getHp());
        assertEquals(0, t.state.getCurrentSeat());  // 아직 턴이 넘어가지 않는다
    }

    @Test
    void attackOnPlayerWithoutBlockCardAppliesImmediately() throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, "장검").hand(1, "창").hand(2, "방패");
        resolver.play(t.state, t.play(0, "장검", 1));
        assertEquals("TURN", t.state.getPhase());
        assertEquals(38, t.p(1).getHp());
    }

    @Test
    void blockNullifiesDamageAndKeepsShield() throws Exception {
        TestGame t = TestGame.of(3, 50).shield(1, 4).hand(0, "장검").hand(1, "방패", "창");
        resolver.play(t.state, t.play(0, "장검", 1));
        resolver.respond(t.state, t.block(1));
        assertEquals(50, t.p(1).getHp());
        assertEquals(4, t.p(1).getShield());
        assertFalse(t.has(1, "방패"));
        assertEquals("TURN", t.state.getPhase());
        assertEquals(1, t.state.getCurrentSeat());
        assertEquals(5, t.handOf(0).size());  // 드로우는 공격한 사람
        assertNull(t.state.getPending());
    }

    @Test
    void takeAppliesDamage() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "장검").hand(1, "방패");
        resolver.play(t.state, t.play(0, "장검", 1));
        resolver.respond(t.state, t.take(1));
        assertEquals(38, t.p(1).getHp());
        assertTrue(t.has(1, "방패"));
    }

    @Test
    void blockedDrainGivesNoHealAndBlockedBurnDiscardsNothing() throws Exception {
        TestGame t = TestGame.of(2, 50).hp(0, 20).hand(0, "약탈", "불태우기").hand(1, "방패", "창", "도끼");
        resolver.play(t.state, t.play(0, "약탈", 1, "불태우기"));
        resolver.respond(t.state, t.block(1));
        assertEquals(20, t.p(0).getHp());
        assertEquals(50, t.p(1).getHp());
        assertEquals(2, t.handOf(1).size());  // 방패만 빠짐
    }

    @Test
    void reverseAndBindStillApplyWhenBlocked() throws Exception {
        TestGame t = TestGame.of(4, 50).hand(0, "회오리", "속박").hand(1, "방패");
        resolver.play(t.state, t.play(0, "회오리", 1, "속박"));
        resolver.respond(t.state, t.block(1));
        assertEquals(-1, t.state.getDirection());
        assertEquals(2, t.state.getCurrentSeat());  // 반시계 3을 건너뛰고 2
    }

    @Test
    void steelShieldDrawsOneCardAndIsUsedFirst() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "장검").hand(1, "방패", "강철 방패");
        resolver.play(t.state, t.play(0, "장검", 1));
        resolver.respond(t.state, t.block(1));
        assertFalse(t.has(1, "강철 방패"));
        assertTrue(t.has(1, "방패"));
        assertEquals(2, t.handOf(1).size());  // 방패 + 드로우 1장
    }

    @Test
    void reflectReturnsBlockedDamageToAttacker() throws Exception {
        TestGame t = TestGame.of(2, 50).shield(0, 2).hand(0, "대검").hand(1, "방패", "피해반사");
        resolver.play(t.state, t.play(0, "대검", 1));
        resolver.respond(t.state, t.block(1, "피해반사"));
        assertEquals(50, t.p(1).getHp());
        assertEquals(0, t.p(0).getShield());     // 반사 피해도 실드가 먼저 흡수
        assertEquals(50 - 14, t.p(0).getHp());
    }

    @Test
    void reflectCanKillAttacker() throws Exception {
        TestGame t = TestGame.of(3, 50).hp(0, 10).hand(0, "대검").hand(1, "방패", "피해반사");
        resolver.play(t.state, t.play(0, "대검", 1));
        resolver.respond(t.state, t.block(1, "피해반사"));
        assertFalse(t.p(0).isAlive());
        assertEquals(3, t.p(0).getRankNo());
    }

    @Test
    void defenseUpWithBlockGivesShield() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "대검").hand(1, "방패", "방어력 강화 (중)");
        resolver.play(t.state, t.play(0, "대검", 1));
        resolver.respond(t.state, t.block(1, "방어력 강화 (중)"));
        assertEquals(4, t.p(1).getShield());
        assertEquals(50, t.p(1).getHp());
    }

    @Test
    void respondRejectsInvalidRequests() throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, "장검").hand(1, "방패", "공격력 강화 (소)").hand(2, "방패");
        resolver.play(t.state, t.play(0, "장검", 1));
        assertThrows(RuleException.class, () -> resolver.respond(t.state, t.block(2)));          // 대상 아님
        assertThrows(RuleException.class, () -> resolver.respond(t.state, t.block(1, "공격력 강화 (소)")));  // 공격 마법
        // 대기 중에는 카드를 낼 수 없다
        TestGame t2 = TestGame.of(2, 50).hand(0, "장검", "단검").hand(1, "방패");
        resolver.play(t2.state, t2.play(0, "장검", 1));
        assertThrows(RuleException.class, () -> resolver.play(t2.state, t2.play(0, "단검", 1)));
    }

    @Test
    void aoeAppliesOnlyAfterEveryoneResponded() throws Exception {
        TestGame t = TestGame.of(4, 50).hand(0, "폭풍").hand(1, "방패").hand(2, "방패").hand(3, "창");
        resolver.play(t.state, t.play(0, "폭풍", null));
        assertEquals(Set.of(1, 2), t.state.getResponses().keySet());
        assertEquals(50, t.p(3).getHp());          // 막기 카드 없는 사람도 일괄 적용을 기다린다
        resolver.respond(t.state, t.block(1));
        assertEquals("RESPONSE", t.state.getPhase());
        assertEquals(50, t.p(3).getHp());
        resolver.respond(t.state, t.take(2));
        assertEquals(50, t.p(1).getHp());
        assertEquals(44, t.p(2).getHp());
        assertEquals(44, t.p(3).getHp());
        assertEquals("TURN", t.state.getPhase());
    }

    @Test
    void reflectInAoeHitsAttackerPerReflector() throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, "폭풍").hand(1, "방패", "피해반사").hand(2, "방패", "피해반사");
        resolver.play(t.state, t.play(0, "폭풍", null));
        resolver.respond(t.state, t.block(1, "피해반사"));
        resolver.respond(t.state, t.block(2, "피해반사"));
        assertEquals(50 - 12, t.p(0).getHp());
    }

    @Test
    void guardedTargetGetsNoChoiceAndKeepsBlockCard() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "장검").hand(1, "방패");
        t.p(1).setGuard(true);
        resolver.play(t.state, t.play(0, "장검", 1));
        assertEquals("TURN", t.state.getPhase());
        assertEquals(50, t.p(1).getHp());
        assertFalse(t.p(1).isGuard());
        assertTrue(t.has(1, "방패"));
    }
}
