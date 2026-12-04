<%@ page contentType="text/html;charset=UTF-8" language="java" isErrorPage="true" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Error"/>
<%@ include file="/WEB-INF/jsp/_top.jspf" %>
<div class="narrow panel">
  <h1>Something went wrong</h1>
  <p><b><c:out value="${requestScope['jakarta.servlet.error.status_code']}"/></b>
     <c:out value="${requestScope['jakarta.servlet.error.message']}"/></p>
  <p><a class="btn secondary" href="#" data-back>Go back</a>
     <a class="btn secondary" href="<c:out value='${ctx}'/>/">Sessions</a></p>
</div>
<%@ include file="/WEB-INF/jsp/_bottom.jspf" %>
