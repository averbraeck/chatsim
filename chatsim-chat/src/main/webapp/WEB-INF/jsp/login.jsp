<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!doctype html>
<html lang="<c:out value='${locale}'/>" data-theme="<c:out value='${theme}'/>">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
  <meta name="theme-color" content="#008069">
  <title><c:out value="${appName}"/></title>
  <link rel="manifest" href="<c:out value='${ctx}'/>/manifest.webmanifest">
  <link rel="icon" type="image/png" href="<c:out value='${ctx}'/>/static/icons/icon-192.png">
  <link rel="apple-touch-icon" href="<c:out value='${ctx}'/>/static/icons/apple-touch-icon.png">
  <link rel="stylesheet" href="<c:out value='${ctx}'/>/static/css/app.css?v=<c:out value='${v}'/>">
</head>
<body class="login-body">
  <%@ include file="/WEB-INF/jsp/icons.jspf" %>
  <main class="login-card">
    <div class="login-logo"><svg class="ic" aria-hidden="true"><use href="#i-chat"/></svg></div>
    <h1><c:out value="${appName}"/></h1>
    <form method="post" action="<c:out value='${ctx}'/>/login">
      <div class="field">
        <label for="code">Session code</label>
        <input id="code" name="code" value="<c:out value='${code}'/>" autocomplete="off" autocapitalize="characters" spellcheck="false" required>
      </div>
      <div class="field">
        <label for="username">Username</label>
        <input id="username" name="username" value="<c:out value='${username}'/>" autocomplete="username" autocapitalize="none" spellcheck="false" required>
      </div>
      <div class="field">
        <label for="password">Password</label>
        <input id="password" name="password" type="password" autocomplete="current-password" required>
      </div>
      <c:if test="${not empty error}"><div class="login-error" role="alert"><c:out value="${error}"/></div></c:if>
      <button class="btn" type="submit">Sign in</button>
    </form>
  </main>
</body>
</html>
