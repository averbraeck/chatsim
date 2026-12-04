<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Sign in"/>
<%@ include file="/WEB-INF/jsp/_top.jspf" %>
<div class="narrow panel">
  <h1>ChatSim admin</h1>
  <c:if test="${not empty error}"><div class="flash error"><c:out value="${error}"/></div></c:if>
  <form method="post" action="<c:out value='${ctx}'/>/login">
    <label>Username<input name="username" required autocomplete="username" autofocus></label>
    <label>Password<input name="password" type="password" required autocomplete="current-password"></label>
    <button class="btn">Sign in</button>
  </form>
</div>
<%@ include file="/WEB-INF/jsp/_bottom.jspf" %>
