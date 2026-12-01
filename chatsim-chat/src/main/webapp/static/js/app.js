import { api, post, upload, base } from './api.js';
import { h, icon, avatar, linkify, uuid, cfg, stamp, clock, dayKey, dayLabel, listTime, toast, firstName, colorFor } from './util.js';
import { t, setLocale } from './i18n.js';
import { createSocket } from './socket.js';
import { prepareImage, squareAvatar } from './images.js';

setLocale(cfg.locale);

const $ = id => document.getElementById(id);
const meId = Number(document.body.dataset.me);
const coarse = window.matchMedia('(pointer: coarse)').matches;   // phones: Enter = new line, button sends
const PAGE = 50;

const state = {
  profile: null,          // /api/me
  convs: [],              // chat list, newest activity first
  contacts: [],           // everybody else in my game session
  panel: 'list',          // sidebar: list | new | settings
  filter: '',
  cur: null,              // open conversation (see openConv)
  pending: new Map(),     // cid -> {m, file?, caption?, local?, busy?}: messages not yet confirmed by the server
  drafts: new Map(),      // convId -> unsent text
};
let openToken = 0;
let connectedOnce = false;
let bannerTimer = null;
let closedCount = 0;

const stampOf = m => stamp(m.createdAt, m.gameTime);

// ============================================================ socket
const socket = createSocket({
  url: (location.protocol === 'https:' ? 'wss://' : 'ws://') + location.host + base + '/ws',
  onFrame, onState,
});

function onState(s) {
  clearTimeout(bannerTimer);
  if (s === 'open') {
    closedCount = 0;
    $('banner').hidden = true;
    if (connectedOnce) resync(); else { connectedOnce = true; maybeMarkRead(); }
  } else {
    bannerTimer = setTimeout(() => { $('banner').textContent = t('connecting'); $('banner').hidden = false; }, 1500);
    if (s === 'closed' && ++closedCount >= 3) { closedCount = 0; api('/api/me').catch(() => {}); }   // 401 -> login page
  }
}

function onFrame(f) {
  switch (f.t) {
    case 'msg': onMsg(f.m); break;
    case 'status': onStatus(f); break;
    case 'readsync': loadConvs(); break;
    case 'error': onError(f); break;
    default: break;
  }
}

function onStatus(f) {
  const c = state.cur;
  if (!c || c.id !== f.conv) return;
  for (const u of f.u) {
    const m = c.byId.get(u.id);
    if (m && m.status !== u.s) { m.status = u.s; updateTick(m); }
  }
}

function onError(f) {
  if (f.cid && state.pending.has(f.cid)) markFailed(f.cid, f.m); else toast(f.m);
}

// ============================================================ chat list
async function loadConvs() {
  try {
    state.convs = await api('/api/conversations');
    renderListItems();
    updateTitle();
  } catch (e) { console.warn(e); }
}

function updateTitle() {
  const n = state.convs.reduce((sum, c) => sum + (c.unread || 0), 0);
  document.title = (n ? '(' + n + ') ' : '') + cfg.app;
}

function previewNodes(c) {
  if (!c.lastType) return [];
  let prefix = '';
  if (c.lastSenderId === meId) prefix = t('you') + ': ';
  else if (c.type === 'group') prefix = firstName(c.lastSenderName) + ': ';
  const nodes = [];
  if (c.lastType === 'image') nodes.push(icon('image'));
  nodes.push(h('span', null, prefix + (c.lastType === 'image' ? (c.lastBody || t('photo')) : c.lastBody)));
  return nodes;
}

