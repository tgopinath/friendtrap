// Small UI toolkit shared by every page: safe DOM builder, icons, toasts, dialogs, sharing.
import { config } from './config.js';

/** Safe element builder. Strings become text nodes (never HTML). attrs: class, on*, dataset, aria-*, etc. */
export function h(tag, attrs, ...children) {
  const el = document.createElement(tag);
  if (attrs && (typeof attrs !== 'object' || attrs instanceof Node || Array.isArray(attrs))) {
    children.unshift(attrs);
    attrs = null;
  }
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v === undefined || v === null || v === false) continue;
    if (k === 'class') el.className = v;
    else if (k === 'dataset') Object.assign(el.dataset, v);
    else if (k === 'style' && typeof v === 'object') Object.assign(el.style, v);
    else if (k === 'html') el.innerHTML = v; // only for trusted constants (icons)
    else if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2).toLowerCase(), v);
    else if (v === true) el.setAttribute(k, '');
    else el.setAttribute(k, String(v));
  }
  append(el, children);
  return el;
}

function append(el, children) {
  for (const c of children.flat(Infinity)) {
    if (c === null || c === undefined || c === false) continue;
    el.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
}

export const $ = (sel, root = document) => root.querySelector(sel);
export const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];

// ---- Icons (trusted constant SVG strings) -------------------------------------------------
const P = {
  close: '<path d="M6 6l12 12M18 6L6 18"/>',
  back: '<path d="M15 5l-7 7 7 7"/>',
  next: '<path d="M9 5l7 7-7 7"/>',
  share: '<path d="M12 3v12M7 8l5-5 5 5"/><path d="M5 13v5a2 2 0 002 2h10a2 2 0 002-2v-5"/>',
  download: '<path d="M12 4v11M7 10l5 5 5-5"/><path d="M5 20h14"/>',
  check: '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
  x: '<path d="M7 7l10 10M17 7L7 17"/>',
  flag: '<path d="M5 21V4M5 4h11l-2 4 2 4H5"/>',
  search: '<circle cx="11" cy="11" r="6.5"/><path d="M20 20l-4.2-4.2"/>',
  refresh: '<path d="M20 11a8 8 0 10-2.3 5.7"/><path d="M20 4v7h-7"/>',
  play: '<path d="M8 5.5v13l11-6.5z" fill="currentColor" stroke="none"/>',
  users: '<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20c.8-3.6 3.4-5.5 6.5-5.5s5.7 1.9 6.5 5.5"/><path d="M16 4.8a3.4 3.4 0 010 6.4M18.5 14.8c1.6.8 2.6 2.5 3 5.2"/>',
  trophy: '<path d="M8 4h8v5a4 4 0 01-8 0z"/><path d="M8 6H5a3 3 0 003 4M16 6h3a3 3 0 01-3 4M12 13v4M8.5 20h7M10 17h4"/>',
  sparkle: '<path d="M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z"/>',
  link: '<path d="M10 14a4.5 4.5 0 006.4 0l3-3a4.5 4.5 0 00-6.4-6.4l-1 1"/><path d="M14 10a4.5 4.5 0 00-6.4 0l-3 3a4.5 4.5 0 006.4 6.4l1-1"/>',
  swords: '<path d="M4 4l9 9M4 4v4M4 4h4M20 4l-9 9M20 4v4M20 4h-4M7 17l-3 3M17 17l3 3M9.5 14.5l-2.5 2.5M14.5 14.5l2.5 2.5"/>',
  camera: '<path d="M4 8h3l2-3h6l2 3h3v11H4z"/><circle cx="12" cy="13" r="3.5"/>',
  app: '<rect x="6" y="2.5" width="12" height="19" rx="3"/><path d="M10.5 18.5h3"/>',
  menu: '<path d="M4 7h16M4 12h16M4 17h16"/>',
  more: '<circle cx="5" cy="12" r="1.6" fill="currentColor" stroke="none"/><circle cx="12" cy="12" r="1.6" fill="currentColor" stroke="none"/><circle cx="19" cy="12" r="1.6" fill="currentColor" stroke="none"/>',
  wifiOff: '<path d="M3 3l18 18M8.5 16.5a5 5 0 017 0M5 12.5a10 10 0 015.2-2.7M14 9.9a10 10 0 015 2.6M2 8.8a15 15 0 015-2.9M12 5a15 15 0 0110 3.8"/><circle cx="12" cy="20" r="1" fill="currentColor" stroke="none"/>',
  lock: '<rect x="5" y="10.5" width="14" height="10" rx="2.5"/><path d="M8 10.5V8a4 4 0 018 0v2.5"/>',
  chart: '<path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/>',
  inbox: '<path d="M3 13l3-8h12l3 8v6H3z"/><path d="M3 13h5l1.5 2.5h5L16 13h5"/>',
  quiz: '<rect x="4" y="3" width="16" height="18" rx="3"/><path d="M9 8h6M9 12h6M9 16h3"/>',
  logout: '<path d="M14 4h4a2 2 0 012 2v12a2 2 0 01-2 2h-4M10 16l-4-4 4-4M6 12h10"/>',
  google: '',
};

