package com.cardbattle.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.cardbattle.dto.UserVO;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/** 2단계 완료 기준: 비로그인 요청은 AuthFilter가 차단 (서블릿 컨테이너 없이 Proxy로 가짜 요청을 만든다) */
class AuthFilterTest {

    private final AuthFilter filter = new AuthFilter();

    /** 가짜 요청·응답 실행 결과 */
    private static class Result {
        boolean chained;
        String redirect;
        Integer status;
    }

    private Result run(String servletPath, UserVO loginUser, boolean ajax) throws Exception {
        Result result = new Result();
        Map<String, Object> sessionAttrs = new HashMap<>();
        if (loginUser != null) {
            sessionAttrs.put(AuthFilter.LOGIN_USER, loginUser);
        }
        HttpSession session = proxy(HttpSession.class, (name, args) ->
                "getAttribute".equals(name) ? sessionAttrs.get((String) args[0]) : null);
        HttpServletRequest req = proxy(HttpServletRequest.class, (name, args) -> switch (name) {
            case "getServletPath" -> servletPath;
            case "getContextPath" -> "/cardbattle";
            case "getMethod" -> "GET";
            case "getHeader" -> ajax && "X-Requested-With".equals(args[0]) ? "XMLHttpRequest" : null;
            case "getSession" -> args != null && args.length == 1 && Boolean.FALSE.equals(args[0])
                    ? (loginUser != null ? session : null) : session;
            default -> null;
        });
        HttpServletResponse resp = proxy(HttpServletResponse.class, (name, args) -> {
            if ("sendRedirect".equals(name)) {
                result.redirect = (String) args[0];
            } else if ("sendError".equals(name) || "setStatus".equals(name)) {
                result.status = (Integer) args[0];
            }
            return null;
        });
        FilterChain chain = (rq, rs) -> result.chained = true;
        filter.doFilter(req, resp, chain);
        return result;
    }

    @Test
    void blocksAnonymousPageRequestWithRedirectToLogin() throws Exception {
        Result r = run("/index.jsp", null, false);
        assertFalse(r.chained);
        assertEquals("/cardbattle/login", r.redirect);
    }

    @Test
    void blocksAnonymousAjaxRequestWith401() throws Exception {
        Result r = run("/room/list", null, true);
        assertFalse(r.chained);
        assertNull(r.redirect);
        assertEquals(HttpServletResponse.SC_UNAUTHORIZED, r.status);
    }

    @Test
    void letsLoginPageThroughWithoutLogin() throws Exception {
        assertTrue(run("/login", null, false).chained);
    }

    @Test
    void letsLoggedInUserThrough() throws Exception {
        UserVO user = new UserVO();
        user.setUserId(1L);
        user.setLoginId("11");
        assertTrue(run("/index.jsp", user, false).chained);
    }

    /** 메서드 이름과 인자로 값을 돌려주는 인터페이스 가짜 객체 */
    private interface Handler {
        Object handle(String name, Object[] args) throws Exception;
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Handler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (p, method, args) -> {
                    Object value = handler.handle(method.getName(), args);
                    if (value == null && method.getReturnType() == boolean.class) {
                        return false;
                    }
                    if (value == null && method.getReturnType() == int.class) {
                        return 0;
                    }
                    return value;
                });
    }
}
