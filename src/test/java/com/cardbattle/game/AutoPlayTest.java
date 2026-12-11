package com.cardbattle.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** 9단계: 시간 초과 자동 제출 (5.9). 막기·마법 카드는 쓰지 않고, 신의 스킬도 쓰지 않는다. */
class AutoPlayTest {

    private final CardEffectResolver resolver = new CardEffectResolver(new Random(7));

    private static List<String> names(TestGame t, int seat) {
        return t.state.hand(seat).stream().map(c -> c.card().getName()).toList();
    }

    @Test
    void autoPlayUsesOnlyMainCardNotBlockOrMagic() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "방패", "관통", "단검").hand(1, "붕대");
        resolver.autoPlay(t.state);
        assertEquals(42, t.state.player(1).getHp());
        assertTrue(names(t, 0).contains("방패"));
        assertTrue(names(t, 0).contains("관통"));
        assertFalse(names(t, 0).contains("단검"));
        assertEquals(1, t.state.getCurrentSeat());
    }

    @Test
    void autoPlayDoesNotAddMagicOrGod() throws Exception {
        TestGame t = TestGame.of(2, 50).god(0, "FIRE").hand(0, "단검", "공격력 강화 (소)").hand(1, "붕대");
        resolver.autoPlay(t.state);
        assertEquals(42, t.state.player(1).getHp());   // 강화 없이 8
        assertFalse(t.state.player(0).isGodUsed());
        assertTrue(names(t, 0).contains("공격력 강화 (소)"));
    }

    @Test
    void autoPlayHealsWhenOnlyHealCard() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "붕대", "피해반사").hand(1, "붕대");
        t.state.player(0).setHp(30);
        resolver.autoPlay(t.state);
        assertEquals(36, t.state.player(0).getHp());
    }

    @Test
    void autoPlayTargetsOnlyAliveOthers() throws Exception {
        TestGame t = TestGame.of(3, 50).hand(0, "단검").hand(2, "붕대");
        t.state.player(1).setAlive(false);
        t.state.player(1).setHp(0);
        t.state.player(1).setRankNo(3);
        resolver.autoPlay(t.state);
        assertEquals(42, t.state.player(2).getHp());
    }

    @Test
    void autoPlayWithoutMainCardDiscardsOneAndPasses() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "방패", "관통").hand(1, "붕대");
        resolver.autoPlay(t.state);
        assertEquals(1, t.state.hand(0).size());
        assertEquals(1, t.state.getCurrentSeat());
    }

    @Test
    void autoPlayAttackStillAsksBlockCardHolder() throws Exception {
        TestGame t = TestGame.of(2, 50).hand(0, "단검").hand(1, "방패");
        resolver.autoPlay(t.state);
        assertEquals("RESPONSE", t.state.getPhase());
        assertEquals(50, t.state.player(1).getHp());
    }
}