function convItem(c) {
  const st = c.lastAt ? stamp(c.lastAt, c.lastGameAt) : null;
  return h('div', { class: 'item' + (state.cur && state.cur.id === c.id ? ' active' : ''), onclick: () => go('#c' + c.id) },
    avatar({ id: c.partnerId ?? c.id, name: c.title, v: c.avatarV, group: c.type === 'group', size: 'lg' }),
    h('div', { class: 'item-body' },
      h('div', { class: 'item-top' },
        h('span', { class: 'item-title' }, c.title || '?'),
        h('span', { class: 'item-time' + (c.unread ? ' unread' : '') }, st ? listTime(st) : '')),
      h('div', { class: 'item-bottom' },
        h('span', { class: 'item-preview' }, previewNodes(c)),
        c.unread ? h('span', { class: 'badge' }, c.unread) : null)));
}

function renderListItems() {
  const list = $('list');
  if (!list) return;
  const q = state.filter.trim().toLowerCase();
  const items = state.convs.filter(c => !q || (c.title || '').toLowerCase().includes(q));
  list.textContent = '';
  if (!items.length) { list.append(h('div', { class: 'empty-note' }, q ? t('noResults') : t('noChats'))); return; }
  items.forEach(c => list.append(convItem(c)));
}

/** A message arrived or was sent: move its chat to the top, update the preview and the unread counter. */
function touchConv(m, seenNow) {
  const i = state.convs.findIndex(c => c.id === m.conv);
  if (i < 0) { loadConvs(); return; }
  const c = state.convs[i];
  c.lastSenderId = m.senderId; c.lastSenderName = m.senderName; c.lastType = m.type; c.lastBody = m.body;
  c.lastAt = m.createdAt; c.lastGameAt = m.gameTime;
  if (m.senderId !== meId && !seenNow) c.unread = (c.unread || 0) + 1;
  state.convs.splice(i, 1);
  state.convs.unshift(c);
  renderListItems();
  updateTitle();
}

// ============================================================ sidebar panels
function setPanel(p) { state.panel = p; renderSidebar(); }

function renderSidebar() {
  const sb = $('sidebar');
  sb.textContent = '';
  if (state.panel === 'new') sb.append(...buildNewPanel());
  else if (state.panel === 'settings') sb.append(...buildSettingsPanel());
  else { sb.append(...buildListPanel()); renderListItems(); }
}

function panelTop(title) {
  return h('div', { class: 'top' },
    h('button', { class: 'icon-btn', title: t('back'), onclick: () => setPanel('list') }, icon('arrow_back')),
    h('strong', { class: 'grow' }, title));
}

function searchBox(value, onInput) {
  const input = h('input', { type: 'search', placeholder: t('search'), value, autocomplete: 'off' });
  input.addEventListener('input', () => onInput(input.value));
  return h('div', { class: 'search' }, icon('search'), input);
}

function buildListPanel() {
  const p = state.profile;
  const top = h('div', { class: 'top' },
    h('button', { class: 'avatar-btn', title: t('settings'), onclick: () => setPanel('settings') },
      avatar({ id: meId, name: p.displayName, v: p.avatarV, size: 'lg' })),
    h('strong', { class: 'grow brand' }, cfg.app),
    h('button', { class: 'icon-btn', title: t('newChat'), onclick: () => setPanel('new') }, icon('chat')),
    h('button', { class: 'icon-btn', title: t('settings'), onclick: () => setPanel('settings') }, icon('settings')));
  return [top, searchBox(state.filter, v => { state.filter = v; renderListItems(); }), h('div', { class: 'list', id: 'list' })];
}

function buildNewPanel() {
  const list = h('div', { class: 'list' });
  const draw = q => {
    const needle = q.trim().toLowerCase();
    const items = state.contacts.filter(u => !needle || u.displayName.toLowerCase().includes(needle));
    list.textContent = '';
    if (!items.length) { list.append(h('div', { class: 'empty-note' }, t('noContacts'))); return; }
    items.forEach(u => list.append(h('div', { class: 'item', onclick: () => startDirect(u.id) },
      avatar({ id: u.id, name: u.displayName, v: u.avatarV, size: 'lg' }),
      h('div', { class: 'item-body' },
        h('div', { class: 'item-title' }, u.displayName),
        h('div', { class: 'item-preview' }, h('span', null, u.about || ''))))));
  };
  draw('');
  api('/api/contacts').then(c => { state.contacts = c; draw(''); }).catch(() => {});
  return [panelTop(t('newChat')), searchBox('', draw), list];
}

