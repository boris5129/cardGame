package com.cardbattle.controller;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;

import com.cardbattle.dao.CardDAO;
import com.cardbattle.util.DBUtil;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 1단계 DB 연결 확인용 서블릿. 개발 중에만 쓰고 안정화 단계에서 제거한다.
 */
@WebServlet("/dbcheck")
public class DbCheckServlet extends HttpServlet {

    private final CardDAO cardDAO = new CardDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("application/json; charset=UTF-8");
        try (Connection conn = DBUtil.getConnection()) {
            int cardCount = cardDAO.countCards(conn);
            int deckCount = cardDAO.sumDeckCopies(conn);
            resp.getWriter().write("{\"db\":\"ok\",\"cards\":" + cardCount + ",\"deck\":" + deckCount + "}");
        } catch (SQLException e) {
            // 접속 정보가 응답에 섞이지 않도록 상세 내용은 서버 로그에만 남긴다
            log("DB 연결 확인 실패", e);
            resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            resp.getWriter().write("{\"db\":\"error\"}");
        }
    }
}