export function icon(name, { size = 24, label } = {}) {
  const span = document.createElement('span');
  span.className = 'icon';
  if (label) {
    span.setAttribute('role', 'img');
    span.setAttribute('aria-label', label);
  } else span.setAttribute('aria-hidden', 'true');
  span.innerHTML = `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" focusable="false">${P[name] || ''}</svg>`;
  return span;
}

export const LOGO_SVG = `<svg viewBox="0 0 64 64" width="100%" height="100%" aria-hidden="true" focusable="false"><defs><linearGradient id="ftg" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#7657F6"/><stop offset="1" stop-color="#FF5C93"/></linearGradient></defs><rect width="64" height="64" rx="18" fill="url(#ftg)"/><path d="M32 49s-15-8.6-15-20.2C17 23 21 19 26 19c2.8 0 4.8 1.3 6 3.3 1.2-2 3.2-3.3 6-3.3 5 0 9 4 9 9.8C47 40.4 32 49 32 49z" fill="#fff"/><path d="M28.4 29.2a3.6 3.6 0 117 1.2c-.5 1.6-2.4 2.1-3 3.4v1" fill="none" stroke="#7657F6" stroke-width="3" stroke-linecap="round"/><circle cx="32.4" cy="39" r="1.9" fill="#7657F6"/><circle cx="50" cy="14" r="4" fill="#FFC857"/></svg>`;

export function logo(size = 32) {
  return h('span', { class: 'logo-mark', style: { width: `${size}px`, height: `${size}px` }, html: LOGO_SVG });
}

// ---- Formatting ----------------------------------------------------------------------------
export function initials(name = '') {
  const parts = String(name).trim().split(/\s+/).filter(Boolean);
  return (parts[0]?.[0] || '?').toUpperCase() + (parts[1]?.[0] || '').toUpperCase();
}

export function avatar(name, url, size = 48) {
  const el = h('span', {
    class: 'avatar',
    style: { width: `${size}px`, height: `${size}px`, fontSize: `${Math.round(size * 0.38)}px` },
    'aria-hidden': 'true',
  });
  el.textContent = initials(name);
  if (url && /^https?:\/\//.test(url)) {
    const img = h('img', { src: url, alt: '', loading: 'lazy', referrerpolicy: 'no-referrer' });
    img.addEventListener('error', () => img.remove());
    el.append(img);
  }
  return el;
}

export function formatCount(n) {
  n = Number(n) || 0;
  if (n >= 1e6) return `${(n / 1e6).toFixed(n >= 1e7 ? 0 : 1).replace(/\.0$/, '')}M`;
  if (n >= 1e3) return `${(n / 1e3).toFixed(n >= 1e4 ? 0 : 1).replace(/\.0$/, '')}K`;
  return String(n);
}

