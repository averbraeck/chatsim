// WebSocket with automatic reconnect (exponential backoff), heartbeat and wake-up on tab focus / network return.
export function createSocket({ url, onFrame, onState }) {
  let ws = null;
  let attempts = 0;
  let timer = null;

  function connect() {
    clearTimeout(timer);
    if (ws && ws.readyState <= 1) return;            // connecting or open
    onState('connecting');
    ws = new WebSocket(url);
    ws.onopen = () => { attempts = 0; onState('open'); };
    ws.onmessage = ev => {
      try { onFrame(JSON.parse(ev.data)); } catch (e) { console.error('bad frame', e); }
    };
    ws.onclose = () => {
      onState('closed');
      timer = setTimeout(connect, Math.min(15000, 500 * 2 ** attempts++));
    };
    ws.onerror = () => { try { ws.close(); } catch { /* ignore */ } };
  }

  setInterval(() => { if (ws && ws.readyState === 1) ws.send('{"t":"ping"}'); }, 30000);
  window.addEventListener('online', connect);
  document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'visible') connect(); });

  return {
    start: connect,
    send(obj) {
      if (ws && ws.readyState === 1) { ws.send(JSON.stringify(obj)); return true; }
      return false;
    },
    get open() { return !!ws && ws.readyState === 1; },
  };
}
