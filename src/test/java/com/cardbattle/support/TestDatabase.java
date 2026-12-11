package com.cardbattle.support;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import javax.sql.DataSource;

import org.h2.jdbcx.JdbcDataSource;

import com.cardbattle.util.SqlScriptRunner;
import com.mysql.cj.jdbc.MysqlDataSource;

/**
 * 테스트 전용 DB(cardbattle_test)를 sql/schema.sql, sql/data.sql, sql/test_accounts.sql로 새로 만든다.
 * 운영 DB(cardbattle)는 건드리지 않는다.
 * 기본은 H2 메모리 DB(MySQL 호환 모드)라 MySQL 없이 돈다. 배포 DB와 같은 MySQL 8로 돌리려면
 * 시스템 속성 test.db=mysql 또는 환경 변수 CARDBATTLE_TEST_DB=mysql을 준다.
 * MySQL 접속 정보는 시스템 속성(test.db.*) 또는 환경 변수(CARDBATTLE_TEST_DB_*)로 바꿀 수 있다.
 */
public final class TestDatabase {

    public static final String DB_NAME = "cardbattle_test";

    /** 테스트 DB 종류: h2(기본) 또는 mysql */
    public static final String KIND = setting("test.db", "CARDBATTLE_TEST_DB", "h2").toLowerCase();

    private static final String HOST_URL = setting("test.db.url", "CARDBATTLE_TEST_DB_URL",
            "jdbc:mysql://localhost:3306/");
    private static final String USER = setting("test.db.user", "CARDBATTLE_TEST_DB_USER", "cardbattle");
    private static final String PASSWORD = setting("test.db.password", "CARDBATTLE_TEST_DB_PASSWORD", "change_me");
    private static final String OPTIONS = "?serverTimezone=Asia/Seoul&characterEncoding=UTF-8";

    /** 개발용 실행(src/dev/jetty-env.xml)과 같은 H2 설정. 메모리 DB는 JVM이 끝나면 사라진다 */
    private static final String H2_URL = "jdbc:h2:mem:" + DB_NAME
            + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1";

    private static DataSource dataSource;

    private TestDatabase() {
    }

    /** 테스트 DB를 지우고 스키마와 초기 데이터로 다시 만든 뒤 DataSource를 돌려준다. 테스트 실행당 1번만 만든다. */
    public static synchronized DataSource recreate() throws SQLException, IOException {
        if (dataSource != null) {
            return dataSource;
        }
        DataSource ds = "mysql".equals(KIND) ? recreateMysql() : recreateH2();
        try (Connection conn = ds.getConnection()) {
            SqlScriptRunner.runInitScripts(conn, Path.of("sql"));
        }
        dataSource = ds;
        return ds;
    }

    private static DataSource recreateH2() throws SQLException {
        JdbcDataSource ds = new JdbcDataSource();
        ds.setURL(H2_URL);
        ds.setUser("sa");
        ds.setPassword("");
        try (Connection conn = ds.getConnection(); Statement st = conn.createStatement()) {
            st.execute("DROP ALL OBJECTS");
        }
        return ds;
    }

    private static DataSource recreateMysql() throws SQLException {
        DataSource server = newMysqlDataSource(HOST_URL + OPTIONS);
        try (Connection conn = server.getConnection(); Statement st = conn.createStatement()) {
            st.execute("DROP DATABASE IF EXISTS " + DB_NAME);
            st.execute("CREATE DATABASE " + DB_NAME
                    + " DEFAULT CHARACTER SET utf8mb4 DEFAULT COLLATE utf8mb4_0900_ai_ci");
        }
        return newMysqlDataSource(HOST_URL + DB_NAME + OPTIONS);
    }

    private static DataSource newMysqlDataSource(String url) {
        MysqlDataSource ds = new MysqlDataSource();
        ds.setURL(url);
        ds.setUser(USER);
        ds.setPassword(PASSWORD);
        return ds;
    }

    private static String setting(String property, String env, String defaultValue) {
        String value = System.getProperty(property);
        if (value == null || value.isEmpty()) {
            value = System.getenv(env);
        }
        return (value == null || value.isEmpty()) ? defaultValue : value;
    }
}
