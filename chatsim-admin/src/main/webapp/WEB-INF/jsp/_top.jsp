<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <meta name="robots" content="noindex">
  <title><c:out value="${pageTitle}"/> · ChatSim admin</title>
  <link rel="stylesheet" href="<c:out value='${ctx}'/>/static/admin.css?v=<c:out value='${v}'/>">
  <script src="<c:out value='${ctx}'/>/static/admin.js?v=<c:out value='${v}'/>" defer></script>
</head>
<body>
<c:if test="${not empty adminName}">
  <header class="bar">
    <a class="brand" href="<c:out value='${ctx}'/>/">ChatSim admin</a>
    <a href="<c:out value='${ctx}'/>/">Sessions</a>
    <a href="<c:out value='${ctx}'/>/admins">Admins</a>
    <span class="grow"></span>
    <span class="who"><c:out value="${adminName}"/></span>
    <form method="post" action="<c:out value='${ctx}'/>/logout" class="inline">
      <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
      <button class="linkbtn">Log out</button>
    </form>
  </header>
</c:if>
<c:if test="${not empty gs}">
  <nav class="subnav">
    <span class="sess"><b><c:out value="${gs.code}"/></b> · <c:out value="${gs.name}"/>
      <span class="status status-${gs.status}"><c:out value="${gs.status}"/></span></span>
    <a href="<c:out value='${ctx}'/>/session/<c:out value='${gs.id}'/>">Overview</a>
    <a href="<c:out value='${ctx}'/>/users/<c:out value='${gs.id}'/>">Users</a>
    <a href="<c:out value='${ctx}'/>/chats/<c:out value='${gs.id}'/>">Chats</a>
    <a href="<c:out value='${ctx}'/>/messages/<c:out value='${gs.id}'/>">Messages</a>
    <a href="<c:out value='${ctx}'/>/qr/cards/<c:out value='${gs.id}'/>">QR cards</a>
    <a href="<c:out value='${ctx}'/>/export/<c:out value='${gs.id}'/>">Export</a>
  </nav>
</c:if>
<main class="wrap">
<c:if test="${not empty sessionScope.flash}">
  <div class="flash"><c:out value="${sessionScope.flash}"/></div>
  <c:remove var="flash" scope="session"/>
</c:if>
