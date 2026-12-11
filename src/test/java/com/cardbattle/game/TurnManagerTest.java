package com.cardbattle.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.cardbattle.dto.GamePlayerVO;

/** 6단계 완료 기준: 정방향, 반전, 스킵, 2인 스킵, 탈락자 건너뛰기, 승자 판정 (DB 없이 순수 로직) */
class TurnManagerTest {

    private final TurnManager tm = new TurnManager();

    /** n명 게임 상태. dead에 든 좌석은 탈락 상태로 만든다. */
    private static GameState game(int n, int currentSeat, int... dead) {
        List<GamePlayerVO> players = new ArrayList<>();
        for (int seat = 0; seat < n; seat++) {
            GamePlayerVO p = new GamePlayerVO();
            p.setSeatNo(seat);
            p.setAlive(true);
            p.setNickname("P" + seat);
            players.add(p);
        }
        for (int seat : dead) {
            players.get(seat).setAlive(false);
        }
        GameState g = new GameState();
        g.setPlayers(players);
        g.setCurrentSeat(currentSeat);
        g.setDirection(1);
        g.setTurnNo(1);
        return g;
    }

    // ---------- 정방향 ----------

    @Test
    void clockwiseGoesToNextSeat() {
        GameState g = game(3, 0);
        assertEquals(1, tm.nextSeat(g));
    }

    @Test
    void clockwiseWrapsAroundFromLastSeat() {
        GameState g = game(4, 3);
        assertEquals(0, tm.nextSeat(g));
    }

    @Test
    void advanceMovesSeatAndIncreasesTurnNo() {
        GameState g = game(3, 0);
        tm.advance(g);
        assertEquals(1, g.getCurrentSeat());
        assertEquals(2, g.getTurnNo());
        tm.advance(g);
        tm.advance(g);
        assertEquals(0, g.getCurrentSeat());
        assertEquals(4, g.getTurnNo());
    }

    // ---------- 반전 ----------

    @Test
    void reverseMakesCounterClockwise() {
        GameState g = game(7, 3);
        tm.reverseDirection(g);
        assertEquals(-1, g.getDirection());
        assertEquals(2, tm.nextSeat(g));  // 7인 중 3번이 반전하면 2번으로
    }

    @Test
    void counterClockwiseWrapsAroundFromSeatZero() {
        GameState g = game(5, 0);
        tm.reverseDirection(g);
        assertEquals(4, tm.nextSeat(g));
    }

    @Test
    void reversingTwiceRestoresClockwise() {
        GameState g = game(4, 1);
        tm.reverseDirection(g);
        tm.reverseDirection(g);
        assertEquals(1, g.getDirection());
        assertEquals(2, tm.nextSeat(g));
    }

    @Test
    void reverseHasNoEffectOnOrderInTwoPlayerGame() {
        GameState g = game(2, 0);
        tm.reverseDirection(g);
        assertEquals(1, tm.nextSeat(g));  // 2인에서는 반전해도 상대 차례 (5.3)
    }

    // ---------- 스킵 ----------

    @Test
    void skipJumpsOverNextPlayer() {
        GameState g = game(3, 0);
        tm.addSkip(g);
        assertEquals(2, tm.nextSeat(g));
    }

    @Test
    void skipWorksCounterClockwise() {
        GameState g = game(5, 1);
        tm.reverseDirection(g);
        tm.addSkip(g);
        assertEquals(4, tm.nextSeat(g));  // 1 → (0 건너뜀) → 4
    }

    @Test
    void skipInTwoPlayerGameGivesTurnBackToSelf() {
        GameState g = game(2, 0);
        tm.addSkip(g);
        assertEquals(0, tm.nextSeat(g));
    }

    @Test
    void advanceResetsPendingSkips() {
        GameState g = game(4, 0);
        tm.addSkip(g);
        tm.advance(g);
        assertEquals(2, g.getCurrentSeat());
        assertEquals(0, g.getPendingSkips());
        tm.advance(g);
        assertEquals(3, g.getCurrentSeat());  // 스킵은 한 번만 적용
    }

    @Test
    void twoSkipsJumpTwoPlayers() {
        GameState g = game(5, 0);
        tm.addSkip(g);
        tm.addSkip(g);
        assertEquals(3, tm.nextSeat(g));
    }

    // ---------- 탈락자 건너뛰기 ----------

    @Test
    void deadPlayersAreSkipped() {
        GameState g = game(5, 0, 1, 2);
        assertEquals(3, tm.nextSeat(g));
    }

    @Test
    void deadPlayersAreSkippedWhenWrapping() {
        GameState g = game(5, 3, 4, 0);
        assertEquals(1, tm.nextSeat(g));
    }

    @Test
    void skipCountsOnlyAlivePlayers() {
        GameState g = game(5, 0, 1);  // 1 탈락: 생존 0,2,3,4
        tm.addSkip(g);
        assertEquals(3, tm.nextSeat(g));  // 2를 건너뛰고 3
    }

    @Test
    void skipWithTwoAliveOutOfManyComesBackToSelf() {
        GameState g = game(6, 2, 0, 1, 3, 4);  // 생존 2, 5
        tm.addSkip(g);
        assertEquals(2, tm.nextSeat(g));
    }

    @Test
    void nextSeatWorksWhenCurrentPlayerJustDied() {
        // 현재 플레이어가 자기 턴에 탈락해도(예: 피해반사) 그 자리에서부터 다음 생존자를 찾는다
        GameState g = game(4, 1, 1);
        assertEquals(2, tm.nextSeat(g));
    }

    // ---------- 승자 판정 ----------

    @Test
    void noWinnerWhileTwoOrMoreAlive() {
        assertNull(tm.findWinner(game(3, 0)));
        assertNull(tm.findWinner(game(4, 0, 1, 2)));
    }

    @Test
    void lastAlivePlayerIsWinner() {
        GamePlayerVO winner = tm.findWinner(game(4, 0, 0, 1, 3));
        assertEquals(2, winner.getSeatNo());
    }
}
