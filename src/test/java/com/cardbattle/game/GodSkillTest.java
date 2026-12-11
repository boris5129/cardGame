package com.cardbattle.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

/** 7단계 완료 기준: 신 6종 스킬 (1회 제한, 같은 종류 카드와 함께만, 막기 불가, 빛의 수호, 어둠의 흡혈) */
class GodSkillTest {

    private final CardEffectResolver resolver = new CardEffectResolver(new Random(3));

    private PlayRequest withGod(PlayRequest r, Integer godTarget) {
        r.setUseGod(true);
        r.setGodTargetSeat(godTarget);
        return r;
    }

    @Test
    void fireHitsGodTargetEvenIfDifferentFromCardTarget() throws Exception {
        TestGame t = TestGame.of(3, 50).god(0, "FIRE").hand(0, "단검");
        resolver.play(t.state, withGod(t.play(0, "단검", 1), 2));
        assertEquals(42, t.p(1).getHp());
        assertEquals(30, t.p(2).getHp());
        assertTrue(t.p(0).isGodUsed());
    }

    @Test
    void godSkillOnlyOncePerGame() {
        TestGame t = TestGame.of(2, 50).god(0, "FIRE").hand(0, "단검");
        t.p(0).setGodUsed(true);
        assertThrows(RuleException.class, () -> resolver.play(t.state, withGod(t.play(0, "단검", 1), 1)));
    }

    @Test
    void godMustMatchCardKind() {
        TestGame t = TestGame.of(2, 50).god(0, "FIRE").god(1, "WATER").hand(0, "붕대", "가죽 갑옷");
        assertThrows(RuleException.class, () -> resolver.play(t.state, withGod(t.play(0, "붕대", null), 1)));
        assertThrows(RuleException.class, () -> resolver.play(t.state, withGod(t.play(0, "가죽 갑옷", null), 1)));
        TestGame w = TestGame.of(2, 50).god(0, "WATER").hand(0, "단검");
        assertThrows(RuleException.class, () -> resolver.play(w.state, withGod(w.play(0, "단검", 1), null)));
    }

    @Test
    void fireAndDarkNeedAliveOtherTarget() {
        TestGame t = TestGame.of(3, 50).god(0, "DARK").dead(2).hand(0, "단검");
        assertThrows(RuleException.class, () -> resolver.play(t.state, withGod(t.play(0, "단검", 1), null)));
        assertThrows(RuleException.class, () -> resolver.play(t.state, withGod(t.play(0, "단검", 1), 0)));
        assertThrows(RuleException.class, () -> resolver.play(t.state, withGod(t.play(0, "단검", 1), 2)));
    }

    @Test
    void waterHealsCappedAtMaxHp() throws Exception {
        TestGame t = TestGame.of(2, 50).god(0, "WATER").hp(0, 10).hand(0, "가죽 갑옷");
        resolver.play(t.state, withGod(t.play(0, "가죽 갑옷", null), null));
        assertEquals(35, t.p(0).getHp());
        TestGame full = TestGame.of(2, 50).god(0, "WATER").hp(0, 40).hand(0, "붕대");
        resolver.play(full.state, withGod(full.play(0, "붕대", null), null));
        assertEquals(50, full.p(0).getHp());
    }

    @Test
    void earthGivesShieldUpToTen() throws Exception {
        TestGame t = TestGame.of(2, 50).god(0, "EARTH").hand(0, "가죽 갑옷");
        resolver.play(t.state, withGod(t.play(0, "가죽 갑옷", null), null));
        assertEquals(10, t.p(0).getShield());
    }

    @Test
    void windHitsAllOthers() throws Exception {
        TestGame t = TestGame.of(3, 50).god(0, "WIND").hand(0, "단검");
        resolver.play(t.state, withGod(t.play(0, "단검", 1), null));
        assertEquals(50 - 8 - 8, t.p(1).getHp());
        assertEquals(42, t.p(2).getHp());
        assertEquals(50, t.p(0).getHp());
    }