async function startDirect(userId) {
  try {
    const c = await post('/api/direct', { userId });
    if (!state.convs.some(x => x.id === c.id)) state.convs.unshift(c);
    state.panel = 'list';
    renderSidebar();
    go('#c' + c.id);
  } catch (e) { toast(e.message); }
}

const field = (label, input) => h('div', { class: 'field' }, h('label', null, label), input);

function buildSettingsPanel() {
  const p = state.profile;
  const fileInput = h('input', { type: 'file', accept: 'image/*', hidden: true });
  fileInput.addEventListener('change', async () => {
    const f = fileInput.files[0];
    fileInput.value = '';
    if (!f) return;
    try {
      const blob = await squareAvatar(f, 256);
      const fd = new FormData();
      fd.append('file', blob, 'avatar.jpg');
      const prof = await upload('/upload/avatar', fd);
      p.avatarV = prof.avatarV;
      renderSidebar();
      toast(t('saved'));
    } catch (e) { toast(e.message); }
  });

  const name = h('input', { type: 'text', maxlength: 100, value: p.displayName, autocomplete: 'off' });
  const about = h('input', { type: 'text', maxlength: 140, value: p.about || '', autocomplete: 'off' });
  const saveProfile = async () => {
    try {
      const prof = await post('/api/settings/profile', { displayName: name.value, about: about.value });
      p.displayName = prof.displayName; p.about = prof.about;
      toast(t('saved'));
    } catch (e) { toast(e.message); }
  };

  const cur = h('input', { type: 'password', autocomplete: 'current-password' });
  const next = h('input', { type: 'password', autocomplete: 'new-password' });
  const again = h('input', { type: 'password', autocomplete: 'new-password' });
  const savePassword = async () => {
    if (next.value !== again.value) { toast(t('passwordMismatch')); return; }
    try {
      await post('/api/settings/password', { current: cur.value, password: next.value });
      cur.value = next.value = again.value = '';
      toast(t('passwordChanged'));
    } catch (e) { toast(e.message); }
  };

  const body = h('div', { class: 'panel-body' },
    h('button', { class: 'avatar-edit', onclick: () => fileInput.click() },
      avatar({ id: meId, name: p.displayName, v: p.avatarV, size: 'xl' }),
      h('span', { class: 'avatar-cam' }, icon('camera'))),
    fileInput,
    field(t('name'), name), field(t('about'), about),
    h('button', { class: 'btn', onclick: saveProfile }, t('save')),
    h('div', { class: 'section-title' }, t('changePassword')),
    field(t('currentPassword'), cur), field(t('newPassword'), next), field(t('repeatPassword'), again),
    h('button', { class: 'btn secondary', onclick: savePassword }, t('save')),
    h('div', { class: 'section-title' }, t('session')),
    h('p', { class: 'hint' }, p.sessionCode + ' · ' + p.username),
    h('button', { class: 'btn danger', onclick: () => $('logout-form').submit() }, icon('logout'), t('logout')));
  return [panelTop(t('settings')), body];
}

// ============================================================ routing  (#c<id> = open conversation)
function route() {
  const m = /^#c(\d+)$/.exec(location.hash);
  if (m) openConv(Number(m[1])); else closeConv();
}

function go(hash) {
  if (hash === (location.hash || '')) { route(); return; }
  history.pushState({ inApp: true }, '', hash || location.pathname + location.search);
  route();
}

function back() {
  if (history.state && history.state.inApp) history.back(); else go('');
}

window.addEventListener('popstate', route);