/** Accepts Firestore Timestamp, {_seconds}, {seconds}, millis or ISO string. */
export function toDate(v) {
  if (!v) return null;
  if (v instanceof Date) return v;
  if (typeof v.toDate === 'function') return v.toDate();
  if (typeof v === 'number') return new Date(v);
  if (typeof v === 'string') return new Date(v);
  const s = v._seconds ?? v.seconds;
  if (typeof s === 'number') return new Date(s * 1000);
  return null;
}

export function formatDate(v) {
  const d = toDate(v);
  if (!d || Number.isNaN(d.getTime())) return '—';
  return d.toLocaleString(undefined, { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' });
}

export const reducedMotion = () => matchMedia('(prefers-reduced-motion: reduce)').matches;

// ---- Live region + toasts --------------------------------------------------------------------
let liveRegion;
export function announce(msg) {
  if (!liveRegion) {
    liveRegion = h('div', { class: 'sr-only', 'aria-live': 'polite', 'aria-atomic': 'true' });
    document.body.append(liveRegion);
  }
  liveRegion.textContent = '';
  setTimeout(() => (liveRegion.textContent = msg), 30);
}

let toastHost;
export function toast(message, { type = 'info', duration = 3200 } = {}) {
  if (!toastHost) {
    toastHost = h('div', { class: 'toast-host', role: 'status', 'aria-live': 'polite' });
    document.body.append(toastHost);
  }
  const t = h('div', { class: `toast toast--${type}` }, message);
  toastHost.append(t);
  requestAnimationFrame(() => t.classList.add('is-in'));
  setTimeout(() => {
    t.classList.remove('is-in');
    setTimeout(() => t.remove(), 300);
  }, duration);
}

// ---- Dialogs (native <dialog>: focus trap + Esc handled by the browser) --------------------
export function openDialog({ title, body, actions = [], className = '', onClose } = {}) {
  const titleId = `dlg-${Math.random().toString(36).slice(2, 8)}`;
  const dlg = h('dialog', { class: `sheet ${className}`, 'aria-labelledby': titleId });
  const close = (value) => {
    dlg.returnValue = value ?? '';
    dlg.close();
  };
  const footer = h(
    'div',
    { class: 'sheet__actions' },
    actions.map((a) =>
      h(
        'button',
        {
          type: 'button',
          class: `btn ${a.variant ? `btn--${a.variant}` : 'btn--ghost'}`,
          onclick: async () => {
            if (a.onClick) {
              const keepOpen = await a.onClick(close);
              if (keepOpen === true) return;
            }
            close(a.value);
          },
          autofocus: a.autofocus,
        },
        a.label,
      ),
    ),
  );
  dlg.append(
    h('div', { class: 'sheet__handle', 'aria-hidden': 'true' }),
    h('h2', { class: 'sheet__title', id: titleId }, title),
    body ? h('div', { class: 'sheet__body' }, body) : null,
    footer,
  );
  dlg.addEventListener('click', (e) => {
    if (e.target === dlg) close('cancel'); // backdrop click
  });
  dlg.addEventListener('close', () => {
    onClose?.(dlg.returnValue);
    setTimeout(() => dlg.remove(), 250);
  });
  document.body.append(dlg);
  dlg.showModal();
  return { dlg, close };
}

export function confirmDialog({ title, message, confirmText = 'Confirm', cancelText = 'Cancel', danger = false }) {
  return new Promise((resolve) => {
    openDialog({
      title,
      body: message ? h('p', message) : null,
      actions: [
        { label: cancelText, value: 'cancel', variant: 'ghost' },
        { label: confirmText, value: 'ok', variant: danger ? 'danger' : 'primary', autofocus: true },
      ],
      onClose: (v) => resolve(v === 'ok'),
    });
  });
}

// ---- Sharing -----------------------------------------------------------------------------------
export async function copyText(text) {
  try {
    await navigator.clipboard.writeText(text);
    return true;
  } catch {
    const ta = h('textarea', { style: { position: 'fixed', opacity: '0' } });
    ta.value = text;
    document.body.append(ta);
    ta.select();
    const ok = document.execCommand('copy');
    ta.remove();
    return ok;
  }
}

/** Web Share API with clipboard fallback. Returns 'native' | 'copy' | 'cancelled'. */
export async function shareLink({ title, text, url }) {
  if (navigator.share) {
    try {
      await navigator.share({ title, text, url });
      return 'native';
    } catch (e) {
      if (e?.name === 'AbortError') return 'cancelled';
    }
  }
  const ok = await copyText(text ? `${text}\n${url}` : url);
  if (ok) {
    toast('Link copied — paste it anywhere!', { type: 'success' });
    return 'copy';
  }
  // Clipboard blocked: show the link so it can be copied by hand.
  const input = h('input', { class: 'input', readonly: true, value: url, 'aria-label': 'Link', onfocus: (e) => e.target.select() });
  openDialog({ title: 'Copy this link', body: [h('p', 'Long-press or select the link to copy it, then paste it in your chat.'), input], actions: [{ label: 'Done', value: 'ok', variant: 'primary' }] });
  setTimeout(() => input.select(), 50);
  return 'copy';
}

export function isAndroid() {
  return /Android/i.test(navigator.userAgent);
}

/** Android intent URL that opens the app if installed, else the Play Store. */
export function appIntentUrl(path) {
  const fallback = encodeURIComponent(config.playStoreUrl);
  return `intent://${location.host}${path}#Intent;scheme=https;package=${config.appPackage};S.browser_fallback_url=${fallback};end`;
}

export function playStoreUrl(campaign = 'web') {
  const sep = config.playStoreUrl.includes('?') ? '&' : '?';
  return `${config.playStoreUrl}${sep}referrer=${encodeURIComponent(`utm_source=web&utm_medium=${campaign}`)}`;
}

// ---- PWA -------------------------------------------------------------------------------------
export function registerServiceWorker() {
  if (!('serviceWorker' in navigator)) return;
  // Skipped on local hosts so dev servers and emulators never serve stale cached assets.
  if (/^(localhost|127\.0\.0\.1|\[::1\])$/.test(location.hostname) || location.hostname.endsWith('.localhost')) return;
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => {});
  });
}

