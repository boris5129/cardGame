package com.cardbattle.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

/** 10단계: 봇 판단 (5.10). 결정은 실제 규칙 처리(CardEffectResolver)를 통과해야 한다. */
class BotStrategyTest {

    private final BotStrategy bot = new BotStrategy(new Random(3));
    private final CardEffectResolver resolver = new CardEffectResolver(new Random(5));

    private static String name(TestGame t, int seat, Long gameCardId) {
        if (gameCardId == null) {
            return null;
        }
        return t.state.hand(seat).stream().filter(c -> c.gameCardId() == gameCardId)
                .findFirst().map(c -> c.card().getName()).orElse("?");
    }

    /** 결정 후 실제로 내 본다 (같은 검증 경로) */
    private PlayRequest decideAndPlay(TestGame t, int seat) throws Exception {
        BotStrategy.TurnDecision d = bot.decideTurn(t.state, seat);
        assertNotNull(d);
        assertNotNull(d.play());
        PlayRequest r = d.play();
        lastMain = name(t, seat, r.getMainCardId());
        lastMagic = name(t, seat, r.getMagicCardId());
        lastSwap = name(t, seat, r.getSwapCardId());
        resolver.play(t.state, r);
        return r;
    }

    private String lastMain;
    private String lastMagic;
    private String lastSwap;

    // ---------- 행동 규칙 1~5 ----------