// ============================================================ conversation
async function openConv(id) {
  if (state.cur && state.cur.id === id) { $('app').classList.add('chat-open'); return; }
  saveDraft();
  const token = ++openToken;
  $('app').classList.add('chat-open');
  let info, msgs;
  try {
    [info, msgs] = await Promise.all([
      api('/api/conversations/' + id),
      api('/api/conversations/' + id + '/messages?limit=' + PAGE),
    ]);
  } catch (e) {
    if (token === openToken) { toast(e.message); go(''); }
    return;
  }
  if (token !== openToken) return;

  const entry = state.convs.find(x => x.id === id);
  state.cur = {
    id, info, msgs,
    ids: new Set(msgs.map(m => m.id)), byId: new Map(msgs.map(m => [m.id, m])),
    hasMore: msgs.length >= PAGE, loadingOlder: false,
    unreadAtOpen: entry ? entry.unread : 0, readSent: 0, bottom: true, newBelow: 0, el: null,
  };
  const c = state.cur;
  c.readSent = c.unreadAtOpen > 0 ? 0 : lastIncomingId(c);
  renderMain();
  renderAll();
  const divider = $('unread-divider');
  if (divider) { divider.scrollIntoView({ block: 'start' }); c.bottom = atBottom(); } else scrollToBottom(false);
  renderListItems();
  maybeMarkRead();
  if (!coarse) c.el.ta.focus();
}

function closeConv() {
  saveDraft();
  openToken++;
  state.cur = null;
  $('app').classList.remove('chat-open');
  renderMain();
  renderListItems();
}

function saveDraft() {
  const c = state.cur;
  if (!c || !c.el) return;
  const v = c.el.ta.value;
  if (v.trim()) state.drafts.set(c.id, v); else state.drafts.delete(c.id);
}

function renderMain() {
  const main = $('main');
  main.textContent = '';
  const c = state.cur;
  if (!c) {
    main.append(h('div', { class: 'empty-main' }, icon('chat', 'big'), h('h2', null, cfg.app), h('p', null, t('selectChat'))));
    return;
  }
  const info = c.info;
  const direct = info.type === 'direct';
  const partner = direct ? info.members.find(m => m.id !== meId) : null;
  const title = direct ? (partner ? partner.displayName : '?') : info.title;
  const subtitle = direct
    ? (partner ? partner.about : '')
    : info.members.map(m => (m.id === meId ? t('you') : m.displayName)).join(', ');

  const top = h('div', { class: 'top conv-top' },
    h('button', { class: 'icon-btn back', title: t('back'), onclick: back }, icon('arrow_back')),
    avatar({ id: partner ? partner.id : info.id, name: title, v: partner ? partner.avatarV : null, group: !direct }),
    h('div', { class: 'titles' }, h('div', { class: 'title' }, title), h('div', { class: 'subtitle' }, subtitle)));

  const list = h('div', { class: 'msg-list' });
  const scroller = h('div', { class: 'messages' }, list);
  scroller.addEventListener('scroll', onScroll, { passive: true });
  scroller.addEventListener('dragover', e => e.preventDefault());
  scroller.addEventListener('drop', e => {
    e.preventDefault();
    const f = [...(e.dataTransfer ? e.dataTransfer.files : [])].find(x => x.type.startsWith('image/'));
    if (f) openPreview(f);
  });

  const badge = h('span', { class: 'badge', hidden: true });
  const toBottom = h('button', { class: 'tobottom', title: t('scrollDown'), hidden: true, onclick: () => scrollToBottom(true) },
    icon('arrow_down'), badge);

  const ta = h('textarea', { rows: 1, placeholder: t('typeMessage'), enterkeyhint: 'send', autocomplete: 'off' });
  ta.value = state.drafts.get(c.id) || '';
  const autosize = () => { ta.style.height = 'auto'; ta.style.height = Math.min(ta.scrollHeight, 140) + 'px'; };
  ta.addEventListener('input', autosize);
  ta.addEventListener('keydown', e => {
    if (e.key === 'Enter' && !e.shiftKey && !coarse && !e.isComposing) { e.preventDefault(); submit(); }
  });
  ta.addEventListener('paste', e => {
    const f = [...(e.clipboardData ? e.clipboardData.files : [])].find(x => x.type.startsWith('image/'));
    if (f) { e.preventDefault(); openPreview(f); }
  });

  const fileIn = h('input', { type: 'file', accept: 'image/*', hidden: true });
  fileIn.addEventListener('change', () => { const f = fileIn.files[0]; fileIn.value = ''; if (f) openPreview(f); });
  const composer = h('div', { class: 'composer' },
    h('button', { class: 'icon-btn', title: t('attach'), onclick: () => fileIn.click() }, icon('attach')),
    ta,
    h('button', { class: 'icon-btn send', title: t('send'), onclick: submit }, icon('send')),
    fileIn);

  main.append(h('div', { class: 'conv' }, top, scroller, toBottom, composer));
  c.el = { scroller, list, toBottom, badge, ta, autosize };
  autosize();
}

