package com.cardbattle.game;

import java.util.List;

import com.cardbattle.dto.GamePlayerVO;

/**
 * 턴 순서 계산 (순수 로직, DB·서블릿 의존 없음). CLAUDE.md "턴 계산 로직" 그대로다.
 * 피로 피해 계산은 7단계(카드 효과·피로)에서 추가한다.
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
}
