<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="pageTitle" value="Export"/>
<%@ include file="/WEB-INF/jsp/_top.jspf" %>
<h1>Export for analysis</h1>
<p class="muted">CSV files, UTF-8, one session at a time. Times are UTC with millisecond precision; <i>game</i> columns hold the in-game time of the session's clock.
   <b>Raw</b> is exact (use it with R, Python/pandas, a database import). <b>Excel-safe</b> prefixes text that starts with = + - @ with an apostrophe, so a message
   typed by a player can never run as a formula when the file is opened in Excel.</p>
<div class="panel">
  <table>
    <thead><tr><th>File</th><th>Contents</th><th></th></tr></thead>
    <tbody>
      <tr>
        <td><b>messages.csv</b></td>
        <td>All messages: time, game time, chat, sender, text, image info, scripted flag</td>
        <td class="nowrap">
          <a class="btn small" href="<c:out value='${ctx}'/>/export/<c:out value='${gs.id}'/>/messages.csv">Raw</a>
          <a class="btn small secondary" href="<c:out value='${ctx}'/>/export/<c:out value='${gs.id}'/>/messages.csv?excel=1">Excel-safe</a>
        </td>
      </tr>
      <tr>
        <td><b>receipts.csv</b></td>
        <td>One row per message and recipient: delivered and read times, read delay</td>
        <td class="nowrap">
          <a class="btn small" href="<c:out value='${ctx}'/>/export/<c:out value='${gs.id}'/>/receipts.csv">Raw</a>
          <a class="btn small secondary" href="<c:out value='${ctx}'/>/export/<c:out value='${gs.id}'/>/receipts.csv?excel=1">Excel-safe</a>
        </td>
      </tr>
      <tr>
        <td><b>users.csv</b></td>
        <td>Users of this session</td>
        <td class="nowrap">
          <a class="btn small" href="<c:out value='${ctx}'/>/export/<c:out value='${gs.id}'/>/users.csv">Raw</a>
          <a class="btn small secondary" href="<c:out value='${ctx}'/>/export/<c:out value='${gs.id}'/>/users.csv?excel=1">Excel-safe</a>
        </td>
      </tr>
      <tr>
        <td><b>logins.csv</b></td>
        <td>Sign-ins, failures and logouts (IP, browser)</td>
        <td class="nowrap">
          <a class="btn small" href="<c:out value='${ctx}'/>/export/<c:out value='${gs.id}'/>/logins.csv">Raw</a>
          <a class="btn small secondary" href="<c:out value='${ctx}'/>/export/<c:out value='${gs.id}'/>/logins.csv?excel=1">Excel-safe</a>
        </td>
      </tr>
    </tbody>
  </table>
  <p class="muted">Direct database access: the views <code>v_message_export</code>, <code>v_receipt_export</code> and <code>v_user_export</code> contain the same data (always filter on <code>session_code</code>).</p>
</div>
<%@ include file="/WEB-INF/jsp/_bottom.jspf" %>