// ------------------------------------------------------------ message rendering
function unreadIndex() {
  const c = state.cur;
  const n = c.unreadAtOpen;
  if (!n) return -1;
  const incoming = [];
  c.msgs.forEach((m, i) => { if (m.senderId !== meId) incoming.push(i); });
  return incoming.length >= n ? incoming[incoming.length - n] : -1;
}

function renderAll() {
  const c = state.cur;
  const list = c.el.list;
  list.textContent = '';
  const unreadIdx = unreadIndex();
  let prev = null;
  c.msgs.forEach((m, i) => { appendRow(m, prev, i === unreadIdx); prev = m; });
  const mine = [...state.pending.values()].map(p => p.m).filter(m => m.conv === c.id);
  mine.forEach(m => { appendRow(m, prev, false); prev = m; });
  if (!prev) list.append(h('div', { class: 'empty-chat' }, t('noMessages')));
}

function appendRow(m, prev, unreadDivider) {
  const c = state.cur;
  const st = stampOf(m);
  const newDay = !prev || dayKey(stampOf(prev)) !== dayKey(st);
  if (newDay) c.el.list.append(h('div', { class: 'day' }, dayLabel(st)));
  if (unreadDivider) c.el.list.append(h('div', { class: 'unread-divider', id: 'unread-divider' }, t('unreadMessages', { n: c.unreadAtOpen })));
  const first = newDay || unreadDivider || prev.senderId !== m.senderId;
  c.el.list.append(rowEl(m, first));
}

function tickEl(status) {
  const name = status === 'read' || status === 'delivered' ? 'done_all'
    : status === 'pending' ? 'schedule' : status === 'failed' ? 'error' : 'check';
  return icon(name, 'tick ' + status);
}

function mediaEl(m) {
  const a = m.att;
  const src = a.local || (base + '/media/attachment/' + a.id);
  const img = h('img', { src, alt: '' });
  const wrap = h('div', { class: 'media' }, img);
  if (a.w && a.h) wrap.style.aspectRatio = a.w + ' / ' + a.h;
  img.addEventListener('load', () => { if (state.cur && state.cur.bottom) scrollToBottom(false); });
  img.addEventListener('click', () => openLightbox(src));
  return wrap;
}

