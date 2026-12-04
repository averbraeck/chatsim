<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="${gs.code}" scope="request"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<jsp:include page="/WEB-INF/jsp/_top.jsp"/>
<h1><c:out value="${gs.name}"/> <span class="status status-${gs.status}"><c:out value="${gs.status}"/></span></h1>
<p class="muted">
  <c:out value="${gs.nUsers}"/> users &middot; <c:out value="${gs.nChats}"/> chats &middot; <c:out value="${gs.nMessages}"/> messages &middot;
  created <c:out value="${gs.created}"/> UTC
  <c:if test="${not empty gs.started}">&middot; first activated <c:out value="${gs.started}"/></c:if>
  <c:if test="${not empty gs.ended}">&middot; closed <c:out value="${gs.ended}"/></c:if>
</p>

<div class="panel">
  <h2>Status</h2>
  <p class="muted"><b>preparing</b>: players cannot sign in yet (set up users, chats and pre-filled messages). <b>active</b>: players can sign in and chat.
     <b>closed</b>: nobody can sign in; everything stays available for analysis. Players who are signed in are signed out within about 30 seconds of a change.</p>
  <div class="row">
  <c:forEach var="st" items="preparing,active,closed">
    <form method="post" action="<c:out value='${ctx}'/>/session/<c:out value='${gs.id}'/>/status" class="inline">
      <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>"><input type="hidden" name="status" value="<c:out value='${st}'/>">
      <button class="btn ${gs.status == st ? '' : 'secondary'}" ${gs.status == st ? 'disabled' : ''}><c:out value="${st}"/></button>
    </form>
  </c:forEach>
  </div>
</div>

<div class="panel">
  <h2>Settings</h2>
  <form method="post" action="<c:out value='${ctx}'/>/session/<c:out value='${gs.id}'/>/settings" class="grid">
    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
    <label>Code<input name="code" value="<c:out value='${gs.code}'/>" required maxlength="20" pattern="[A-Za-z0-9_\-]{2,20}"></label>
    <label>Name<input name="name" value="<c:out value='${gs.name}'/>" required maxlength="100"></label>
    <label class="wide">Description<input name="description" value="<c:out value='${gs.description}'/>" maxlength="500"></label>
    <div><button class="btn">Save</button></div>
  </form>
</div>

<div class="panel">
  <h2>Game clock</h2>
  <p class="muted">Every message and read receipt is stamped with real UTC time and, when a clock is set, with this session's game time.
     <b>none</b>: no game time. <b>scaled</b>: game time = start + (real time &minus; real start) &times; speed. All times are UTC.</p>
  <form method="post" action="<c:out value='${ctx}'/>/session/<c:out value='${gs.id}'/>/clock" class="grid">
    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
    <label>Mode
      <select name="mode">
        <option value="none" ${gs.clockMode == 'none' ? 'selected' : ''}>none</option>
        <option value="scaled" ${gs.clockMode == 'scaled' ? 'selected' : ''}>scaled</option>
      </select></label>
    <label>Game time at the start<input type="datetime-local" step="1" name="gameStart" value="<c:out value='${gs.gameStart}'/>"></label>
    <label>Real (UTC) moment the clock starts<input type="datetime-local" step="1" name="realStart" value="<c:out value='${gs.realStart}'/>"></label>
    <label>Speed <small>(game seconds per real second)</small><input name="speed" value="<c:out value='${gs.speed}'/>"></label>
    <label class="check"><input type="checkbox" name="startNow"> start the clock now (ignores the real start above)</label>
    <div><button class="btn">Save clock</button></div>
  </form>
</div>
<jsp:include page="/WEB-INF/jsp/_bottom.jsp"/>
