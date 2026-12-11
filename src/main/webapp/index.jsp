<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="ko">
<head>
    <meta charset="UTF-8">
    <title>테이블 카드 배틀</title>
</head>
<body>
    <h1>테이블 카드 배틀</h1>
    <%-- 닉네임은 테스트 계정 시드 값이라 그대로 출력한다. 13단계 가입 기능에서 이스케이프를 추가한다 --%>
    <p>${sessionScope.loginUser.nickname}님, 환영합니다.</p>
    <form method="post" action="${pageContext.request.contextPath}/logout">
        <button type="submit">로그아웃</button>
    </form>
    <p><a href="${pageContext.request.contextPath}/dbcheck">DB 연결 확인</a></p>
</body>
</html>
