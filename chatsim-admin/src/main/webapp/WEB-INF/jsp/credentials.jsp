<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="${title}"/>
<%@ include file="/WEB-INF/jsp/_top.jspf" %>
<h1><c:out value="${title}"/></h1>
<div class="flash warn noprint"><b>Write these passwords down or print the cards now.</b>
  Only a hash is stored, so they cannot be shown again (an admin can set a new one at any time).
  Do not reload this page.</div>
<div class="panel noprint">
  <table>
    <thead><tr><th>Name</th><th>Username</th><th>Password</th></tr></thead>
    <tbody>
    <c:forEach var="c" items="${cards}">
      <tr><td><c:out value="${c.displayName}"/></td><td><b><c:out value="${c.username}"/></b></td><td><code><c:out value="${c.password}"/></code></td></tr>
    </c:forEach>
    </tbody>
  </table>
  <p>Sign in at <code><c:out value="${chatUrl}"/>/login</code> with session code <b><c:out value="${gs.code}"/></b>.</p>
  <p><button class="btn" data-print>Print cards with these passwords</button>
     <a class="btn secondary" href="<c:out value='${ctx}'/>/users/<c:out value='${gs.id}'/>">Back to users</a></p>
</div>
<%@ include file="/WEB-INF/jsp/_cards.jspf" %>
<%@ include file="/WEB-INF/jsp/_bottom.jspf" %>
