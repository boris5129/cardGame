package com.cardbattle.controller;

import java.io.IOException;
import java.sql.SQLException;

import com.cardbattle.dto.GameStateView;
import com.cardbattle.dto.UserVO;
import com.cardbattle.filter.AuthFilter;
import com.cardbattle.service.GameException;
import com.cardbattle.service.GameService;
import com.cardbattle.service.RoomException;
import com.cardbattle.util.JsonUtil;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 게임 요청 처리. 로직 없이 GameService를 부르고 JSON으로 응답한다.
 * 화면: GET /game/view?gameId=
 * JSON: POST /game/start (roomId), GET /game/state?gameId=&since=,
 *       POST /game/play (gameId, gameCardId, targetSeat, magicGameCardId, swapGameCardId, useGod, godTargetSeat),
 *       POST /game/respond (gameId, choice=BLOCK|TAKE, magicGameCardId), POST /game/leave (gameId)
 * 요청자의 좌석은 로그인 정보로 서버가 정한다. 클라이언트가 보낸 좌석·턴 정보는 믿지 않는다.
 */
@WebServlet("/game/*")
public class GameServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private final GameService gameService = new GameService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String action = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            switch (action) {
                case "/view" -> req.getRequestDispatcher("/WEB-INF/views/game.jsp").forward(req, resp);
                case "/state" -> {
                    GameStateView view = gameService.getState(loginUser(req).getUserId(),
                            requiredLong(req, "gameId"), optionalLong(req, "since"));
                    writeJson(resp, view == null ? "{\"changed\":false}" : stateJson(view));
                }
                default -> resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            }
        } catch (GameException e) {
            writeError(resp, HttpServletResponse.SC_FORBIDDEN, e.getMessage());
        } catch (NumberFormatException e) {
            writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "잘못된 요청입니다.");
        } catch (SQLException e) {
            log("게임 조회 중 DB 오류", e);
            writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다.");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String action = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            long userId = loginUser(req).getUserId();
            switch (action) {
                case "/start" -> {
                    long gameId = gameService.startGame(userId, requiredLong(req, "roomId"));
                    writeJson(resp, "{\"gameId\":" + gameId + "}");
                }
                case "/play" -> {
                    gameService.playCard(userId, requiredLong(req, "gameId"), new GameService.PlayCommand(
                            requiredLong(req, "gameCardId"), optionalInt(req, "targetSeat"),
                            optionalLong(req, "magicGameCardId"), optionalLong(req, "swapGameCardId"),
                            "true".equals(req.getParameter("useGod")), optionalInt(req, "godTargetSeat")));
                    writeJson(resp, "{\"ok\":true}");
                }
                case "/respond" -> {
                    String choice = String.valueOf(req.getParameter("choice"));
                    if (!"BLOCK".equals(choice) && !"TAKE".equals(choice)) {
                        throw new NumberFormatException("choice");
                    }
                    gameService.respond(userId, requiredLong(req, "gameId"), "BLOCK".equals(choice),
                            optionalLong(req, "magicGameCardId"));
                    writeJson(resp, "{\"ok\":true}");
                }
                case "/leave" -> {
                    gameService.leaveGame(userId, requiredLong(req, "gameId"));
                    writeJson(resp, "{\"ok\":true}");
                }
                default -> resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            }
        } catch (RoomException | GameException e) {
            writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (NumberFormatException e) {
            writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "잘못된 요청입니다.");
        } catch (SQLException e) {
            log("게임 처리 중 DB 오류", e);
            writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다.");
        }
    }

    /** 상태 JSON. 다른 사람의 손패는 handCount만 내려준다. */
    private String stateJson(GameStateView s) {
        StringBuilder sb = new StringBuilder("{");
        sb.append("\"gameId\":").append(s.getGameId())
          .append(",\"roomId\":").append(s.getRoomId())
          .append(",\"stateVersion\":").append(s.getStateVersion())
          .append(",\"status\":").append(JsonUtil.quote(s.getStatus()))
          .append(",\"phase\":").append(JsonUtil.quote(s.getPhase()))
          .append(",\"turnNo\":").append(s.getTurnNo())
          .append(",\"currentSeat\":").append(s.getCurrentSeat())
          .append(",\"direction\":").append(s.getDirection())
          .append(",\"startHp\":").append(s.getStartHp())
          .append(",\"deckCount\":").append(s.getDeckCount())
          .append(",\"mySeat\":").append(s.getMySeat())
          .append(",\"deadlineRemainingMs\":").append(s.getDeadlineRemainingMs())
          .append(",\"fatigue\":{\"active\":").append(s.isFatigueActive())
          .append(",\"damage\":").append(s.getFatigueDamage()).append('}')
          .append(",\"lastPlayed\":").append(playedJson(s.getLastPlayed(), null))
          .append(",\"pendingAttack\":").append(playedJson(s.getPendingAttack(), s.isMyChoiceNeeded()))
          .append(",\"players\":[");
        for (int i = 0; i < s.getPlayers().size(); i++) {
            GameStateView.Player p = s.getPlayers().get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"seat\":").append(p.getSeat())
              .append(",\"nickname\":").append(JsonUtil.quote(p.getNickname()))
              .append(",\"isBot\":").append(p.isBot())
              .append(",\"god\":").append(JsonUtil.quote(p.getGod()))
              .append(",\"godUsed\":").append(p.isGodUsed())
              .append(",\"guard\":").append(p.isGuard())
              .append(",\"hp\":").append(p.getHp())
              .append(",\"shield\":").append(p.getShield())
              .append(",\"handCount\":").append(p.getHandCount())
              .append(",\"alive\":").append(p.isAlive())
              .append(",\"rankNo\":").append(p.getRankNo() == null ? "null" : p.getRankNo().toString())
              .append('}');
        }
        sb.append("],\"myHand\":[");
        for (int i = 0; i < s.getMyHand().size(); i++) {
            GameStateView.HandCard c = s.getMyHand().get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"gameCardId\":").append(c.getGameCardId())
              .append(",\"cardId\":").append(c.getCardId())
              .append(",\"name\":").append(JsonUtil.quote(c.getName()))
              .append(",\"category\":").append(JsonUtil.quote(c.getCategory()))
              .append(",\"effect\":").append(JsonUtil.quote(c.getEffect()))
              .append(",\"targetType\":").append(JsonUtil.quote(c.getTargetType()))
              .append(",\"power\":").append(c.getPower())
              .append(",\"effectValue\":").append(c.getEffectValue())
              .append(",\"pairWith\":").append(c.getPairWith() == null ? "null" : JsonUtil.quote(c.getPairWith()))
              .append(",\"description\":").append(JsonUtil.quote(c.getDescription()))
              .append('}');
        }
        sb.append("],\"logs\":[");
        for (int i = 0; i < s.getLogs().size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(JsonUtil.quote(s.getLogs().get(i)));
        }
        return sb.append("]}").toString();
    }

    /** 낸 카드 요약 JSON. 없으면 null. myChoiceNeeded가 null이면 그 필드를 넣지 않는다. */
    private static String playedJson(GameStateView.Played p, Boolean myChoiceNeeded) {
        if (p == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder("{\"cardName\":").append(JsonUtil.quote(p.cardName()))
                .append(",\"bySeat\":").append(p.bySeat()).append(",\"targetSeats\":[");
        for (int i = 0; i < p.targetSeats().size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(p.targetSeats().get(i));
        }
        sb.append(']');
        if (myChoiceNeeded != null) {
            sb.append(",\"myChoiceNeeded\":").append(myChoiceNeeded);
        }
        return sb.append('}').toString();
    }

    private static long requiredLong(HttpServletRequest req, String name) {
        return Long.parseLong(String.valueOf(req.getParameter(name)).trim());
    }

    private static Long optionalLong(HttpServletRequest req, String name) {
        String v = req.getParameter(name);
        return v == null || v.isBlank() ? null : Long.valueOf(v.trim());
    }

    private static Integer optionalInt(HttpServletRequest req, String name) {
        String v = req.getParameter(name);
        return v == null || v.isBlank() ? null : Integer.valueOf(v.trim());
    }

    private static UserVO loginUser(HttpServletRequest req) {
        return (UserVO) req.getSession().getAttribute(AuthFilter.LOGIN_USER);
    }

    private static void writeJson(HttpServletResponse resp, String json) throws IOException {
        resp.setContentType("application/json; charset=UTF-8");
        resp.getWriter().write(json);
    }

    private static void writeError(HttpServletResponse resp, int status, String message) throws IOException {
        resp.setStatus(status);
        writeJson(resp, JsonUtil.error(message));
    }
}
