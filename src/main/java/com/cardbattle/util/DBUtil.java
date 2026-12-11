package com.cardbattle.util;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import javax.naming.InitialContext;
import javax.naming.NamingException;
import javax.sql.DataSource;

/**
 * Tomcat JNDI DataSource(jdbc/cardbattle)에서 커넥션을 꺼내는 유틸.
 * 접속 정보는 배포용(Tomcat + MySQL)은 META-INF/context.xml, 개발용(mvn jetty:run + H2)은 src/dev/jetty-env.xml에서 관리한다.
 */
public final class DBUtil {

    private static final String JNDI_NAME = "java:comp/env/jdbc/cardbattle";

    /** 개발용 실행에서만 넣는 시스템 속성. 값은 sql 폴더 경로이며, DB가 비어 있으면 이 폴더의 스크립트로 만든다 */
    static final String DEV_INIT_SQL_DIR = "cardbattle.dev.initSqlDir";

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
                    initDevDatabaseIfEmpty(ds);
                    dataSource = ds;
                }
            }
        }
        return ds;
    }

    /**
     * 개발용 실행(mvn jetty:run)일 때만 동작한다. users 테이블이 없으면 빈 DB로 보고
     * sql/schema.sql, data.sql, test_accounts.sql로 만든다. 배포용(Tomcat)에서는 시스템 속성이 없어 아무 일도 하지 않는다.
     */
    static void initDevDatabaseIfEmpty(DataSource ds) throws SQLException {
        String sqlDir = System.getProperty(DEV_INIT_SQL_DIR);
        if (sqlDir == null || sqlDir.isBlank()) {
            return;
        }
        try (Connection conn = ds.getConnection()) {
            if (hasTable(conn, "users")) {
                return;
            }
            conn.setAutoCommit(false);
            try {
                SqlScriptRunner.runInitScripts(conn, Path.of(sqlDir));
                conn.commit();
            } catch (SQLException | IOException e) {
                rollbackQuietly(conn);
                throw new SQLException("개발용 DB를 만들지 못했습니다: " + sqlDir, e);
            }
        }
    }

    /** 테이블이 있는지 본다. 메타데이터 조회는 DB마다 스키마 이름 규칙이 달라 직접 조회해 본다 */
    private static boolean hasTable(Connection conn, String table) {
        try (Statement st = conn.createStatement()) {
            st.executeQuery("SELECT 1 FROM " + table + " WHERE 1 = 0").close();
            return true;
        } catch (SQLException e) {
            return false;
        }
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
