<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Chats"/>
<%@ include file="/WEB-INF/jsp/_top.jspf" %>
<h1>Chats</h1>
<div class="panel">
  <table>
    <thead><tr><th>Chat</th><th>Type</th><th>Members</th><th class="num">Messages</th><th>Last message (UTC)</th><th></th></tr></thead>
    <tbody>
    <c:forEach var="ch" items="${chats}">
      <tr>
        <td><b><c:out value="${ch.label}"/></b></td><td><c:out value="${ch.type}"/></td>
        <td><c:out value="${ch.members}"/></td><td class="num"><c:out value="${ch.messages}"/></td><td><c:out value="${ch.last}"/></td>
        <td><a class="btn small secondary" href="<c:out value='${ctx}'/>/chats/<c:out value='${gs.id}'/>/<c:out value='${ch.id}'/>">Open</a></td>
      </tr>
    </c:forEach>
    <c:if test="${empty chats}"><tr><td colspan="6" class="muted">No chats yet. Players can also start one-to-one chats themselves.</td></tr></c:if>
    </tbody>
  </table>
</div>

<div class="panel">
  <h2>New group</h2>
  <form method="post" action="<c:out value='${ctx}'/>/chats/<c:out value='${gs.id}'/>/group">
    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
    <label>Group name<input name="title" required maxlength="100"></label>
    <fieldset>
      <legend>Members <label class="check inline"><input type="checkbox" data-select-all="members"> select all</label></legend>
      <div class="checks">
      <c:forEach var="u" items="${users}">
        <label class="check"><input type="checkbox" name="members" value="<c:out value='${u.id}'/>"> <c:out value="${u.displayName}"/> <small class="muted">@<c:out value="${u.username}"/></small></label>
      </c:forEach>
      </div>
    </fieldset>
    <button class="btn">Create group</button>
  </form>
</div>

<div class="panel">
  <h2>Open a one-to-one chat</h2>
  <p class="muted">Creates the chat (if it does not exist) so you can pre-fill it with messages.</p>
  <form method="post" action="<c:out value='${ctx}'/>/chats/<c:out value='${gs.id}'/>/direct" class="grid">
    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
    <label>Person A<select name="a" required><c:forEach var="u" items="${users}"><option value="<c:out value='${u.id}'/>"><c:out value="${u.displayName}"/> (@<c:out value="${u.username}"/>)</option></c:forEach></select></label>
    <label>Person B<select name="b" required><c:forEach var="u" items="${users}"><option value="<c:out value='${u.id}'/>"><c:out value="${u.displayName}"/> (@<c:out value="${u.username}"/>)</option></c:forEach></select></label>
    <div><button class="btn">Open chat</button></div>
  </form>
</div>
<%@ include file="/WEB-INF/jsp/_bottom.jspf" %>