    @Test
    void darkDrainsHpActuallyLost() throws Exception {
        TestGame t = TestGame.of(2, 50).god(0, "DARK").hp(0, 20).shield(1, 0).hand(0, "단검");
        resolver.play(t.state, withGod(t.play(0, "단검", 1), 1));
        assertEquals(50 - 8 - 12, t.p(1).getHp());
        assertEquals(32, t.p(0).getHp());
    }

    @Test
    void darkDoesNotHealShieldAbsorbedDamage() throws Exception {
        TestGame t = TestGame.of(2, 50).god(0, "DARK").hp(0, 20).shield(1, 10).hand(0, "치유");
        // 어둠은 공격 신이라 치유 카드와 함께 쓸 수 없다
        assertThrows(RuleException.class, () -> resolver.play(t.state, withGod(t.play(0, "치유", null), 1)));
        TestGame t2 = TestGame.of(3, 50).god(0, "DARK").hp(0, 20).shield(2, 10).hand(0, "단검");
        resolver.play(t2.state, withGod(t2.play(0, "단검", 1), 2));
        assertEquals(0, t2.p(2).getShield());
        assertEquals(48, t2.p(2).getHp());   // 피해 12 중 실드가 10 흡수, HP는 2만 감소
        assertEquals(22, t2.p(0).getHp());   // 실제로 깎인 2만 회복
    }

    @Test
    void lightGuardNullifiesNextAttackOnceThenDisappears() throws Exception {
        TestGame t = TestGame.of(2, 50).god(0, "LIGHT").hand(0, "가죽 갑옷").hand(1, "대검", "단검");
        resolver.play(t.state, withGod(t.play(0, "가죽 갑옷", null), null));
        assertTrue(t.p(0).isGuard());
        resolver.play(t.state, t.play(1, "대검", 0));
        assertEquals(50, t.p(0).getHp());
        assertEquals(3, t.p(0).getShield());  // 실드도 줄지 않는다
        assertFalse(t.p(0).isGuard());
    }

    @Test
    void guardDoesNotStopGodSkill() throws Exception {
        TestGame t = TestGame.of(2, 50).god(1, "FIRE").hand(1, "단검").hand(0, "붕대");
        t.p(0).setGuard(true);
        t.state.setCurrentSeat(1);
        resolver.play(t.state, withGod(t.play(1, "단검", 0), 0));
        assertEquals(30, t.p(0).getHp());  // 단검은 수호가 무효, 화염 20은 그대로
        assertFalse(t.p(0).isGuard());
    }

    @Test
    void godSkillAppliesEvenIfCardIsBlocked() throws Exception {
        TestGame t = TestGame.of(2, 50).god(0, "FIRE").hand(0, "단검").hand(1, "방패");
        resolver.play(t.state, withGod(t.play(0, "단검", 1), 1));
        assertEquals("RESPONSE", t.state.getPhase());
        assertEquals(50, t.p(1).getHp());  // 신의 스킬은 방어 선택이 끝난 뒤
        resolver.respond(t.state, t.block(1));
        assertEquals(30, t.p(1).getHp());
        assertTrue(t.p(0).isGodUsed());
    }

    @Test
    void godTargetKilledByCardCancelsSkillWithoutConsuming() throws Exception {
        TestGame t = TestGame.of(3, 50).god(0, "FIRE").hp(1, 5).hand(0, "단검");
        resolver.play(t.state, withGod(t.play(0, "단검", 1), 1));
        assertFalse(t.p(1).isAlive());
        assertFalse(t.p(0).isGodUsed());
        assertEquals(50, t.p(2).getHp());
    }

    @Test
    void godDamageIsScaledByStartHp() throws Exception {
        TestGame t = TestGame.of(2, 99).god(0, "FIRE").hand(0, "단검");
        resolver.play(t.state, withGod(t.play(0, "단검", 1), 1));
        assertEquals(99 - 16 - 40, t.p(1).getHp());
    }
}
