package com.cardbattle.filter;

import java.io.IOException;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * 로그인 검사. 로그인 화면과 정적 파일을 빼고 모든 요청에 로그인을 요구한다.
 * 화면 요청은 로그인 화면으로 보내고, AJAX 요청은 401로 응답한다.
 */
@WebFilter("/*")
public class AuthFilter extends HttpFilter {

    private static final long serialVersionUID = 1L;

    /** 세션에 로그인 회원(UserVO)을 담는 키 */
    public static final String LOGIN_USER = "loginUser";

    /** 로그인 없이 열 수 있는 경로 */
    private static final Set<String> PUBLIC_PATHS = Set.of("/login", "/dbcheck");
    private static final String[] PUBLIC_PREFIXES = {"/css/", "/js/", "/images/"};

    @Override
    protected void doFilter(HttpServletRequest req, HttpServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        if (isPublic(req.getServletPath()) || isLoggedIn(req)) {
            chain.doFilter(req, resp);
            return;
        }
        if ("XMLHttpRequest".equals(req.getHeader("X-Requested-With"))) {
            resp.sendError(HttpServletResponse.SC_UNAUTHORIZED);
        } else {
            resp.sendRedirect(req.getContextPath() + "/login");
        }
    }

    private boolean isPublic(String path) {
        if (path == null) {
            return false;
        }
        if (PUBLIC_PATHS.contains(path)) {
            return true;
        }
        for (String prefix : PUBLIC_PREFIXES) {
            if (path.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private boolean isLoggedIn(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        return session != null && session.getAttribute(LOGIN_USER) != null;
    }
}
