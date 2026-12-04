<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="${conv.label}"/>
<%@ include file="/WEB-INF/jsp/_top.jspf" %>
<p><a href="<c:out value='${ctx}'/>/chats/<c:out value='${gs.id}'/>">&larr; all chats</a></p>
<h1><c:out value="${conv.label}"/> <small class="muted"><c:out value="${conv.type}"/></small></h1>

<div class="panel">
  <h2>Members</h2>
  <p>
    <c:forEach var="m" items="${members}"><span class="chip"><c:out value="${m.displayName}"/> <small>@<c:out value="${m.username}"/><c:if test="${m.npc}"> · NPC</c:if></small></span> </c:forEach>
  </p>
  <c:if test="${conv.type == 'group' && not empty candidates}">
    <form method="post" action="<c:out value='${ctx}'/>/chats/<c:out value='${gs.id}'/>/<c:out value='${conv.id}'/>/members">
      <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
      <fieldset><legend>Add members <small class="muted">(members cannot be removed again; new members see the earlier messages)</small></legend>
        <div class="checks">
        <c:forEach var="u" items="${candidates}">
          <label class="check"><input type="checkbox" name="users" value="<c:out value='${u.id}'/>"> <c:out value="${u.displayName}"/> <small class="muted">@<c:out value="${u.username}"/></small></label>
        </c:forEach>
        </div>
      </fieldset>
      <button class="btn secondary">Add selected</button>
    </form>
  </c:if>
</div>

<div class="panel">
  <h2>Messages <small class="muted">(newest 100, times in UTC)</small></h2>
  <table>
    <thead><tr><th>UTC</th><th>Game</th><th>From</th><th>Message</th><th title="read / delivered / recipients">R/D/N</th></tr></thead>
    <tbody>
    <c:forEach var="m" items="${msgs}">
      <tr>
        <td class="nowrap"><c:out value="${m.utc}"/></td><td class="nowrap"><c:out value="${m.game}"/></td>
        <td class="nowrap"><c:out value="${m.senderName}"/></td>
        <td class="msg">
          <c:if test="${not empty m.attId}"><a href="<c:out value='${ctx}'/>/messages/<c:out value='${gs.id}'/>/attachment/<c:out value='${m.attId}'/>" target="_blank"><img class="thumb" src="<c:out value='${ctx}'/>/messages/<c:out value='${gs.id}'/>/attachment/<c:out value='${m.attId}'/>" alt="image"></a></c:if>
          <c:out value="${m.body}"/><c:if test="${m.scripted}"> <span class="tag">scripted</span></c:if>
        </td>
        <td class="nowrap"><c:out value="${m.receipts}"/></td>
      </tr>
    </c:forEach>
    <c:if test="${empty msgs}"><tr><td colspan="5" class="muted">No messages yet.</td></tr></c:if>
    </tbody>
  </table>
</div>

<div class="panel">
  <h2>Add a message</h2>
  <p class="muted">Written as one of the members. Leave the times empty to use the current time (and the current game time).
     <b>Unread</b> means the others see it as a new message: players who are online get it live, within a few seconds.
     Without <b>unread</b> it is quiet history (players who are online see it the next time they open the chat). Messages are ordered by insertion, so add history chronologically.</p>
  <form method="post" action="<c:out value='${ctx}'/>/chats/<c:out value='${gs.id}'/>/<c:out value='${conv.id}'/>/message" class="grid">
    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
    <label>From<select name="sender"><c:forEach var="m" items="${members}"><option value="<c:out value='${m.id}'/>"><c:out value="${m.displayName}"/> (@<c:out value="${m.username}"/>)</option></c:forEach></select></label>
    <label class="wide">Text<textarea name="text" rows="3" required maxlength="4000"></textarea></label>
    <label>UTC time <small>(optional)</small><input type="datetime-local" step="1" name="utc"></label>
    <label>Game time <small>(optional)</small><input type="datetime-local" step="1" name="game"></label>
    <label class="check"><input type="checkbox" name="unread"> unread / live</label>
    <div><button class="btn">Add message</button></div>
  </form>
</div>

<div class="panel">
  <h2>Import messages from CSV</h2>
  <p class="muted">Columns: <code>sender,text[,utc[,game]]</code> &ndash; sender is a member's username; times like <code>2026-12-01 09:30:00</code> (UTC), optional.
     A header row is allowed. Texts with commas or line breaks go in double quotes. Nothing is imported if any row is wrong.</p>
  <form method="post" action="<c:out value='${ctx}'/>/chats/<c:out value='${gs.id}'/>/<c:out value='${conv.id}'/>/import">
    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
    <textarea name="csv" rows="8" placeholder="sender,text,utc,game&#10;alice,Did you see the report?,2026-12-01 09:30:00,1944-06-05 21:00:00&#10;bob,&quot;Yes, call me&quot;,2026-12-01 09:31:10,"></textarea>
    <label class="check"><input type="checkbox" name="unread"> import as unread / live</label>
    <button class="btn">Import</button>
  </form>
</div>
<%@ include file="/WEB-INF/jsp/_bottom.jspf" %>
