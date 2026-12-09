# cardGame

최대 8인 턴제 카드 배틀 웹 게임 (Java 17, Servlet, JSP, MySQL 8, Tomcat 10+).

## 로컬 실행 (1단계 환경 구성)

1. MySQL에 스키마와 카드 데이터를 넣는다
   ```
   mysql -u root -p < sql/schema.sql
   mysql -u root -p < sql/data.sql
   ```
2. 앱용 계정을 만든다 (비밀번호는 원하는 값으로)
   ```sql
   CREATE USER 'cardbattle'@'localhost' IDENTIFIED BY 'change_me';
   GRANT ALL ON cardbattle.* TO 'cardbattle'@'localhost';
   ```
3. `src/main/webapp/META-INF/context.xml`의 username/password를 2번 계정으로 맞춘다
4. MySQL 드라이버 `mysql-connector-j-8.4.0.jar`를 Tomcat의 `lib` 폴더에 복사한다
5. `mvn package` 후 `target/cardbattle.war`를 Tomcat `webapps`에 배포한다
6. `http://localhost:8080/cardbattle/dbcheck` 에서 `{"db":"ok","cards":7}`가 나오면 성공