function rowEl(m, first) {
  const mine = m.senderId === meId;
  const group = state.cur.info.type === 'group';
  const pendingRow = m.id == null;
  const bubble = h('div', { class: 'bubble' + (m.att ? ' has-media' : '') + (m.att && !m.body ? ' media-only' : '') });
  if (!mine && first && group) {
    const s = h('div', { class: 'sender' }, m.senderName);
    s.style.color = colorFor(m.senderId);
    bubble.append(s);
  }
  if (m.att) bubble.append(mediaEl(m));
  if (m.body) bubble.append(h('div', { class: 'text' }, linkify(m.body)));
  const st = stampOf(m);
  bubble.append(h('span', { class: 'meta' },
    h('span', { class: 'time', title: m.createdAt + (m.gameTime ? '  |  game ' + m.gameTime : '') }, clock(st)),
    mine ? tickEl(m.status) : null));
  const row = h('div', {
    class: 'row ' + (mine ? 'out' : 'in') + (first ? ' first' : '') + (pendingRow ? ' pending-row' : '') + (m.status === 'failed' ? ' failed' : ''),
    'data-id': m.id, 'data-cid': m.cid,
  }, bubble);
  if (pendingRow) row.addEventListener('click', () => retry(m.cid));
  return row;
}

function findRow(m) {
  const c = state.cur;
  if (!c) return null;
  return m.id != null
    ? c.el.list.querySelector('.row[data-id="' + m.id + '"]')
    : c.el.list.querySelector('.row[data-cid="' + m.cid + '"]');
}

function updateTick(m) {
  const row = findRow(m);
  if (!row) return;
  const old = row.querySelector('.tick');
  if (old) old.replaceWith(tickEl(m.status));
  row.classList.toggle('failed', m.status === 'failed');
}

// ------------------------------------------------------------ incoming
function onMsg(m) {
  const p = m.cid ? state.pending.get(m.cid) : null;
  if (p) {
    state.pending.delete(m.cid);
    if (p.local) URL.revokeObjectURL(p.local);
    const row = state.cur && state.cur.el ? state.cur.el.list.querySelector('.row[data-cid="' + m.cid + '"]') : null;
    if (row) row.remove();
  }
  const c = state.cur;
  const viewing = !!c && c.id === m.conv;
  const seen = viewing && document.visibilityState === 'visible' && c.bottom;
  if (viewing) addServerMessage(m);
  touchConv(m, seen);
  if (viewing) maybeMarkRead();
}

function addServerMessage(m) {
  const c = state.cur;
  if (c.ids.has(m.id)) return;
  const stick = atBottom();
  const last = c.msgs[c.msgs.length - 1] || null;
  c.ids.add(m.id); c.byId.set(m.id, m); c.msgs.push(m);

  c.el.list.querySelectorAll('.row.pending-row').forEach(r => r.remove());     // pending rows always stay last
  const empty = c.el.list.querySelector('.empty-chat');
  if (empty) empty.remove();
  appendRow(m, last, false);
  let prev = m;
  for (const p of state.pending.values()) if (p.m.conv === c.id) { appendRow(p.m, prev, false); prev = p.m; }

  if (m.senderId === meId || stick) scrollToBottom(true);
  else bumpBelow();
}

function bumpBelow() {
  const c = state.cur;
  c.newBelow++;
  c.el.badge.textContent = String(c.newBelow);
  c.el.badge.hidden = false;
  c.el.toBottom.hidden = false;
}

// ------------------------------------------------------------ scrolling, paging, read marks
function atBottom() {
  const c = state.cur;
  if (!c || !c.el) return false;
  const s = c.el.scroller;
  return s.scrollHeight - s.scrollTop - s.clientHeight < 80;
}

function scrollToBottom(smooth) {
  const c = state.cur;
  if (!c) return;
  c.el.scroller.scrollTo({ top: c.el.scroller.scrollHeight, behavior: smooth ? 'smooth' : 'auto' });
  c.bottom = true;
  c.newBelow = 0;
  c.el.badge.hidden = true;
  c.el.toBottom.hidden = true;
}

function onScroll() {
  const c = state.cur;
  if (!c) return;
  c.bottom = atBottom();
  c.el.toBottom.hidden = c.bottom;
  if (c.bottom) { c.newBelow = 0; c.el.badge.hidden = true; maybeMarkRead(); }
  if (c.el.scroller.scrollTop < 80 && c.hasMore && !c.loadingOlder) loadOlder();
}

