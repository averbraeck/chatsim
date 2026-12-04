<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<%-- Printable player cards. Expects: cards (uid, username, displayName, password|null, hasQr), gs, appName. --%>
<div class="cards">
  <c:forEach var="c" items="${cards}">
    <div class="card">
      <div class="card-app"><c:out value="${appName}"/> &middot; <c:out value="${gs.name}"/></div>
      <div class="card-name"><c:out value="${c.displayName}"/></div>
      <c:if test="${c.hasQr}">
        <img class="card-qr" src="<c:out value='${ctx}'/>/qr/png?u=<c:out value='${c.uid}'/>" alt="QR code">
        <div class="card-small">Scan with your phone camera to sign in</div>
      </c:if>
      <div class="card-creds">
        session <b><c:out value="${gs.code}"/></b> &middot; user <b><c:out value="${c.username}"/></b>
        <c:if test="${not empty c.password}"> &middot; password <b><c:out value="${c.password}"/></b></c:if>
      </div>
    </div>
  </c:forEach>
</div>
