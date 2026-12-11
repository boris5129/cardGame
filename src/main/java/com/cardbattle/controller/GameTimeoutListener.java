package com.cardbattle.controller;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import com.cardbattle.game.GameConfig;
import com.cardbattle.service.BotService;
import com.cardbattle.service.GameService;

import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

/**
 * 1초마다 마감 시간이 지난 진행 중 게임을 처리하고, 행동할 때가 된 봇을 실행하고,
 * 폴링이 20초 넘게 없는 사람을 이탈 처리한다 (2절 타임아웃과 봇, 5.9).
 * 처리 내용은 GameService(자동 제출, 받기 처리)와 BotService(봇 턴, 봇 방어 선택)가 한다. 여기서는 주기 실행만 맡는다.
 */
@WebListener
public class GameTimeoutListener implements ServletContextListener {

    private ScheduledExecutorService scheduler;

    @Override
    public void contextInitialized(ServletContextEvent event) {
        ServletContext ctx = event.getServletContext();
        GameService gameService = new GameService();
        BotService botService = new BotService();
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "game-timeout");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleWithFixedDelay(() -> {
            // 예외가 밖으로 나가면 이후 실행이 멈추므로 여기서 기록만 한다
            try {
                gameService.processExpiredGames();
            } catch (Exception e) {
                ctx.log("시간 초과 처리 실패: " + e.getMessage());
            }
            try {
                botService.processBotActions();
            } catch (Exception e) {
                ctx.log("봇 처리 실패: " + e.getMessage());
            }
            try {
                gameService.processDisconnects();
            } catch (Exception e) {
                ctx.log("접속 끊김 처리 실패: " + e.getMessage());
            }
        }, GameConfig.TIMEOUT_CHECK_SECONDS, GameConfig.TIMEOUT_CHECK_SECONDS, TimeUnit.SECONDS);
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }
}
