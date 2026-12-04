<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Messages"/>
<%@ include file="/WEB-INF/jsp/_top.jspf" %>
<h1>Messages</h1>
<div class="panel">
  <form method="get" action="<c:out value='${ctx}'/>/messages/<c:out value='${gs.id}'/>" class="grid">
    <label>Chat<select name="conv"><option value="">all</option>
      <c:forEach var="o" items="${chatOptions}"><option value="<c:out value='${o.id}'/>" ${fConv == o.id.toString() ? 'selected' : ''}><c:out value="${o.label}"/></option></c:forEach></select></label>
    <label>Sender<select name="user"><option value="">anyone</option>
      <c:forEach var="o" items="${userOptions}"><option value="<c:out value='${o.id}'/>" ${fUser == o.id.toString() ? 'selected' : ''}><c:out value="${o.displayName}"/> (@<c:out value="${o.username}"/>)</option></c:forEach></select></label>
    <label>Text contains<input name="q" value="<c:out value='${fQ}'/>"></label>
    <label>From (UTC)<input type="datetime-local" step="1" name="from" value="<c:out value='${fFrom}'/>"></label>
    <label>To (UTC)<input type="datetime-local" step="1" name="to" value="<c:out value='${fTo}'/>"></label>
    <div><button class="btn">Search</button></div>
  </form>
</div>
<div class="panel">
  <p class="muted"><c:out value="${total}"/> messages &middot; page <c:out value="${page}"/> of <c:out value="${pages}"/> &middot; newest first</p>
  <table>
    <thead><tr><th>UTC</th><th>Game</th><th>Chat</th><th>From</th><th>Message</th><th title="read / delivered / recipients">R/D/N</th></tr></thead>
    <tbody>
    <c:forEach var="m" items="${msgs}">
      <tr>
        <td class="nowrap"><c:out value="${m.utc}"/></td><td class="nowrap"><c:out value="${m.game}"/></td>
        <td><a href="<c:out value='${ctx}'/>/chats/<c:out value='${gs.id}'/>/<c:out value='${m.convId}'/>"><c:out value="${m.conv}"/></a></td>
        <td class="nowrap"><c:out value="${m.senderName}"/></td>
        <td class="msg">
          <c:if test="${not empty m.attId}"><a href="<c:out value='${ctx}'/>/messages/<c:out value='${gs.id}'/>/attachment/<c:out value='${m.attId}'/>" target="_blank"><img class="thumb" src="<c:out value='${ctx}'/>/messages/<c:out value='${gs.id}'/>/attachment/<c:out value='${m.attId}'/>" alt="image"></a></c:if>
          <c:out value="${m.body}"/><c:if test="${m.scripted}"> <span class="tag">scripted</span></c:if>
        </td>
        <td class="nowrap"><c:out value="${m.receipts}"/></td>
      </tr>
    </c:forEach>
    <c:if test="${empty msgs}"><tr><td colspan="6" class="muted">No messages match.</td></tr></c:if>
    </tbody>
  </table>
  <p class="pager">
    <c:if test="${page > 1}"><a class="btn small secondary" href="<c:out value='${ctx}'/>/messages/<c:out value='${gs.id}'/>?<c:out value='${baseQuery}'/>&amp;page=<c:out value='${page - 1}'/>">&larr; newer</a></c:if>
    <c:if test="${page < pages}"><a class="btn small secondary" href="<c:out value='${ctx}'/>/messages/<c:out value='${gs.id}'/>?<c:out value='${baseQuery}'/>&amp;page=<c:out value='${page + 1}'/>">older &rarr;</a></c:if>
  </p>
</div>
<%@ include file="/WEB-INF/jsp/_bottom.jspf" %>
