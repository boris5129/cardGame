package com.cardbattle.controller;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

import com.cardbattle.dto.RoomPlayerVO;
import com.cardbattle.dto.RoomVO;
import com.cardbattle.dto.UserVO;
import com.cardbattle.filter.AuthFilter;
import com.cardbattle.service.GameService;
import com.cardbattle.service.RoomException;
import com.cardbattle.service.RoomService;
import com.cardbattle.util.JsonUtil;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 로비와 방 요청 처리. 규칙은 RoomService가 판단하고 여기서는 요청·응답만 다룬다.
 * 화면: GET /lobby, GET /room/view?roomId=
 * JSON: GET /room/list, GET /room/players?roomId=, POST /room/create, /room/join, /room/leave
 * 대기실 JSON: POST /room/god, /room/addBot, /room/removeBot, /room/startHp (게임 시작은 POST /game/start)
 */
@WebServlet({"/lobby", "/room/*"})
public class RoomServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private final RoomService roomService = new RoomService();
    private final GameService gameService = new GameService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String action = action(req);
        try {
            switch (action) {
                case "/lobby" -> req.getRequestDispatcher("/WEB-INF/views/lobby.jsp").forward(req, resp);
                case "/view" -> req.getRequestDispatcher("/WEB-INF/views/room.jsp").forward(req, resp);
                case "/list" -> writeJson(resp, listJson(loginUser(req)));
                case "/players" -> writeJson(resp, playersJson(parseLong(req, "roomId"), loginUser(req).getUserId()));
                default -> resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            }
        } catch (NumberFormatException e) {
            writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "잘못된 요청입니다.");
        } catch (SQLException e) {
            log("방 조회 중 DB 오류", e);
            writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다.");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        req.setCharacterEncoding("UTF-8");
        long userId = loginUser(req).getUserId();
        try {
            switch (action(req)) {
                case "/create" -> {
                    long roomId = roomService.createRoom(userId, req.getParameter("title"),
                            parseInt(req, "humanCount"), parseInt(req, "botCount"), parseInt(req, "startHp"));
                    writeJson(resp, "{\"roomId\":" + roomId + "}");
                }
                case "/join" -> {
                    long roomId = parseLong(req, "roomId");
                    roomService.joinRoom(userId, roomId);
                    writeJson(resp, "{\"roomId\":" + roomId + "}");
                }
                case "/leave" -> {
                    roomService.leaveRoom(userId, parseLong(req, "roomId"));
                    writeJson(resp, "{\"ok\":true}");
                }
                case "/god" -> {
                    roomService.selectGod(userId, parseLong(req, "roomId"), req.getParameter("god"));
                    writeJson(resp, "{\"ok\":true}");
                }
                case "/addBot" -> {
                    roomService.addBot(userId, parseLong(req, "roomId"));
                    writeJson(resp, "{\"ok\":true}");
                }
                case "/removeBot" -> {
                    roomService.removeBot(userId, parseLong(req, "roomId"));
                    writeJson(resp, "{\"ok\":true}");
                }
                case "/startHp" -> {
                    roomService.updateStartHp(userId, parseLong(req, "roomId"), parseInt(req, "startHp"));
                    writeJson(resp, "{\"ok\":true}");
                }
                default -> resp.sendError(HttpServletResponse.SC_NOT_FOUND);
            }
        } catch (RoomException e) {
            writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (NumberFormatException e) {
            writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "숫자를 올바르게 입력해 주세요.");
        } catch (SQLException e) {
            log("방 처리 중 DB 오류", e);
            writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다.");
        }
    }

    // ---------- JSON 만들기 ----------

    private String listJson(UserVO me) throws SQLException {
        List<RoomVO> rooms = roomService.listRooms();
        Long myRoomId = roomService.findMyRoomId(me.getUserId());
        UserVO record = roomService.getMyRecord(me.getUserId());
        StringBuilder sb = new StringBuilder("{\"rooms\":[");
        for (int i = 0; i < rooms.size(); i++) {
            RoomVO r = rooms.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"roomId\":").append(r.getRoomId())
              .append(",\"title\":").append(JsonUtil.quote(r.getTitle()))
              .append(",\"playerCount\":").append(r.getPlayerCount())
              .append(",\"maxPlayers\":").append(r.getMaxPlayers())
              .append(",\"botCount\":").append(r.getBotCount())
              .append(",\"startHp\":").append(r.getStartHp())
              .append(",\"status\":").append(JsonUtil.quote(r.getStatus()))
              .append('}');
        }
        sb.append("],\"myRoomId\":").append(myRoomId == null ? "null" : myRoomId.toString());
        sb.append(",\"me\":{\"nickname\":").append(JsonUtil.quote(record.getNickname()))
          .append(",\"totalGames\":").append(record.getTotalGames())
          .append(",\"wins\":").append(record.getWins())
          .append("}}");
        return sb.toString();
    }

    private String playersJson(long roomId, long myUserId) throws SQLException {
        RoomVO room = roomService.getRoom(roomId);
        if (room == null) {
            return "{\"room\":null,\"players\":[]}";
        }
        List<RoomPlayerVO> players = roomService.getPlayers(roomId);
        StringBuilder sb = new StringBuilder("{\"room\":{");
        sb.append("\"roomId\":").append(room.getRoomId())
          .append(",\"title\":").append(JsonUtil.quote(room.getTitle()))
          .append(",\"maxPlayers\":").append(room.getMaxPlayers())
          .append(",\"botCount\":").append(room.getBotCount())
          .append(",\"startHp\":").append(room.getStartHp())
          .append(",\"status\":").append(JsonUtil.quote(room.getStatus()))
          .append("},\"meIsHost\":").append(room.getHostUserId() == myUserId)
          .append(",\"gameId\":").append(gameIdJson(room))
          .append(",\"players\":[");
        for (int i = 0; i < players.size(); i++) {
            RoomPlayerVO p = players.get(i);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"seat\":").append(p.getSeatNo())
              .append(",\"nickname\":").append(JsonUtil.quote(p.getNickname()))
              .append(",\"isBot\":").append(p.isBot())
              .append(",\"isHost\":").append(p.getUserId() != null && p.getUserId() == room.getHostUserId())
              .append(",\"isMe\":").append(p.getUserId() != null && p.getUserId() == myUserId)
              .append(",\"god\":").append(JsonUtil.quote(p.getGod()))
              .append('}');
        }
        return sb.append("]}").toString();
    }

    /** 게임 중이면 진행 중인 게임 id (대기실 화면이 게임 화면으로 넘어갈 때 쓴다) */
    private String gameIdJson(RoomVO room) throws SQLException {
        if (!"PLAYING".equals(room.getStatus())) {
            return "null";
        }
        Long gameId = gameService.findPlayingGameId(room.getRoomId());
        return gameId == null ? "null" : gameId.toString();
    }

    // ---------- 도우미 ----------

    private static String action(HttpServletRequest req) {
        if ("/lobby".equals(req.getServletPath())) {
            return "/lobby";
        }
        String path = req.getPathInfo();
        return path == null ? "" : path;
    }

    private static UserVO loginUser(HttpServletRequest req) {
        // AuthFilter를 통과했으므로 세션에 로그인 회원이 있다
        return (UserVO) req.getSession().getAttribute(AuthFilter.LOGIN_USER);
    }

    private static long parseLong(HttpServletRequest req, String name) {
        return Long.parseLong(String.valueOf(req.getParameter(name)).trim());
    }

    private static int parseInt(HttpServletRequest req, String name) {
        return Integer.parseInt(String.valueOf(req.getParameter(name)).trim());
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
