package com.cardbattle.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

/** 7단계 완료 기준: 사망과 동시 탈락 순위 (5.8), 피로 시작 턴과 피해 증가 (5.7) */
class RankAndFatigueTest {

    private final CardEffectResolver resolver = new CardEffectResolver(new Random(9));
    private final TurnManager turnManager = new TurnManager();

    // ---------- 탈락과 순위 ----------

    @Test
    void deadPlayerGetsLastRankAndHandGoesToDiscard() throws Exception {
        TestGame t = TestGame.of(4, 50).hp(1, 8).hand(0, "단검").hand(1, "창", "도끼");
        resolver.play(t.state, t.play(0, "단검", 1));
        assertFalse(t.p(1).isAlive());
        assertEquals(4, t.p(1).getRankNo());
        assertEquals(0, t.handOf(1).size());
        assertTrue(t.state.getDiscard().stream().anyMatch(c -> c.card().getName().equals("도끼")));
        assertEquals(2, t.state.getCurrentSeat());  // 탈락자는 건너뛴다
    }

    @Test
    void secondDeathGetsNextRank() throws Exception {
        TestGame t = TestGame.of(4, 50).dead(3).hp(1, 8).hand(0, "단검");
        t.p(3).setRankNo(4);
        resolver.play(t.state, t.play(0, "단검", 1));
        assertEquals(3, t.p(1).getRankNo());
    }

    @Test
    void simultaneousDeathsRankedByHpBeforeAttack() throws Exception {
        TestGame t = TestGame.of(4, 50).hp(1, 3).hp(2, 5).hp(3, 1).hand(0, "폭풍");
        resolver.play(t.state, t.play(0, "폭풍", null));
        assertEquals(4, t.p(3).getRankNo());  // HP 1
        assertEquals(3, t.p(1).getRankNo());  // HP 3
        assertEquals(2, t.p(2).getRankNo());  // HP 5
        assertTrue(t.state.isFinished());
        assertEquals(1, t.p(0).getRankNo());
    }

    @Test
    void simultaneousDeathTieBrokenByLaterNextTurn() throws Exception {
        // 시계 방향, 0번 차례: 1번이 다음 턴이 가장 빠르고 4번이 가장 늦다
        TestGame t = TestGame.of(5, 50).hp(1, 4).hp(4, 4).hand(0, "폭풍");
        resolver.play(t.state, t.play(0, "폭풍", null));
        assertEquals(5, t.p(1).getRankNo());
        assertEquals(4, t.p(4).getRankNo());
    }

    @Test
    void tieBreakFollowsCurrentDirection() throws Exception {
        TestGame t = TestGame.of(5, 50).hp(1, 4).hp(4, 4).hand(0, "폭풍");
        t.state.setDirection(-1);  // 반시계: 4번이 먼저, 1번이 가장 늦다
        resolver.play(t.state, t.play(0, "폭풍", null));
        assertEquals(5, t.p(4).getRankNo());
        assertEquals(4, t.p(1).getRankNo());
    }

    @Test
    void godSkillDeathRanksAboveCardDeath() throws Exception {
        TestGame t = TestGame.of(4, 50).god(0, "FIRE").hp(1, 8).hp(2, 20).hand(0, "단검");
        PlayRequest r = t.play(0, "단검", 1);
        r.setUseGod(true);
        r.setGodTargetSeat(2);
        resolver.play(t.state, r);
        assertEquals(4, t.p(1).getRankNo());  // 카드로 먼저 탈락
        assertEquals(3, t.p(2).getRankNo());  // 신의 스킬로 나중에 탈락
    }

    @Test
    void winnerEndsGameWithoutAdvancing() throws Exception {
        TestGame t = TestGame.of(2, 50).hp(1, 5).hand(0, "단검");
        resolver.play(t.state, t.play(0, "단검", 1));
        assertTrue(t.state.isFinished());
        assertEquals(0, t.state.getWinnerSeat());
        assertEquals(1, t.p(0).getRankNo());
        assertEquals(2, t.p(1).getRankNo());
        assertEquals(1, t.state.getTurnNo());
    }

    @Test
    void ranksAreAlwaysDistinct() throws Exception {
        TestGame t = TestGame.of(8, 20).hand(0, "폭풍", "공격력 강화 (대)");
        for (int s = 1; s < 8; s++) {
            t.hp(s, 3);
        }
        resolver.play(t.state, t.play(0, "폭풍", null, "공격력 강화 (대)"));
        long distinct = t.state.getPlayers().stream().map(p -> p.getRankNo()).distinct().count();
        assertEquals(8, distinct);
        assertEquals(1, t.p(0).getRankNo());
    }

    // ---------- 피로 ----------

    @Test
    void noFatigueBeforeStartTurn() {
        TestGame t = TestGame.of(2, 50);
        t.state.setTurnNo(16);  // 2인 × 8 = 16턴까지는 없음
        assertEquals(0, turnManager.fatigueDamage(t.state));
    }

    @Test
    void fatigueStartsAfterPlayersTimesEightTurns() {
        TestGame t = TestGame.of(4, 50);
        t.state.setTurnNo(33);  // 4인 × 8 = 32턴을 넘은 첫 턴
        assertEquals(3, turnManager.fatigueDamage(t.state));
    }

    @Test
    void fatigueIncreasesEachRound() {
        TestGame t = TestGame.of(4, 50);
        t.state.setTurnNo(36);  // 피로 4번째 턴: 아직 첫 바퀴(생존 4명)
        assertEquals(3, turnManager.fatigueDamage(t.state));
        t.state.setTurnNo(37);  // 두 번째 바퀴
        assertEquals(4, turnManager.fatigueDamage(t.state));
        t.state.setTurnNo(41);
        assertEquals(5, turnManager.fatigueDamage(t.state));
    }

    @Test
    void fatigueRoundLengthUsesAliveCount() {
        TestGame t = TestGame.of(4, 50).dead(2).dead(3);
        t.state.setTurnNo(35);  // 피로 3번째 턴, 생존 2명 → 두 번째 바퀴
        assertEquals(4, turnManager.fatigueDamage(t.state));
    }

    @Test
    void fatigueBaseIsScaledButIncreaseIsNot() {
        TestGame t = TestGame.of(2, 99);
        t.state.setTurnNo(17);
        assertEquals(6, turnManager.fatigueDamage(t.state));  // round(3 × 99/50) = 6
        t.state.setTurnNo(19);
        assertEquals(7, turnManager.fatigueDamage(t.state));
    }

    @Test
    void fatigueHitsNextPlayerAtTurnStartIgnoringShield() throws Exception {
        TestGame t = TestGame.of(2, 50).shield(1, 10).hand(0, "붕대").hand(1, "창");
        t.state.setTurnNo(16);
        resolver.play(t.state, t.play(0, "붕대", null));  // 턴 17 시작: 1번에게 피로 3
        assertEquals(17, t.state.getTurnNo());
        assertEquals(47, t.p(1).getHp());
        assertEquals(10, t.p(1).getShield());
    }

    @Test
    void fatigueDeathPassesTurnToNextPlayer() throws Exception {
        TestGame t = TestGame.of(3, 50).hp(1, 2).hand(0, "붕대").hand(2, "창");
        t.state.setTurnNo(24);
        resolver.play(t.state, t.play(0, "붕대", null));
        assertFalse(t.p(1).isAlive());
        assertEquals(3, t.p(1).getRankNo());
        assertEquals(2, t.state.getCurrentSeat());
        assertEquals(26, t.state.getTurnNo());
        assertEquals(47, t.p(2).getHp());  // 2번도 자기 턴 시작에 피로를 받는다
    }
}
