package com.cardbattle.service;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Random;

import com.cardbattle.dao.GameDAO;
import com.cardbattle.game.GameConfig;
import com.cardbattle.util.DBUtil;

/**
 * 봇 턴과 봇 방어 선택을 실행한다 (2절 타임아웃과 봇, 5.10).
 * 현재 턴이 봇이면 턴이 시작되고 1~2초 뒤, 방어 선택 대상이 봇이면 1초 뒤에 GameService의 같은 처리 경로로 제출한다.
 * 무엇을 낼지는 game 패키지의 BotStrategy가 정한다. 스케줄러가 1초마다 부른다.
 */
public class BotService {

    private static final Random RANDOM = new SecureRandom();

    private final GameDAO gameDAO = new GameDAO();
    private final GameService gameService = new GameService();

    /** 행동할 때가 된 봇을 처리하고, 봇이 행동한 게임 수를 돌려준다. */
    public int processBotActions() throws SQLException {
        List<GameDAO.BotCandidate> candidates;
        try (Connection conn = DBUtil.getConnection()) {
            candidates = gameDAO.findBotCandidates(conn);
        }
        int acted = 0;
        for (GameDAO.BotCandidate c : candidates) {
            boolean response = "RESPONSE".equals(c.phase());
            int limitMs = (response ? GameConfig.RESPONSE_SECONDS : GameConfig.TURN_SECONDS) * 1000;
            long elapsed = limitMs - c.remainingMs();
            if (!isTimeToAct(response, elapsed)) {
                continue;
            }
            try {
                if (gameService.processBotTurn(c.gameId())) {
                    acted++;
                }
            } catch (GameException e) {
                // 그 사이 상태가 바뀌었으면 다음 주기에 다시 본다
            }
        }
        return acted;
    }

    /** 턴은 1초가 지나면 절반 확률, 2초가 지나면 반드시 (1~2초 지연). 방어 선택은 1초 뒤 */
    private static boolean isTimeToAct(boolean response, long elapsedMs) {
        if (response) {
            return elapsedMs >= GameConfig.BOT_RESPONSE_DELAY_MS;
        }
        if (elapsedMs >= GameConfig.BOT_TURN_DELAY_MAX_MS) {
            return true;
        }
        return elapsedMs >= GameConfig.BOT_TURN_DELAY_MIN_MS && RANDOM.nextBoolean();
    }
}
