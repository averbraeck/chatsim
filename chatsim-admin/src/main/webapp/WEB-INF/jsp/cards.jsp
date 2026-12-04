<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="QR cards"/>
<%@ include file="/WEB-INF/jsp/_top.jspf" %>
<div class="noprint">
  <h1>QR cards</h1>
  <p class="muted">One card per player (8 per A4 page, cut along the dotted lines). The QR code signs the player in and opens their chats;
     the card also carries the session code and username for password sign-in. Passwords are not on these cards because they are not stored;
     create users or reset a password to get cards that include one.</p>
  <c:if test="${empty chatUrl}"><div class="flash error">chat.publicUrl is not set in the configuration file, so the QR codes cannot be created.</div></c:if>
  <p><button class="btn" data-print>Print</button>
     <a class="btn secondary" href="<c:out value='${ctx}'/>/qr/cards/<c:out value='${gs.id}'/>?npc=1">Include NPCs</a>
     <a class="btn secondary" href="<c:out value='${ctx}'/>/qr/cards/<c:out value='${gs.id}'/>">Players only</a>
     <span class="muted"><c:out value="${cards.size()}"/> cards</span></p>
</div>
<%@ include file="/WEB-INF/jsp/_cards.jspf" %>
<%@ include file="/WEB-INF/jsp/_bottom.jspf" %>
