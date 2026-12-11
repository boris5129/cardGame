<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%-- 첫 화면은 로비다. 로그인하지 않았으면 AuthFilter가 로그인 화면으로 보낸다 --%>
<% response.sendRedirect(request.getContextPath() + "/lobby"); %>
