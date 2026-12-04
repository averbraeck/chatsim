<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Users"/>
<%@ include file="/WEB-INF/jsp/_top.jspf" %>
<h1>Users</h1>
<div class="panel">
  <table>
    <thead><tr><th>Username</th><th>Name</th><th>Role</th><th>QR</th><th>Last login (UTC)</th><th></th></tr></thead>
    <tbody>
    <c:forEach var="u" items="${users}">
      <tr class="${u.active ? '' : 'dim'}">
        <td><b><c:out value="${u.username}"/></b></td>
        <td><c:out value="${u.displayName}"/></td>
        <td><c:if test="${u.npc}">NPC</c:if><c:if test="${not u.active}"> disabled</c:if></td>
        <td><c:out value="${u.hasQr ? 'yes' : 'off'}"/></td>
        <td><c:out value="${u.lastLogin}"/></td>
        <td><a class="btn small secondary" href="<c:out value='${ctx}'/>/users/<c:out value='${gs.id}'/>/<c:out value='${u.id}'/>">Edit</a></td>
      </tr>
    </c:forEach>
    <c:if test="${empty users}"><tr><td colspan="6" class="muted">No users yet.</td></tr></c:if>
    </tbody>
  </table>
</div>

<div class="panel">
  <h2>Add many users</h2>
  <p class="muted">One user per line: <code>Display Name</code> &nbsp;or&nbsp; <code>username;Display Name</code> &nbsp;or&nbsp; <code>username;Display Name;password</code>.
     A line with only a name gets a username derived from it (Anna de Vries &rarr; anna.de.vries). Missing passwords are generated.
     The result page shows all passwords once and offers printable QR cards.</p>
  <c:if test="${not empty errors}">
    <div class="flash error"><b>Nothing was created.</b><ul><c:forEach var="e" items="${errors}"><li><c:out value="${e}"/></li></c:forEach></ul></div>
  </c:if>
  <form method="post" action="<c:out value='${ctx}'/>/users/<c:out value='${gs.id}'/>/bulk">
    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
    <textarea name="lines" rows="8" placeholder="Anna de Vries&#10;Bram Jansen&#10;chief;Chief of Staff"><c:out value="${bulkText}"/></textarea>
    <label class="check"><input type="checkbox" name="npc"> these are NPCs (scripted characters, left out of the player cards)</label>
    <button class="btn">Create users</button>
  </form>
</div>

<div class="panel">
  <h2>Add one user</h2>
  <form method="post" action="<c:out value='${ctx}'/>/users/<c:out value='${gs.id}'/>/create" class="grid">
    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
    <label>Username<input name="username" required pattern="[A-Za-z0-9._\-]{2,50}"></label>
    <label>Display name<input name="displayName" required maxlength="100"></label>
    <label>About <small>(optional)</small><input name="about" maxlength="140"></label>
    <label>Password <small>(empty = generate)</small><input name="password" autocomplete="off"></label>
    <label class="check"><input type="checkbox" name="npc"> NPC</label>
    <div><button class="btn">Create user</button></div>
  </form>
</div>
<%@ include file="/WEB-INF/jsp/_bottom.jspf" %>
