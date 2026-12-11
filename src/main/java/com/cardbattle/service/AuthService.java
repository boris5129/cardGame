package com.cardbattle.service;

import java.sql.Connection;
import java.sql.SQLException;

import com.cardbattle.dao.UserDAO;
import com.cardbattle.dto.UserVO;
import com.cardbattle.util.DBUtil;
import com.cardbattle.util.PasswordUtil;

/**
 * 임시 로그인 (2단계). 테스트 계정으로 아이디·비밀번호를 확인한다.
 * 가입과 비밀번호 규칙은 13단계 정식 회원 서비스에서 추가한다.
 */
public class AuthService {

    private final UserDAO userDAO = new UserDAO();

    /** 아이디·비밀번호가 맞으면 해시를 지운 회원 정보를, 틀리면 null을 돌려준다. */
    public UserVO login(String loginId, String password) throws SQLException {
        if (isBlank(loginId) || isBlank(password)) {
            return null;
        }
        UserVO user;
        try (Connection conn = DBUtil.getConnection()) {
            user = userDAO.findByLoginId(conn, loginId.trim());
        }
        if (user == null || !PasswordUtil.verify(password, user.getPasswordHash())) {
            return null;
        }
        user.setPasswordHash(null);
        return user;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
