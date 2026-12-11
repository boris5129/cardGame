package com.cardbattle.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

/** 7단계 완료 기준: 마법 13종과 메인 카드 짝 규칙 (5.3 마법 카드 세부 규칙) */
class MagicCardTest {

    private final CardEffectResolver resolver = new CardEffectResolver(new Random(11));

    // ---------- 짝 규칙 ----------

    @Test
    void magicCannotBePlayedAlone() {
        TestGame t = TestGame.of(2, 50).hand(0, "공격력 강화 (소)", "관통");
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "공격력 강화 (소)", 1)));
    }

    @Test
    void wrongPairIsRejected() {
        TestGame t = TestGame.of(2, 50).hand(0, "가죽 갑옷", "단검", "붕대",
                "공격력 강화 (소)", "방어력 강화 (소)", "관통", "피해반사");
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "가죽 갑옷", null, "공격력 강화 (소)")));
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "단검", 1, "방어력 강화 (소)")));
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "붕대", null, "관통")));
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "붕대", null, "방어력 강화 (소)")));
        // 피해반사는 막기 카드와만 (자기 턴에는 낼 수 없음)
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "가죽 갑옷", null, "피해반사")));
    }

    @Test
    void magicMustBeInHandAndDifferentFromMain() {
        TestGame t = TestGame.of(2, 50).hand(0, "단검");
        PlayRequest r = t.play(0, "단검", 1);
        r.setMagicCardId(r.getMainCardId());
        assertThrows(RuleException.class, () -> resolver.play(t.state, r));
        r.setMagicCardId(12_345L);
        assertThrows(RuleException.class, () -> resolver.play(t.state, r));
    }

    // ---------- 강화 ----------

    @Test
    void attackUpAddsDamage() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "단검", "공격력 강화 (대)");
        resolver.play(t.state, t.play(0, "단검", 1, "공격력 강화 (대)"));
        assertEquals(50 - 18, t.p(1).getHp());
    }

    @Test
    void attackUpWithAoeAddsHalfRoundedDownMinOne() throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, "폭풍", "공격력 강화 (소)");
        resolver.play(t.state, t.play(0, "폭풍", null, "공격력 강화 (소)"));
        assertEquals(50 - 7, t.p(1).getHp());  // 6 + 3/2=1
        assertEquals(50 - 7, t.p(2).getHp());
        TestGame t2 = TestGame.of(3, 50).hand(0, "화살비", "공격력 강화 (대)");
        resolver.play(t2.state, t2.play(0, "화살비", null, "공격력 강화 (대)"));
        assertEquals(50 - 9, t2.p(1).getHp());  // 4 + 10/2=5
    }

    @Test
    void defenseUpAddsShieldWithArmorUpToTen() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "가죽 갑옷", "방어력 강화 (중)");
        resolver.play(t.state, t.play(0, "가죽 갑옷", null, "방어력 강화 (중)"));
        assertEquals(7, t.p(0).getShield());
        TestGame t2 = TestGame.of(2, 50).hand(0, "판금 갑옷", "방어력 강화 (대)");
        resolver.play(t2.state, t2.play(0, "판금 갑옷", null, "방어력 강화 (대)"));
        assertEquals(10, t2.p(0).getShield());
    }

    @Test
    void magicAndMainBothGoToDiscard() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "단검", "공격력 강화 (소)");
        resolver.play(t.state, t.play(0, "단검", 1, "공격력 강화 (소)"));
        assertEquals(2, t.state.getDiscard().size());
    }

    // ---------- 관통 ----------

    @Test
    void pierceSkipsBlockChoiceButShieldStillAbsorbs() throws Exception {
        TestGame t = TestGame.of(2, 50).shield(1, 4).hand(0, "장검", "관통").hand(1, "방패");
        resolver.play(t.state, t.play(0, "장검", 1, "관통"));
        assertEquals("TURN", t.state.getPhase());
        assertEquals(0, t.p(1).getShield());
        assertEquals(50 - 8, t.p(1).getHp());
        assertTrue(t.has(1, "방패"));
    }

    @Test
    void pierceIgnoresLightGuard() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "단검", "관통");
        t.p(1).setGuard(true);
        resolver.play(t.state, t.play(0, "단검", 1, "관통"));
        assertEquals(42, t.p(1).getHp());
        assertTrue(t.p(1).isGuard());  // 수호는 소모되지 않는다
    }

    // ---------- 불태우기 ----------

    @Test
    void burnDiscardsTwoRandomCardsFromTarget() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "단검", "불태우기").hand(1, "창", "도끼", "붕대");
        resolver.play(t.state, t.play(0, "단검", 1, "불태우기"));
        assertEquals(1, t.handOf(1).size());
        assertEquals(42, t.p(1).getHp());
    }

    @Test
    void burnWithOneCardDiscardsOnlyThatCard() throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, "단검", "불태우기").hand(1, "창").hand(2, "창");
        resolver.play(t.state, t.play(0, "단검", 2, "불태우기"));
        assertEquals(0, t.handOf(2).size());
    }

    @Test
    void burnRejectedForEmptyHandTargetOrAoe() {
        TestGame t = TestGame.of(3, 50).hand(0, "단검", "폭풍", "불태우기").hand(2, "창");
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "단검", 1, "불태우기")));
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "폭풍", null, "불태우기")));
    }

    // ---------- 속박 ----------

    @Test
    void bindSkipsNextPlayer() throws Exception {
        TestGame t = TestGame.of(4, 50).hand(0, "단검", "속박");
        resolver.play(t.state, t.play(0, "단검", 3, "속박"));
        assertEquals(2, t.state.getCurrentSeat());
    }

    @Test
    void bindInTwoPlayerGameGivesTurnBack() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "단검", "속박");
        resolver.play(t.state, t.play(0, "단검", 1, "속박"));
        assertEquals(0, t.state.getCurrentSeat());
    }

    // ---------- 카드 교환 ----------

    @Test
    void cardSwapExchangesChosenCardWithRandomOpponentCard() throws Exception {
        TestGame t = TestGame.of(2, 50).emptyDeck().hand(0, "붕대", "카드 교환", "대검").hand(1, "성수");
        PlayRequest r = t.play(0, "붕대", null, "카드 교환");
        r.setSwapCardId(t.id(0, "대검"));
        resolver.play(t.state, r);
        assertTrue(t.has(1, "대검"));
        assertFalse(t.has(1, "성수"));
        assertTrue(t.has(0, "성수"));
        assertEquals(1, t.handOf(1).size());
    }

    @Test
    void cardSwapNeedsValidSwapCardAndOpponentWithCards() {
        TestGame t = TestGame.of(2, 50).hand(0, "붕대", "카드 교환", "대검").hand(1, "성수");
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "붕대", null, "카드 교환")));
        PlayRequest same = t.play(0, "붕대", null, "카드 교환");
        same.setSwapCardId(same.getMainCardId());
        assertThrows(RuleException.class, () -> resolver.play(t.state, same));

        TestGame noCards = TestGame.of(2, 50).hand(0, "붕대", "카드 교환", "대검");
        PlayRequest r = noCards.play(0, "붕대", null, "카드 교환");
        r.setSwapCardId(noCards.id(0, "대검"));
        assertThrows(RuleException.class, () -> resolver.play(noCards.state, r));
    }

    // ---------- 체력 교환 ----------

    @Test
    void hpSwapExchangesHpWithRandomOpponentKeepingShield() throws Exception {
        TestGame t = TestGame.of(2, 50).hp(0, 10).hp(1, 40).shield(1, 6).hand(0, "가죽 갑옷", "체력 교환");
        resolver.play(t.state, t.play(0, "가죽 갑옷", null, "체력 교환"));
        assertEquals(40, t.p(0).getHp());
        assertEquals(10, t.p(1).getHp());
        assertEquals(6, t.p(1).getShield());
        assertEquals(3, t.p(0).getShield());
    }

    @Test
    void hpSwapNeverPicksDeadPlayer() throws Exception {
        for (int i = 0; i < 20; i++) {
            TestGame t = TestGame.of(3, 50).hp(0, 5).hp(1, 30).dead(2).hand(0, "붕대", "체력 교환");
            resolver.play(t.state, t.play(0, "붕대", null, "체력 교환"));
            assertEquals(0, t.p(2).getHp());
            // 교환 마법이 먼저: 0번 HP 5 ↔ 1번 HP 30, 그 뒤 붕대 +6
            assertEquals(36, t.p(0).getHp());
            assertEquals(5, t.p(1).getHp());
        }
    }

    // ---------- 신의 재현 ----------

    @Test
    void godRecastRequiresUsedGod() {
        TestGame t = TestGame.of(2, 50).god(0, "WATER").hp(0, 10).hand(0, "붕대", "신의 재현");
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "붕대", null, "신의 재현")));
    }

    @Test
    void godRecastUsesGodSkillAgain() throws Exception {
        TestGame t = TestGame.of(2, 50).god(0, "WATER").hp(0, 10).hand(0, "붕대", "신의 재현");
        t.p(0).setGodUsed(true);
        resolver.play(t.state, t.play(0, "붕대", null, "신의 재현"));
        assertEquals(10 + 6 + 25, t.p(0).getHp());
    }

    @Test
    void godRecastStillNeedsMatchingCardKind() {
        TestGame t = TestGame.of(2, 50).god(0, "WATER").hand(0, "단검", "신의 재현");
        t.p(0).setGodUsed(true);
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "단검", 1, "신의 재현")));
    }
}
