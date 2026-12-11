package com.cardbattle.game;

import java.util.List;

import com.cardbattle.dto.GamePlayerVO;

/**
 * 턴 순서 계산 (순수 로직, DB·서블릿 의존 없음). CLAUDE.md "턴 계산 로직" 그대로다.
 * 피로 피해 계산(5.7)도 여기서 한다.
 */
public class TurnManager {

    /** 다음에 턴을 가질 seat를 계산한다. 탈락한 플레이어는 건너뛰고, pendingSkips만큼 생존자를 더 건너뛴다. */
    public int nextSeat(GameState g) {
        int n = g.getPlayers().size();
        int steps = 1 + g.getPendingSkips();   // 생존자를 몇 명 지나갈지
        int seat = g.getCurrentSeat();
        int moved = 0;
        int guard = n * steps;                 // 무한 루프 방지
        while (moved < steps && guard-- > 0) {
            seat = Math.floorMod(seat + g.getDirection(), n);
            if (g.getPlayers().get(seat).isAlive()) {
                moved++;
            }
        }
        return seat;
    }

    /** 진행 방향을 반대로 바꾼다 (회오리). 다음 턴부터 적용된다. */
    public void reverseDirection(GameState g) {
        g.setDirection(-g.getDirection());
    }

    /** 다음 순서에서 생존자 1명을 더 건너뛴다 (속박). */
    public void addSkip(GameState g) {
        g.setPendingSkips(g.getPendingSkips() + 1);
    }

    /** 생존자가 1명이면 그 플레이어를 반환, 아니면 null */
    public GamePlayerVO findWinner(GameState g) {
        List<GamePlayerVO> alive = g.getPlayers().stream()
                .filter(GamePlayerVO::isAlive).toList();
        return alive.size() == 1 ? alive.get(0) : null;
    }

    /** 턴 종료 처리: 다음 seat 확정 후 skip 초기화, 턴 번호 증가 */
    public void advance(GameState g) {
        g.setCurrentSeat(nextSeat(g));
        g.setPendingSkips(0);
        g.setTurnNo(g.getTurnNo() + 1);
    }

    /**
     * 이번 턴 플레이어가 받을 피로 피해 (5.7). 피로 전이면 0.
     * 시작 인원 × 8턴을 넘은 뒤부터, 보정한 기본 3 + 내림((피로 턴 수 - 1) ÷ 현재 생존자 수).
     */
    public int fatigueDamage(GameState g) {
        int startTurn = g.getInitialPlayers() * GameConfig.FATIGUE_TURNS_PER_PLAYER;
        if (g.getTurnNo() <= startTurn) {
            return 0;
        }
        int fatigueTurn = g.getTurnNo() - startTurn;
        int alive = Math.max(1, g.aliveCount());
        return GameConfig.scale(GameConfig.FATIGUE_BASE_DAMAGE, g.getStartHp())
                + (fatigueTurn - 1) / alive * GameConfig.FATIGUE_STEP;
    }
}
