<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Game sessions"/>
<%@ include file="/WEB-INF/jsp/_top.jspf" %>
<h1>Game sessions</h1>
<div class="panel">
  <table>
    <thead><tr><th>Code</th><th>Name</th><th>Status</th><th class="num">Users</th><th class="num">Chats</th><th class="num">Messages</th><th>Created (UTC)</th><th></th></tr></thead>
    <tbody>
    <c:forEach var="s" items="${sessions}">
      <tr>
        <td><b><c:out value="${s.code}"/></b></td>
        <td><c:out value="${s.name}"/></td>
        <td><span class="status status-${s.status}"><c:out value="${s.status}"/></span></td>
        <td class="num"><c:out value="${s.users}"/></td><td class="num"><c:out value="${s.chats}"/></td><td class="num"><c:out value="${s.messages}"/></td>
        <td><c:out value="${s.created}"/></td>
        <td><a class="btn small" href="<c:out value='${ctx}'/>/session/<c:out value='${s.id}'/>">Open</a></td>
      </tr>
    </c:forEach>
    <c:if test="${empty sessions}"><tr><td colspan="8" class="muted">No game sessions yet. Create the first one below.</td></tr></c:if>
    </tbody>
  </table>
</div>
<div class="panel">
  <h2>New game session</h2>
  <p class="muted">Each session has its own users, chats and game clock. Players sign in with the session code, so give it a code they can type.</p>
  <form method="post" action="<c:out value='${ctx}'/>/session/new" class="grid">
    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
    <label>Code<input name="code" value="<c:out value='${suggestCode}'/>" required maxlength="20" pattern="[A-Za-z0-9_\-]{2,20}"></label>
    <label>Name<input name="name" required maxlength="100"></label>
    <label class="wide">Description <small>(optional)</small><input name="description" maxlength="500"></label>
    <div><button class="btn">Create session</button></div>
  </form>
</div>
<%@ include file="/WEB-INF/jsp/_bottom.jspf" %>
