<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Admins"/>
<%@ include file="/WEB-INF/jsp/_top.jspf" %>
<h1>Admin accounts</h1>
<div class="panel">
  <table>
    <thead><tr><th>Username</th><th>Created (UTC)</th><th></th></tr></thead>
    <tbody>
    <c:forEach var="a" items="${admins}">
      <tr><td><b><c:out value="${a.username}"/></b><c:if test="${a.id == meId}"> <span class="tag">you</span></c:if></td><td><c:out value="${a.created}"/></td>
        <td><c:if test="${a.id != meId}">
          <form method="post" action="<c:out value='${ctx}'/>/admins" class="inline" data-confirm="Remove this admin account?">
            <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>"><input type="hidden" name="action" value="delete"><input type="hidden" name="id" value="<c:out value='${a.id}'/>">
            <button class="btn small danger">Remove</button></form></c:if></td></tr>
    </c:forEach>
    </tbody>
  </table>
</div>
<div class="panel">
  <h2>Add an admin</h2>
  <form method="post" action="<c:out value='${ctx}'/>/admins" class="grid">
    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>"><input type="hidden" name="action" value="add">
    <label>Username<input name="username" required pattern="[A-Za-z0-9._\-]{3,50}"></label>
    <label>Password <small>(10+ characters)</small><input name="password" type="password" required minlength="10" autocomplete="new-password"></label>
    <div><button class="btn">Add admin</button></div>
  </form>
</div>
<div class="panel">
  <h2>Change my password</h2>
  <form method="post" action="<c:out value='${ctx}'/>/admins" class="grid">
    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>"><input type="hidden" name="action" value="password">
    <label>Current password<input name="current" type="password" required autocomplete="current-password"></label>
    <label>New password<input name="password" type="password" required minlength="10" autocomplete="new-password"></label>
    <div><button class="btn secondary">Change password</button></div>
  </form>
</div>
<%@ include file="/WEB-INF/jsp/_bottom.jspf" %>
