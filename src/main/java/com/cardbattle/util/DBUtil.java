package com.cardbattle.util;

import java.sql.Connection;
import java.sql.SQLException;

import javax.naming.InitialContext;
import javax.naming.NamingException;
import javax.sql.DataSource;

/**
 * Tomcat JNDI DataSource(jdbc/cardbattle)에서 커넥션을 꺼내는 유틸.
 * 접속 정보는 META-INF/context.xml에서 관리한다.
 */
public final class DBUtil {

    private static final String JNDI_NAME = "java:comp/env/jdbc/cardbattle";

    private static volatile DataSource dataSource;

    private DBUtil() {
    }

    /** 커넥션 풀에서 커넥션을 하나 가져온다. 사용 후 반드시 close 한다. */
    public static Connection getConnection() throws SQLException {
        return getDataSource().getConnection();
    }

    /** JNDI 대신 쓸 DataSource를 주입한다. Tomcat 밖에서 도는 테스트용이다. */
    public static void setDataSource(DataSource ds) {
        dataSource = ds;
    }

    private static DataSource getDataSource() throws SQLException {
        DataSource ds = dataSource;
        if (ds == null) {
            synchronized (DBUtil.class) {
                ds = dataSource;
                if (ds == null) {
                    try {
                        ds = (DataSource) new InitialContext().lookup(JNDI_NAME);
                    } catch (NamingException e) {
                        throw new SQLException("DataSource를 찾을 수 없습니다: " + JNDI_NAME, e);
                    }
                    dataSource = ds;
                }
            }
        }
        return ds;
    }

    /** 트랜잭션 실패 시 롤백한다. 롤백 중 오류는 원래 예외를 가리지 않도록 무시한다. */
    public static void rollbackQuietly(Connection conn) {
        if (conn == null) {
            return;
        }
        try {
            conn.rollback();
        } catch (SQLException ignored) {
            // 원래 예외를 우선한다
        }
    }
}
