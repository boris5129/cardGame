package com.cardbattle.controller;

import java.io.IOException;
import java.sql.SQLException;

import com.cardbattle.dto.UserVO;
import com.cardbattle.filter.AuthFilter;
import com.cardbattle.service.AuthService;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * 로그인·로그아웃 요청 처리. 검증은 AuthService가 한다.
 * GET /login: 로그인 화면, POST /login: 로그인, POST /logout: 로그아웃
 */
@WebServlet({"/login", "/logout"})
public class AuthServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final String LOGIN_VIEW = "/WEB-INF/views/login.jsp";

    private final AuthService authService = new AuthService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        if ("/logout".equals(req.getServletPath())) {
            // 로그아웃은 POST로만 받는다
            resp.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            return;
        }
        req.getRequestDispatcher(LOGIN_VIEW).forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        if ("/logout".equals(req.getServletPath())) {
            logout(req, resp);
        } else {
            login(req, resp);
        }
    }

    private void login(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        String loginId = req.getParameter("loginId");
        UserVO user;
        try {
            user = authService.login(loginId, req.getParameter("password"));
        } catch (SQLException e) {
            log("로그인 처리 중 DB 오류", e);
            resp.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            return;
        }
        if (user == null) {
            // 아이디가 없는지 비밀번호가 틀렸는지 구분하지 않는다
            req.setAttribute("error", "아이디 또는 비밀번호가 맞지 않습니다.");
            req.getRequestDispatcher(LOGIN_VIEW).forward(req, resp);
            return;
        }
        HttpSession session = req.getSession();
        // 세션 고정 공격을 막기 위해 로그인 시 세션 ID를 바꾼다
        req.changeSessionId();
        session.setAttribute(AuthFilter.LOGIN_USER, user);
        resp.sendRedirect(req.getContextPath() + "/lobby");
    }

    private void logout(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        resp.sendRedirect(req.getContextPath() + "/login");
    }
}
