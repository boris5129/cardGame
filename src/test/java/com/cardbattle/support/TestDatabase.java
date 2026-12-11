package com.cardbattle.support;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import com.mysql.cj.jdbc.MysqlDataSource;

/**
 * 테스트 전용 DB(cardbattle_test)를 sql/schema.sql, sql/data.sql, sql/test_accounts.sql로 새로 만든다.
 * 운영 DB(cardbattle)는 건드리지 않는다.
 * 접속 정보는 시스템 속성(test.db.*) 또는 환경 변수(CARDBATTLE_TEST_DB_*)로 바꿀 수 있다.
 */
public final class TestDatabase {

    public static final String DB_NAME = "cardbattle_test";

    private static final String HOST_URL = setting("test.db.url", "CARDBATTLE_TEST_DB_URL",
            "jdbc:mysql://localhost:3306/");
    private static final String USER = setting("test.db.user", "CARDBATTLE_TEST_DB_USER", "cardbattle");
    private static final String PASSWORD = setting("test.db.password", "CARDBATTLE_TEST_DB_PASSWORD", "change_me");
    private static final String OPTIONS = "?serverTimezone=Asia/Seoul&characterEncoding=UTF-8";

    private static DataSource dataSource;

    private TestDatabase() {
    }

    /** 테스트 DB를 지우고 스키마와 초기 데이터로 다시 만든 뒤 DataSource를 돌려준다. 테스트 실행당 1번만 만든다. */
    public static synchronized DataSource recreate() throws SQLException, IOException {
        if (dataSource != null) {
            return dataSource;
        }
        DataSource server = newDataSource(HOST_URL + OPTIONS);
        try (Connection conn = server.getConnection(); Statement st = conn.createStatement()) {
            st.execute("DROP DATABASE IF EXISTS " + DB_NAME);
            st.execute("CREATE DATABASE " + DB_NAME
                    + " DEFAULT CHARACTER SET utf8mb4 DEFAULT COLLATE utf8mb4_0900_ai_ci");
        }
        DataSource ds = newDataSource(HOST_URL + DB_NAME + OPTIONS);
        try (Connection conn = ds.getConnection()) {
            runScript(conn, Path.of("sql", "schema.sql"));
            runScript(conn, Path.of("sql", "data.sql"));
            runScript(conn, Path.of("sql", "test_accounts.sql"));
        }
        dataSource = ds;
        return ds;
    }

    private static DataSource newDataSource(String url) {
        MysqlDataSource ds = new MysqlDataSource();
        ds.setURL(url);
        ds.setUser(USER);
        ds.setPassword(PASSWORD);
        return ds;
    }

    /** SQL 파일을 ';' 단위로 나눠 실행한다. '--' 주석은 줄 끝까지 지운다. */
    public static void runScript(Connection conn, Path file) throws IOException, SQLException {
        try (Statement st = conn.createStatement()) {
            for (String sql : splitStatements(Files.readString(file, StandardCharsets.UTF_8))) {
                st.execute(sql);
            }
        }
    }

    static List<String> splitStatements(String script) {
        StringBuilder body = new StringBuilder();
        for (String line : script.split("\\R")) {
            int comment = line.indexOf("--");
            body.append(comment >= 0 ? line.substring(0, comment) : line).append('\n');
        }
        List<String> result = new ArrayList<>();
        for (String part : body.toString().split(";")) {
            if (!part.isBlank()) {
                result.add(part.trim());
            }
        }
        return result;
    }

    private static String setting(String property, String env, String defaultValue) {
        String value = System.getProperty(property);
        if (value == null || value.isEmpty()) {
            value = System.getenv(env);
        }
        return (value == null || value.isEmpty()) ? defaultValue : value;
    }
}