async function loadOlder() {
  const c = state.cur;
  if (!c || !c.msgs.length) return;
  c.loadingOlder = true;
  try {
    const older = await api('/api/conversations/' + c.id + '/messages?limit=' + PAGE + '&before=' + c.msgs[0].id);
    if (state.cur !== c) return;
    if (older.length < PAGE) c.hasMore = false;
    if (older.length) {
      const el = c.el.scroller;
      const prevHeight = el.scrollHeight;
      const prevTop = el.scrollTop;
      older.forEach(m => { c.ids.add(m.id); c.byId.set(m.id, m); });
      c.msgs = older.concat(c.msgs);
      renderAll();
      el.scrollTop = el.scrollHeight - prevHeight + prevTop;
    }
  } catch (e) { toast(e.message); } finally { c.loadingOlder = false; }
}

function lastIncomingId(c) {
  for (let i = c.msgs.length - 1; i >= 0; i--) if (c.msgs[i].senderId !== meId) return c.msgs[i].id;
  return 0;
}

/** Tells the server "I have seen everything up to here": only while the chat is open, visible and scrolled to the end. */
function maybeMarkRead() {
  const c = state.cur;
  if (!c || !c.el || document.visibilityState !== 'visible' || !atBottom()) return;
  const upTo = lastIncomingId(c);
  if (!upTo || upTo <= c.readSent) return;
  if (!socket.send({ t: 'read', conv: c.id, upTo })) return;
  c.readSent = upTo;
  const entry = state.convs.find(x => x.id === c.id);
  if (entry && entry.unread) { entry.unread = 0; renderListItems(); updateTitle(); }
}

document.addEventListener('visibilitychange', maybeMarkRead);
window.addEventListener('focus', maybeMarkRead);

// ------------------------------------------------------------ sending
function submit() {
  const c = state.cur;
  if (!c) return;
  const text = c.el.ta.value.trim();
  if (!text) return;
  c.el.ta.value = '';
  c.el.autosize();
  state.drafts.delete(c.id);
  sendText(text);
  c.el.ta.focus();
}

function newPending(conv, type, body, att) {
  return {
    id: null, cid: uuid(), conv, senderId: meId, senderName: state.profile.displayName, type, body,
    createdAt: new Date().toISOString(), gameTime: null, scripted: false, att, status: 'pending',
  };
}

function addPendingRow(m) {
  const c = state.cur;
  if (!c || c.id !== m.conv) return;
  const others = [...state.pending.values()].map(p => p.m).filter(x => x.conv === c.id && x !== m);
  const prev = others.length ? others[others.length - 1] : (c.msgs[c.msgs.length - 1] || null);
  const empty = c.el.list.querySelector('.empty-chat');
  if (empty) empty.remove();
  appendRow(m, prev, false);
  scrollToBottom(true);
}

function sendText(text) {
  const m = newPending(state.cur.id, 'text', text, null);
  state.pending.set(m.cid, { m });
  addPendingRow(m);
  transmit(m.cid);
}

function transmit(cid) {
  const p = state.pending.get(cid);
  if (!p) return;
  if (p.file) uploadImage(cid);
  else socket.send({ t: 'send', conv: p.m.conv, cid, body: p.m.body });     // stays "pending" while offline; resent on reconnect
}

async function uploadImage(cid) {
  const p = state.pending.get(cid);
  if (!p || p.busy) return;
  p.busy = true;
  try {
    const fd = new FormData();
    fd.append('conv', p.m.conv);
    fd.append('cid', cid);
    if (p.caption) fd.append('caption', p.caption);
    fd.append('file', p.file, p.file.name || 'image');
    onMsg(await upload('/upload/image', fd));
  } catch (e) {
    markFailed(cid, e.message);
  } finally {
    p.busy = false;
  }
}

function markFailed(cid, message) {
  const p = state.pending.get(cid);
  if (!p) return;
  p.m.status = 'failed';
  updateTick(p.m);
  toast(message || t('retryHint'));
}