/** Ensures manifest / theme-color / icons are present (the /q/ page is rendered by a function). */
export function ensureHeadMeta() {
  const add = (tag, attrs) => {
    const sel = Object.entries(attrs)
      .filter(([k]) => k === 'rel' || k === 'name')
      .map(([k, v]) => `[${k}="${v}"]`)
      .join('');
    if (sel && document.head.querySelector(`${tag}${sel}`)) return;
    document.head.append(h(tag, attrs));
  };
  add('link', { rel: 'manifest', href: '/manifest.webmanifest' });
  add('link', { rel: 'icon', href: '/icons/icon.svg', type: 'image/svg+xml' });
  add('link', { rel: 'apple-touch-icon', href: '/icons/apple-touch-icon.png' });
  add('meta', { name: 'theme-color', content: '#7657F6' });
  const vp = document.head.querySelector('meta[name="viewport"]');
  const want = 'width=device-width, initial-scale=1, viewport-fit=cover';
  if (!vp) add('meta', { name: 'viewport', content: want });
  else if (!/viewport-fit=cover/.test(vp.content)) vp.content = want;
}

export function fillSupportEmail(root = document) {
  for (const el of root.querySelectorAll('[data-support-email]')) {
    el.textContent = config.supportEmail;
    if (el.tagName === 'A') el.href = `mailto:${config.supportEmail}`;
  }
  for (const el of root.querySelectorAll('[data-play-store]')) el.href = playStoreUrl(el.dataset.playStore || 'site');
}
