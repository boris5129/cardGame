package com.cardbattle.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * sql 폴더의 스크립트(schema.sql, data.sql, test_accounts.sql)를 실행한다.
 * 개발용 H2 DB 자동 생성과 테스트 DB 생성에서 같이 쓴다.
 * 스크립트는 개발자가 관리하는 고정 파일이라 문장 그대로 실행한다 (사용자 입력이 섞이지 않는다).
 */
public final class SqlScriptRunner {

    /** 새 DB를 만들 때 실행하는 스크립트 순서 */
    public static final List<String> INIT_SCRIPTS = List.of("schema.sql", "data.sql", "test_accounts.sql");

    private SqlScriptRunner() {
    }

    /** sqlDir 안의 INIT_SCRIPTS를 순서대로 실행한다. */
    public static void runInitScripts(Connection conn, Path sqlDir) throws IOException, SQLException {
        for (String name : INIT_SCRIPTS) {
            runScript(conn, sqlDir.resolve(name));
        }
    }

    /** SQL 파일을 ';' 단위로 나눠 실행한다. '--' 주석은 줄 끝까지 지운다. */
    public static void runScript(Connection conn, Path file) throws IOException, SQLException {
        try (Statement st = conn.createStatement()) {
            for (String sql : splitStatements(Files.readString(file, StandardCharsets.UTF_8))) {
                st.execute(sql);
            }
        }
    }

    public static List<String> splitStatements(String script) {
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
}