function retry(cid) {
  const p = state.pending.get(cid);
  if (!p || p.m.status !== 'failed') return;
  p.m.status = 'pending';
  updateTick(p.m);
  transmit(cid);
}

async function sendImage(file, caption) {
  const c = state.cur;
  if (!c) return;
  let blob = file;
  try { blob = await prepareImage(file); } catch { /* send the original */ }
  const local = URL.createObjectURL(blob);
  const m = newPending(c.id, 'image', caption.trim() || null, { id: null, local, w: null, h: null });
  state.pending.set(m.cid, { m, file: blob, caption: m.body, local });
  addPendingRow(m);
  transmit(m.cid);
}

// ------------------------------------------------------------ image preview + lightbox
function openPreview(file) {
  if (!file || !file.type.startsWith('image/')) { toast(t('imageOnly')); return; }
  const url = URL.createObjectURL(file);
  const caption = h('input', { type: 'text', maxlength: 1000, placeholder: t('addCaption'), autocomplete: 'off' });
  const onKey = e => { if (e.key === 'Escape') close(); };
  const close = () => { overlay.remove(); URL.revokeObjectURL(url); document.removeEventListener('keydown', onKey); };
  const confirm = () => { const text = caption.value; close(); sendImage(file, text); };
  caption.addEventListener('keydown', e => { if (e.key === 'Enter') { e.preventDefault(); confirm(); } });
  const overlay = h('div', { class: 'modal' },
    h('div', { class: 'modal-card' },
      h('img', { src: url, alt: '' }),
      caption,
      h('div', { class: 'modal-actions' },
        h('button', { class: 'btn secondary', onclick: close }, t('cancel')),
        h('button', { class: 'btn', onclick: confirm }, icon('send'), t('send')))));
  document.addEventListener('keydown', onKey);
  document.body.append(overlay);
  caption.focus();
}

function openLightbox(src) {
  const lb = $('lightbox');
  lb.textContent = '';
  lb.append(h('img', { src, alt: '' }));
  lb.hidden = false;
}
$('lightbox').addEventListener('click', () => { $('lightbox').hidden = true; });
document.addEventListener('keydown', e => { if (e.key === 'Escape') $('lightbox').hidden = true; });

// ============================================================ reconnect
async function resync() {
  try {
    await loadConvs();
    const c = state.cur;
    if (c && c.el) {
      const fresh = await api('/api/conversations/' + c.id + '/messages?limit=' + PAGE);
      let added = false;
      for (const m of fresh) {
        if (m.cid && state.pending.has(m.cid)) {                       // stored by the server, echo got lost
          const p = state.pending.get(m.cid);
          state.pending.delete(m.cid);
          if (p.local) URL.revokeObjectURL(p.local);
        }
        const old = c.byId.get(m.id);
        if (!old) { c.ids.add(m.id); c.byId.set(m.id, m); c.msgs.push(m); added = true; }
        else if (old.status !== m.status) { old.status = m.status; updateTick(old); }
      }
      if (added) {
        c.msgs.sort((a, b) => a.id - b.id);
        const stick = atBottom();
        renderAll();
        if (stick) scrollToBottom(false);
      }
      maybeMarkRead();
    }
    for (const cid of [...state.pending.keys()]) transmit(cid);
  } catch (e) { console.warn('resync failed', e); }
}

// ============================================================ start
async function init() {
  try {
    const [profile, convs, contacts] = await Promise.all([api('/api/me'), api('/api/conversations'), api('/api/contacts')]);
    state.profile = profile;
    state.convs = convs;
    state.contacts = contacts;
  } catch (e) {
    toast(e.message);
    return;
  }
  renderSidebar();
  updateTitle();
  route();
  socket.start();
  if ('serviceWorker' in navigator) navigator.serviceWorker.register(base + '/sw.js').catch(() => {});
}

init();
