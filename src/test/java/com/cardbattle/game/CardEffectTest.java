package com.cardbattle.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 7단계 완료 기준: 공격·방어·치유 카드 효과, 실드 우선 흡수·최대 10, 치유 최대 HP 제한 */
class CardEffectTest {

    private final CardEffectResolver resolver = new CardEffectResolver(new Random(7));

    // ---------- 공격 ----------

    @ParameterizedTest
    @CsvSource({"단검,8", "창,10", "장검,12", "도끼,14", "대검,16", "약탈,8", "회오리,8"})
    void singleAttackDealsPowerDamage(String weapon, int damage) throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, weapon);
        resolver.play(t.state, t.play(0, weapon, 1));
        assertEquals(50 - damage, t.p(1).getHp());
        assertEquals(50, t.p(2).getHp());
    }

    @ParameterizedTest
    @CsvSource({"99,16,32", "20,16,6", "20,4,2", "30,3,2"})
    void powerIsScaledByStartHp(int startHp, int power, int expected) {
        assertEquals(expected, GameConfig.scale(power, startHp));
    }

    @Test
    void scaledPowerIsAtLeastOneAndZeroStaysZero() {
        assertEquals(1, GameConfig.scale(2, 20));
        assertEquals(0, GameConfig.scale(0, 99));
    }

    @Test
    void attackDamageIsScaledInGame() throws Exception {
        TestGame t = TestGame.of(2, 99).hand(0, "대검");
        resolver.play(t.state, t.play(0, "대검", 1));
        assertEquals(99 - 32, t.p(1).getHp());
    }

    @Test
    void shieldAbsorbsDamageFirst() throws Exception {
        TestGame t = TestGame.of(2, 50).shield(1, 5).hand(0, "장검");
        resolver.play(t.state, t.play(0, "장검", 1));
        assertEquals(0, t.p(1).getShield());
        assertEquals(50 - 7, t.p(1).getHp());
    }

    @Test
    void shieldLargerThanDamageKeepsRemainder() throws Exception {
        TestGame t = TestGame.of(2, 50).shield(1, 10).hand(0, "단검");
        resolver.play(t.state, t.play(0, "단검", 1));
        assertEquals(2, t.p(1).getShield());
        assertEquals(50, t.p(1).getHp());
    }

    @Test
    void aoeHitsAllOtherAlivePlayers() throws Exception {
        TestGame t = TestGame.of(4, 50).dead(3).hand(0, "폭풍");
        resolver.play(t.state, t.play(0, "폭풍", null));
        assertEquals(50, t.p(0).getHp());
        assertEquals(44, t.p(1).getHp());
        assertEquals(44, t.p(2).getHp());
        assertEquals(0, t.p(3).getHp());
    }

    @Test
    void arrowRainIsWeakerAoe() throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, "화살비");
        resolver.play(t.state, t.play(0, "화살비", null));
        assertEquals(46, t.p(1).getHp());
        assertEquals(46, t.p(2).getHp());
    }

    @Test
    void drainHealsOnlyHpActuallyLost() throws Exception {
        TestGame t = TestGame.of(2, 50).hp(0, 30).shield(1, 3).hand(0, "약탈");
        resolver.play(t.state, t.play(0, "약탈", 1));
        assertEquals(50 - 5, t.p(1).getHp());  // 실드 3 흡수, HP 5 감소
        assertEquals(35, t.p(0).getHp());      // 깎인 HP 5만큼만 회복
    }

    @Test
    void drainCannotExceedMaxHp() throws Exception {
        TestGame t = TestGame.of(2, 50).hp(0, 47).hand(0, "약탈");
        resolver.play(t.state, t.play(0, "약탈", 1));
        assertEquals(50, t.p(0).getHp());
    }

    @Test
    void whirlwindReversesDirection() throws Exception {
        TestGame t = TestGame.of(4, 50).hand(0, "회오리");
        resolver.play(t.state, t.play(0, "회오리", 1));
        assertEquals(-1, t.state.getDirection());
        assertEquals(3, t.state.getCurrentSeat());  // 0 → 반시계로 3
    }

    @Test
    void attackRejectsSelfDeadOrMissingTarget() {
        TestGame t = TestGame.of(3, 50).dead(2).hand(0, "단검");
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "단검", 0)));
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "단검", 2)));
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "단검", null)));
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "단검", 9)));
    }

    @Test
    void playRejectsNotMyTurnAndCardNotInHand() {
        TestGame t = TestGame.of(3, 50).hand(0, "단검").hand(1, "창");
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(1, "창", 0)));
        PlayRequest r = t.play(0, "단검", 1);
        r.setMainCardId(99_999L);
        assertThrows(RuleException.class, () -> resolver.play(t.state, r));
    }

    // ---------- 방어 ----------

    @ParameterizedTest
    @CsvSource({"가죽 갑옷,3", "쇠 갑옷,5", "판금 갑옷,8"})
    void armorGivesShield(String armor, int shield) throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, armor);
        resolver.play(t.state, t.play(0, armor, null));
        assertEquals(shield, t.p(0).getShield());
    }

    @Test
    void shieldIsCappedAtTen() throws Exception {
        TestGame t = TestGame.of(2, 50).shield(0, 7).hand(0, "판금 갑옷");
        resolver.play(t.state, t.play(0, "판금 갑옷", null));
        assertEquals(10, t.p(0).getShield());
    }

    @Test
    void shieldCapIsNotScaled() throws Exception {
        TestGame t = TestGame.of(2, 99).hand(0, "판금 갑옷");  // 8 → 16으로 보정돼도 최대 10
        resolver.play(t.state, t.play(0, "판금 갑옷", null));
        assertEquals(10, t.p(0).getShield());
    }

    @Test
    void blockCardsCannotBePlayedOnOwnTurn() {
        TestGame t = TestGame.of(2, 50).hand(0, "방패", "강철 방패", "단검");
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "방패", null)));
        assertThrows(RuleException.class, () -> resolver.play(t.state, t.play(0, "강철 방패", null)));
    }

    // ---------- 치유 ----------

    @ParameterizedTest
    @CsvSource({"붕대,6", "치유,10", "성수,15"})
    void healRestoresHp(String heal, int amount) throws Exception {
        TestGame t = TestGame.of(2, 50).hp(0, 20).hand(0, heal);
        resolver.play(t.state, t.play(0, heal, null));
        assertEquals(20 + amount, t.p(0).getHp());
    }

    @Test
    void healCannotExceedMaxHpButCanBePlayedAtFullHp() throws Exception {
        TestGame t = TestGame.of(2, 50).hp(0, 45).hand(0, "성수");
        resolver.play(t.state, t.play(0, "성수", null));
        assertEquals(50, t.p(0).getHp());
        TestGame full = TestGame.of(2, 50).hand(0, "붕대");
        resolver.play(full.state, full.play(0, "붕대", null));
        assertEquals(50, full.p(0).getHp());
    }

    // ---------- 드로우와 턴 진행 ----------

    @Test
    void playerDrawsUpToFiveAndTurnAdvances() throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, "단검", "창").hand(1, "창");
        resolver.play(t.state, t.play(0, "단검", 1));
        assertEquals(5, t.handOf(0).size());
        assertEquals(1, t.handOf(1).size());  // 낸 사람만 드로우
        assertEquals(1, t.state.getCurrentSeat());
        assertEquals(2, t.state.getTurnNo());
        assertTrue(t.state.getDiscard().stream().anyMatch(c -> c.card().getName().equals("단검")));
    }

    @Test
    void emptyDeckIsRebuiltFromShuffledDiscard() throws Exception {
        TestGame t = TestGame.of(2, 50).emptyDeck().hand(0, "단검").hand(1, "창");   // 1번이 턴 시작 보충을 하지 않도록
        for (int i = 0; i < 6; i++) {
            t.state.getDiscard().add(t.instance("창"));
        }
        resolver.play(t.state, t.play(0, "단검", 1));
        assertEquals(5, t.handOf(0).size());
        assertEquals(2, t.state.getDeck().size());   // 버린 더미 7장(창 6 + 단검) → 덱, 5장 뽑고 2장 남음
        assertEquals(0, t.state.getDiscard().size());
    }

    @Test
    void drawStopsWhenDeckAndDiscardAreEmpty() throws Exception {
        TestGame t = TestGame.of(2, 50).emptyDeck().hand(0, "단검", "창");
        resolver.play(t.state, t.play(0, "단검", 1));
        // 버린 더미의 단검 1장만 다시 뽑을 수 있다
        assertEquals(2, t.handOf(0).size());
    }

    @Test
    void playerWithEmptyHandDrawsFiveAtTurnStart() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "단검");
        resolver.play(t.state, t.play(0, "단검", 1));
        assertEquals(1, t.state.getCurrentSeat());
        assertEquals(5, t.handOf(1).size());
    }

    // ---------- 낼 수 있는 메인 카드가 없을 때 ----------

    @Test
    void discardAndPassOnlyWhenNoMainCard() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "방패", "관통");
        resolver.discardAndPass(t.state, 0, t.id(0, "관통"));
        assertFalse(t.has(0, "관통"));
        assertEquals(1, t.handOf(0).size());  // 카드를 "낸" 것이 아니므로 드로우하지 않는다
        assertEquals(1, t.state.getCurrentSeat());

        TestGame t2 = TestGame.of(2, 50).hand(0, "방패", "단검");
        assertThrows(RuleException.class, () -> resolver.discardAndPass(t2.state, 0, t2.id(0, "방패")));
    }
}
