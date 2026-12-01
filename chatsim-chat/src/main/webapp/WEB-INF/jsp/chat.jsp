<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!doctype html>
<html lang="<c:out value='${locale}'/>" data-theme="<c:out value='${theme}'/>">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover, interactive-widget=resizes-content">
  <meta name="theme-color" content="#008069">
  <meta name="mobile-web-app-capable" content="yes">
  <meta name="apple-mobile-web-app-capable" content="yes">
  <meta name="apple-mobile-web-app-title" content="<c:out value='${appName}'/>">
  <title><c:out value="${appName}"/></title>
  <link rel="manifest" href="<c:out value='${ctx}'/>/manifest.webmanifest">
  <link rel="icon" type="image/png" href="<c:out value='${ctx}'/>/static/icons/icon-192.png">
  <link rel="apple-touch-icon" href="<c:out value='${ctx}'/>/static/icons/apple-touch-icon.png">
  <link rel="stylesheet" href="<c:out value='${ctx}'/>/static/css/app.css?v=<c:out value='${v}'/>">
</head>
<body data-base="<c:out value='${ctx}'/>"
      data-csrf="<c:out value='${csrf}'/>"
      data-me="<c:out value='${userId}'/>"
      data-locale="<c:out value='${locale}'/>"
      data-time="<c:out value='${timeDisplay}'/>"
      data-app="<c:out value='${appName}'/>">
  <%@ include file="/WEB-INF/jsp/icons.jspf" %>

  <div id="app" class="app">
    <aside id="sidebar" class="sidebar"></aside>
    <main id="main" class="main"></main>
  </div>

  <div id="banner" class="banner" hidden></div>
  <div id="lightbox" class="lightbox" hidden></div>
  <div id="toast" class="toast" role="status" hidden></div>
  <form id="logout-form" method="post" action="<c:out value='${ctx}'/>/logout" hidden>
    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
  </form>

  <noscript>This application needs JavaScript.</noscript>
  <script type="module" src="<c:out value='${ctx}'/>/static/js/app.js?v=<c:out value='${v}'/>"></script>
</body>
</html>
