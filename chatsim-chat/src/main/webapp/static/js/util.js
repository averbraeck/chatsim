import { base } from './api.js';
import { t } from './i18n.js';

const SVG_NS = 'http://www.w3.org/2000/svg';

export const cfg = {
  locale: document.body.dataset.locale || 'en',
  time: document.body.dataset.time || 'local',   // local | game
  app: document.body.dataset.app || 'Chat',
};

/** Tiny DOM builder: h('div', {class:'x', onclick: fn, 'data-id': 5}, child, 'text', [more]). Never uses innerHTML. */
export function h(tag, attrs, ...kids) {
  const el = document.createElement(tag);
  if (attrs) {
    for (const [k, v] of Object.entries(attrs)) {
      if (v == null || v === false) continue;
      if (k === 'class') el.className = v;
      else if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2), v);
      else if (v === true) el.setAttribute(k, '');
      else el.setAttribute(k, v);
    }
  }
  for (const kid of kids.flat()) {
    if (kid == null || kid === false) continue;
    el.append(kid.nodeType ? kid : String(kid));
  }
  return el;
}

/** Icon from the inline sprite (WEB-INF/jsp/icons.jspf): icon('send'). */
export function icon(name, cls = '') {
  const svg = document.createElementNS(SVG_NS, 'svg');
  svg.setAttribute('class', ('ic ' + cls).trim());
  svg.setAttribute('aria-hidden', 'true');
  const use = document.createElementNS(SVG_NS, 'use');
  use.setAttribute('href', '#i-' + name);
  svg.append(use);
  return svg;
}

// ---------------------------------------------------------------- avatars
const PALETTE = ['#6b7cff', '#e8710a', '#1fa855', '#c2185b', '#00897b', '#8e24aa', '#d84315', '#3949ab', '#7cb342', '#00838f'];
export const colorFor = id => PALETTE[Math.abs(Number(id) || 0) % PALETTE.length];

export function initials(name) {
  const parts = String(name || '?').trim().split(/\s+/);
  const first = parts[0] ? parts[0][0] : '?';
  const last = parts.length > 1 ? parts[parts.length - 1][0] : '';
  return (first + last).toUpperCase();
}

export const firstName = name => String(name || '').trim().split(/\s+/)[0];

/** avatar({id, name, v, group, size:'lg'|'xl'}): photo when v is set, else coloured initials / group icon. */
export function avatar({ id, name, v, group = false, size = '' }) {
  const el = h('div', { class: ('avatar ' + size).trim() });
  el.style.background = colorFor(id);
  const fallback = () => { el.textContent = ''; if (group) el.append(icon('group')); else el.textContent = initials(name); };
  if (group) { fallback(); return el; }
  if (v) {
    const img = h('img', { src: base + '/media/avatar/' + id + '?v=' + v, alt: '' });
    img.addEventListener('error', fallback);
    el.append(img);
  } else {
    fallback();
  }
  return el;
}

// ---------------------------------------------------------------- text
const URL_RE = /\bhttps?:\/\/[^\s<]+[^\s<.,;:!?)\]'"]/gi;

/** Plain text -> fragment with clickable http(s) links (text nodes only, so nothing can inject markup). */
export function linkify(text) {
  const frag = document.createDocumentFragment();
  let last = 0;
  for (const m of text.matchAll(URL_RE)) {
    if (m.index > last) frag.append(text.slice(last, m.index));
    frag.append(h('a', { href: m[0], target: '_blank', rel: 'noopener noreferrer' }, m[0]));
    last = m.index + m[0].length;
  }
  if (last < text.length) frag.append(text.slice(last));
  return frag;
}

export function uuid() {
  if (window.crypto && crypto.randomUUID) return crypto.randomUUID();   // only in secure contexts
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, c => {
    const r = Math.random() * 16 | 0;
    return (c === 'x' ? r : (r & 3 | 8)).toString(16);
  });
}

// ---------------------------------------------------------------- time
/**
 * What to show for a message: the viewer's local time, or (chat.timeDisplay=game and a game time exists)
 * the game time, which is plain UTC and therefore formatted with timeZone 'UTC'.
 */
export function stamp(createdIso, gameIso) {
  if (cfg.time === 'game' && gameIso) return { date: new Date(gameIso), tz: 'UTC' };
  return { date: new Date(createdIso), tz: undefined };
}

export const clock = st => st.date.toLocaleTimeString(cfg.locale, { hour: '2-digit', minute: '2-digit', timeZone: st.tz });

export const dayKey = st =>
  new Intl.DateTimeFormat('en-CA', { year: 'numeric', month: '2-digit', day: '2-digit', timeZone: st.tz }).format(st.date);

export function dayLabel(st) {
  if (st.tz === 'UTC') {
    return st.date.toLocaleDateString(cfg.locale, { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric', timeZone: 'UTC' });
  }
  const now = new Date();
  const key = dayKey(st);
  if (key === dayKey({ date: now })) return t('today');
  if (key === dayKey({ date: new Date(now.getTime() - 864e5) })) return t('yesterday');
  if ((now - st.date) / 864e5 < 6) return st.date.toLocaleDateString(cfg.locale, { weekday: 'long' });
  return st.date.toLocaleDateString(cfg.locale, { day: 'numeric', month: 'long', year: 'numeric' });
}

/** Short time for the chat list: clock today, "Yesterday", else a date. */
export function listTime(st) {
  if (st.tz === 'UTC') {
    return st.date.toLocaleDateString(cfg.locale, { day: 'numeric', month: 'short', timeZone: 'UTC' }) + ' ' + clock(st);
  }
  const key = dayKey(st);
  if (key === dayKey({ date: new Date() })) return clock(st);
  if (key === dayKey({ date: new Date(Date.now() - 864e5) })) return t('yesterday');
  return st.date.toLocaleDateString(cfg.locale, { day: '2-digit', month: '2-digit', year: 'numeric' });
}

// ---------------------------------------------------------------- toast
let toastTimer;
export function toast(message) {
  const el = document.getElementById('toast');
  if (!el) return;
  el.textContent = message;
  el.hidden = false;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { el.hidden = true; }, 3500);
}
