package com.cardbattle.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import com.cardbattle.dto.GamePlayerVO;

/**
 * 탈락 순위 계산 (5.8, 순수 로직).
 * 먼저 탈락할수록 낮은 순위. 같은 효과로 동시에 탈락하면
 * 1) 직전 HP가 많았던 사람이 높은 순위, 2) 같으면 현재 진행 방향으로 다음 턴이 늦게 오는 사람이 높은 순위.
 */
public class RankResolver {

    /**
     * 방금 탈락한 좌석들에 순위를 매긴다. 호출 전에 이미 alive=false로 바꿔 둔다.
     * aliveBefore는 이번 탈락 직전의 생존자 수다. 가장 낮은 순위가 aliveBefore등이다.
     */
    public void assign(GameState g, List<Integer> deadSeats, Map<Integer, Integer> hpBefore, int aliveBefore) {
        int n = g.getPlayers().size();
        List<Integer> order = new ArrayList<>(deadSeats);
        // 순위가 낮은(먼저 탈락한 것으로 보는) 사람부터: 직전 HP가 적고, 다음 턴이 빨리 오는 사람
        order.sort(Comparator
                .comparingInt((Integer seat) -> hpBefore.getOrDefault(seat, 0))
                .thenComparingInt(seat -> turnDistance(g, seat, n)));
        int rank = aliveBefore;
        for (int seat : order) {
            g.player(seat).setRankNo(rank--);
        }
    }

    /** 현재 좌석에서 진행 방향으로 몇 칸 뒤에 그 좌석의 턴이 오는지 (현재 좌석 자신은 한 바퀴 뒤) */
    private static int turnDistance(GameState g, int seat, int n) {
        int d = Math.floorMod((seat - g.getCurrentSeat()) * g.getDirection(), n);
        return d == 0 ? n : d;
    }

    /** 남은 생존자가 1명이면 1등으로 기록하고 그 좌석을, 아니면 null */
    public Integer assignWinner(GameState g) {
        List<GamePlayerVO> alive = g.getPlayers().stream().filter(GamePlayerVO::isAlive).toList();
        if (alive.size() == 1) {
            alive.get(0).setRankNo(1);
            return alive.get(0).getSeatNo();
        }
        if (alive.isEmpty()) {
            // 모두 동시에 탈락하면 순위 1등이 승자다
            return g.getPlayers().stream().filter(p -> Integer.valueOf(1).equals(p.getRankNo()))
                    .map(GamePlayerVO::getSeatNo).findFirst().orElse(null);
        }
        return null;
    }
}
