<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="ko">
<head>
    <meta charset="UTF-8">
    <title>로그인 - 테이블 카드 배틀</title>
</head>
<body>
    <h1>테이블 카드 배틀</h1>
    <h2>로그인</h2>
    <%-- error는 서버가 정한 고정 문구만 담는다 (사용자 입력을 되돌려 출력하지 않음) --%>
    <% if (request.getAttribute("error") != null) { %>
        <p style="color:#c0392b">${error}</p>
    <% } %>
    <form method="post" action="${pageContext.request.contextPath}/login">
        <p><label>아이디 <input type="text" name="loginId" required autofocus></label></p>
        <p><label>비밀번호 <input type="password" name="password" required></label></p>
        <p><button type="submit">로그인</button></p>
    </form>
    <p>개발용 테스트 계정: 11 ~ 88 (아이디와 비밀번호가 같음)</p>
</body>
</html>