    @Test
    void lowHpPicksBiggestHeal() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "단검", "붕대", "성수").hand(1, "붕대");
        t.p(0).setHp(20);
        decideAndPlay(t, 0);
        assertEquals("성수", lastMain);
    }

    @Test
    void noShieldMidHpPicksBiggestArmor() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "단검", "가죽 갑옷", "판금 갑옷").hand(1, "붕대");
        t.p(0).setHp(30);
        decideAndPlay(t, 0);
        assertEquals("판금 갑옷", lastMain);
    }

    @Test
    void threeOpponentsPreferStorm() throws Exception {
        TestGame t = TestGame.of(4, 50).hand(0, "단검", "화살비", "폭풍").hand(1, "붕대").hand(2, "붕대").hand(3, "붕대");
        PlayRequest r = decideAndPlay(t, 0);
        assertEquals("폭풍", lastMain);
        assertNull(r.getTargetSeat());
    }

    @Test
    void attackTargetsLowestHpWithBiggestWeapon() throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, "단검", "장검", "회오리").hand(1, "붕대").hand(2, "붕대");
        t.p(1).setHp(30);
        t.p(2).setHp(20);
        PlayRequest r = decideAndPlay(t, 0);
        assertEquals("장검", lastMain);
        assertEquals(2, r.getTargetSeat());
    }

    @Test
    void weaponBeforeDrainBeforeReverse() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "회오리", "약탈").hand(1, "붕대");
        decideAndPlay(t, 0);
        assertEquals("약탈", lastMain);
    }

    @Test
    void lowHpPrefersDrain() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "장검", "약탈").hand(1, "붕대");
        t.p(0).setHp(35);
        decideAndPlay(t, 0);
        assertEquals("약탈", lastMain);
    }

    @Test
    void otherwiseAnyMainCard() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "가죽 갑옷", "방패").hand(1, "붕대");
        decideAndPlay(t, 0);
        assertEquals("가죽 갑옷", lastMain);
    }

    @Test
    void noMainCardDiscardsOne() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "방패", "관통").hand(1, "붕대");
        BotStrategy.TurnDecision d = bot.decideTurn(t.state, 0);
        assertNull(d.play());
        assertNotNull(name(t, 0, d.discardCardId()));
        resolver.discardAndPass(t.state, 0, d.discardCardId());
        assertEquals(1, t.state.getCurrentSeat());
    }

    // ---------- 마법 ----------

    @Test
    void attackUpWhenItKills() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "단검", "공격력 강화 (중)", "공격력 강화 (소)").hand(1, "붕대");
        t.p(1).setHp(10);
        decideAndPlay(t, 0);
        assertEquals("공격력 강화 (소)", lastMagic);
        assertFalse(t.p(1).isAlive());
    }

    @Test
    void attackUpSmallestWhenHandIsFull() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "단검", "공격력 강화 (대)", "공격력 강화 (소)", "붕대", "가죽 갑옷")
                .hand(1, "붕대");
        decideAndPlay(t, 0);
        assertEquals("공격력 강화 (소)", lastMagic);
    }

    @Test
    void pierceWhenTargetHasManyCards() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "단검", "관통").hand(1, "방패", "붕대", "붕대", "치유");
        decideAndPlay(t, 0);
        assertEquals("관통", lastMagic);
        assertEquals(42, t.p(1).getHp());
    }

    @Test
    void burnWhenTargetHasManyCards() throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, "단검", "불태우기").hand(1, "붕대", "붕대", "치유", "성수").hand(2, "붕대");
        t.p(2).setHp(45);
        t.p(1).setHp(40);
        decideAndPlay(t, 0);
        assertEquals("불태우기", lastMagic);
    }

    @Test
    void bindWhenTwoAlive() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "단검", "속박").hand(1, "붕대");
        decideAndPlay(t, 0);
        assertEquals("속박", lastMagic);
    }

    @Test
    void noMagicWhenNoConditionMatches() throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, "단검", "속박", "관통").hand(1, "붕대").hand(2, "붕대");
        decideAndPlay(t, 0);
        assertNull(lastMagic);
    }

    @Test
    void defenseUpBiggestWithArmorWhenShieldLow() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "쇠 갑옷", "방어력 강화 (소)", "방어력 강화 (대)").hand(1, "붕대");
        t.p(0).setHp(30);
        decideAndPlay(t, 0);
        assertEquals("방어력 강화 (대)", lastMagic);
    }

    @Test
    void hpSwapWhenVeryLow() throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, "단검", "체력 교환").hand(1, "붕대").hand(2, "붕대");
        t.p(0).setHp(12);
        decideAndPlay(t, 0);
        assertEquals("체력 교환", lastMagic);
    }

    @Test
    void cardSwapGivesSpareBlockCard() throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, "단검", "카드 교환", "방패", "강철 방패").hand(1, "붕대").hand(2, "붕대");
        decideAndPlay(t, 0);
        assertEquals("카드 교환", lastMagic);
        assertTrue("방패".equals(lastSwap) || "강철 방패".equals(lastSwap));
    }

    // ---------- 신의 스킬 ----------

    @Test
    void fireGodOnKillableOpponent() throws Exception {
        TestGame t = TestGame.of(3, 50).god(0, "FIRE").hand(0, "단검").hand(1, "붕대").hand(2, "붕대");
        t.p(2).setHp(15);
        PlayRequest r = decideAndPlay(t, 0);
        assertTrue(r.isUseGod());
        assertEquals(2, r.getGodTargetSeat());
        assertTrue(t.p(0).isGodUsed());
    }

    @Test
    void waterGodWhenLowHp() throws Exception {
        TestGame t = TestGame.of(3, 50).god(0, "WATER").hand(0, "붕대").hand(1, "붕대").hand(2, "붕대");
        t.p(0).setHp(20);
        PlayRequest r = decideAndPlay(t, 0);
        assertTrue(r.isUseGod());
    }

    @Test
    void godKeptWhenConditionFails() throws Exception {
        TestGame t = TestGame.of(3, 50).god(0, "WATER").hand(0, "붕대").hand(1, "붕대").hand(2, "붕대");
        PlayRequest r = decideAndPlay(t, 0);
        assertFalse(r.isUseGod());
    }

    @Test
    void lateGameUsesGodWithMatchingCard() throws Exception {
        TestGame t = TestGame.of(2, 50).god(0, "WATER").hand(0, "붕대").hand(1, "붕대");
        PlayRequest r = decideAndPlay(t, 0);
        assertTrue(r.isUseGod());
    }

    @Test
    void godRecastWhenGodAlreadyUsed() throws Exception {
        TestGame t = TestGame.of(3, 50).god(0, "FIRE").hand(0, "단검", "신의 재현").hand(1, "붕대").hand(2, "붕대");
        t.p(0).setGodUsed(true);
        t.p(1).setHp(18);
        PlayRequest r = decideAndPlay(t, 0);
        assertEquals("신의 재현", lastMagic);
        assertFalse(r.isUseGod());
        assertEquals(1, r.getGodTargetSeat());
        assertFalse(t.p(1).isAlive());
    }

    // ---------- 방어 선택 ----------

    private TestGame attacked(String attack, String... botHand) throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, attack).hand(1, botHand).hand(2, "붕대");
        PlayRequest r = new PlayRequest();
        r.setSeat(0);
        r.setMainCardId(t.state.hand(0).get(0).gameCardId());
        r.setTargetSeat("SINGLE".equals(t.state.hand(0).get(0).card().getTargetType()) ? 1 : null);
        resolver.play(t.state, r);
        assertEquals("RESPONSE", t.state.getPhase());
        return t;
    }

    @Test
    void singleAttackIsAlwaysBlocked() throws Exception {
        TestGame t = attacked("단검", "방패", "붕대");
        RespondRequest r = bot.decideResponse(t.state, 1);
        assertTrue(r.isBlock());
        assertNull(r.getMagicCardId());
        resolver.respond(t.state, r);
        assertEquals(50, t.p(1).getHp());
    }

    @Test
    void stormIsBlockedOnlyWhenHpHalfOrLess() throws Exception {
        TestGame t = attacked("폭풍", "방패");
        assertFalse(bot.decideResponse(t.state, 1).isBlock());
        TestGame low = attacked("폭풍", "방패");
        low.p(1).setHp(25);
        assertTrue(bot.decideResponse(low.state, 1).isBlock());
    }

    @Test
    void blockWithReflectFirst() throws Exception {
        TestGame t = attacked("장검", "방패", "방어력 강화 (소)", "피해반사");
        RespondRequest r = bot.decideResponse(t.state, 1);
        assertEquals("피해반사", name(t, 1, r.getMagicCardId()));
        resolver.respond(t.state, r);
        assertEquals(38, t.p(0).getHp());
    }

    @Test
    void blockWithDefenseUpWhenShieldLow() throws Exception {
        TestGame t = attacked("장검", "방패", "방어력 강화 (중)");
        t.p(1).setShield(3);
        RespondRequest r = bot.decideResponse(t.state, 1);
        assertEquals("방어력 강화 (중)", name(t, 1, r.getMagicCardId()));
    }
}
