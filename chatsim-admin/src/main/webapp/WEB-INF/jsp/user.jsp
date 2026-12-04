<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="${u.username}"/>
<%@ include file="/WEB-INF/jsp/_top.jspf" %>
<p><a href="<c:out value='${ctx}'/>/users/<c:out value='${gs.id}'/>">&larr; all users</a></p>
<h1><c:out value="${u.displayName}"/> <small class="muted">@<c:out value="${u.username}"/></small></h1>
<p class="muted">created <c:out value="${u.created}"/> UTC
   <c:if test="${not empty u.lastLogin}">&middot; last login <c:out value="${u.lastLogin}"/> UTC</c:if></p>

<div class="panel">
  <h2>Profile</h2>
  <form method="post" action="<c:out value='${ctx}'/>/users/<c:out value='${gs.id}'/>/<c:out value='${u.id}'/>/update" class="grid">
    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
    <label>Display name<input name="displayName" value="<c:out value='${u.displayName}'/>" required maxlength="100"></label>
    <label>About<input name="about" value="<c:out value='${u.about}'/>" maxlength="140"></label>
    <label class="check"><input type="checkbox" name="npc" ${u.npc ? 'checked' : ''}> NPC (scripted character)</label>
    <label class="check"><input type="checkbox" name="active" ${u.active ? 'checked' : ''}> active (a disabled user cannot sign in; the history stays)</label>
    <div><button class="btn">Save</button></div>
  </form>
</div>

<div class="panel">
  <h2>Password</h2>
  <form method="post" action="<c:out value='${ctx}'/>/users/<c:out value='${gs.id}'/>/<c:out value='${u.id}'/>/password" class="grid" data-confirm="Set a new password for this user?">
    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
    <label>New password <small>(empty = generate one)</small><input name="password" autocomplete="off"></label>
    <div><button class="btn secondary">Reset password</button></div>
  </form>
</div>

<div class="panel">
  <h2>QR login</h2>
  <c:choose>
    <c:when test="${u.hasQr}">
      <div class="row">
        <img class="qr" src="<c:out value='${ctx}'/>/qr/png?u=<c:out value='${u.id}'/>" alt="QR code">
        <div>
          <p class="muted">Scanning opens the chat and signs this user in. Treat the code like a password.</p>
          <p><a class="btn secondary" href="<c:out value='${ctx}'/>/qr/cards/<c:out value='${gs.id}'/>?u=<c:out value='${u.id}'/>&npc=1">Printable card</a></p>
          <form method="post" action="<c:out value='${ctx}'/>/users/<c:out value='${gs.id}'/>/<c:out value='${u.id}'/>/qr" class="inline" data-confirm="Create a new QR code? The old printed code stops working.">
            <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>"><input type="hidden" name="action" value="regenerate">
            <button class="btn secondary">New QR code</button></form>
          <form method="post" action="<c:out value='${ctx}'/>/users/<c:out value='${gs.id}'/>/<c:out value='${u.id}'/>/qr" class="inline" data-confirm="Disable QR login for this user?">
            <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>"><input type="hidden" name="action" value="disable">
            <button class="btn danger">Disable QR login</button></form>
        </div>
      </div>
    </c:when>
    <c:otherwise>
      <p class="muted">QR login is switched off for this user.</p>
      <form method="post" action="<c:out value='${ctx}'/>/users/<c:out value='${gs.id}'/>/<c:out value='${u.id}'/>/qr" class="inline">
        <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>"><input type="hidden" name="action" value="regenerate">
        <button class="btn">Enable QR login</button></form>
    </c:otherwise>
  </c:choose>
</div>
<%@ include file="/WEB-INF/jsp/_bottom.jspf" %>
