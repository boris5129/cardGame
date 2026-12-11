# cardGame

최대 8인 턴제 카드 배틀 웹 게임 (Java 17, Servlet, JSP, MySQL 8, Tomcat 10+).

## 로컬 실행

1. DB와 앱용 계정을 만든다 (비밀번호는 원하는 값으로)
   ```sql
   CREATE DATABASE cardbattle DEFAULT CHARACTER SET utf8mb4 DEFAULT COLLATE utf8mb4_0900_ai_ci;
   CREATE USER 'cardbattle'@'localhost' IDENTIFIED BY 'change_me';
   GRANT ALL ON cardbattle.* TO 'cardbattle'@'localhost';
   GRANT ALL ON cardbattle_test.* TO 'cardbattle'@'localhost';  -- 테스트 전용 DB
   ```
2. 스키마, 카드 데이터, 테스트 계정을 넣는다. 한글이 깨지지 않도록 `--default-character-set=utf8mb4`를 꼭 붙인다
   ```
   mysql -u root -p --default-character-set=utf8mb4 cardbattle < sql/schema.sql
   mysql -u root -p --default-character-set=utf8mb4 cardbattle < sql/data.sql
   mysql -u root -p --default-character-set=utf8mb4 cardbattle < sql/test_accounts.sql
   ```
   이미 1단계 구 스키마로 만든 DB가 있으면 1번·2번 대신 마이그레이션을 실행한다
   ```
   mysql -u root -p --default-character-set=utf8mb4 cardbattle < sql/migration/V2__planning_confirmed.sql
   mysql -u root -p --default-character-set=utf8mb4 cardbattle < sql/migration/V3__response_pending.sql
   mysql -u root -p --default-character-set=utf8mb4 cardbattle < sql/migration/V4__leave_takeover.sql
   mysql -u root -p --default-character-set=utf8mb4 cardbattle < sql/data.sql
   mysql -u root -p --default-character-set=utf8mb4 cardbattle < sql/test_accounts.sql
   ```
   2~7단계 스키마로 만든 DB가 있으면 V3와 V4를, 8~11단계 스키마면 V4만 실행한다
   (V3: 8단계 방어 선택 대기 컬럼, V4: 12단계 이탈 자리 표시 컬럼)
   ```
   mysql -u root -p --default-character-set=utf8mb4 cardbattle < sql/migration/V3__response_pending.sql
   mysql -u root -p --default-character-set=utf8mb4 cardbattle < sql/migration/V4__leave_takeover.sql
   ```
3. `src/main/webapp/META-INF/context.xml`의 username/password를 1번 계정으로 맞춘다
4. MySQL 드라이버 `mysql-connector-j-8.4.0.jar`를 Tomcat의 `lib` 폴더에 복사한다
5. `mvn package` 후 `target/cardbattle.war`를 Tomcat `webapps`에 배포한다
6. `http://localhost:8080/cardbattle/` 에 들어가면 로그인 화면이 나온다. 테스트 계정 `11`/`11` ~ `88`/`88`로 로그인한다
7. `/cardbattle/dbcheck`에서 `{"db":"ok","cards":30,"deck":64}` 확인 (로그인 없이 열림, 개발용)

## 하네스 (자동 검증)

```
mvn -q clean verify
```
테스트는 `cardbattle_test` DB를 지우고 `sql/schema.sql`, `sql/data.sql`, `sql/test_accounts.sql`로 새로 만든다. 운영 DB는 건드리지 않는다.
접속 정보가 기본값(`cardbattle` / `change_me`, localhost:3306)과 다르면 환경 변수로 바꾼다:
`CARDBATTLE_TEST_DB_URL`(예: `jdbc:mysql://localhost:3306/`), `CARDBATTLE_TEST_DB_USER`, `CARDBATTLE_TEST_DB_PASSWORD`
