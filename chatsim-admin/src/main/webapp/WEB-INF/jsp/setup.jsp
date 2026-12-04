<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="First-run setup"/>
<%@ include file="/WEB-INF/jsp/_top.jspf" %>
<div class="narrow panel">
  <h1>Welcome &ndash; create the first admin</h1>
  <p class="muted">No admin account exists yet. This page disappears as soon as the first one is created.</p>
  <c:if test="${not empty error}"><div class="flash error"><c:out value="${error}"/></div></c:if>
  <form method="post" action="<c:out value='${ctx}'/>/setup">
    <c:if test="${needKey}">
      <label>Setup key <small>(admin.setupKey in the config file)</small><input name="setupKey" type="password" required autocomplete="off"></label>
    </c:if>
    <label>Username<input name="username" required autocomplete="username"></label>
    <label>Password <small>(10 characters or more)</small><input name="password" type="password" required minlength="10" autocomplete="new-password"></label>
    <label>Repeat password<input name="confirm" type="password" required minlength="10" autocomplete="new-password"></label>
    <button class="btn">Create admin</button>
  </form>
</div>
<%@ include file="/WEB-INF/jsp/_bottom.jspf" %>
