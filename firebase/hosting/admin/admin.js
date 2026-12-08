// FriendTrap admin dashboard. The UI is only a viewer of the admin callables (adminStats, adminListReports,
// adminModerate, adminSearchUsers); every function re-checks the `admin` custom claim server-side.
// Nothing below the gate is rendered — and no admin function is called — unless claims.admin === true.
import { getAuthApi, getDb, call, normalizeError, isNetworkError } from '/js/firebase.js';
import { h, icon, logo, avatar, toast, confirmDialog, formatCount, formatDate } from '/js/ui.js';

const root = document.getElementById('admin');
let session = null; // { user, auth, m }

// ------------------------------------------------------------------ gate
async function start() {
  try {
    const { auth, m } = await getAuthApi();
    let pendingRedirect = false;
    try {
      pendingRedirect = sessionStorage.getItem('ft:admin-redirect') === '1';
      sessionStorage.removeItem('ft:admin-redirect');
    } catch {
      /* ignore */
    }
    if (pendingRedirect) await m.getRedirectResult(auth, m.browserPopupRedirectResolver).catch(() => null);
    m.onAuthStateChanged(auth, async (user) => {
      if (!user || user.isAnonymous) {
        session = null;
        return renderSignIn();
      }
      renderGateLoading('Checking permissions…');
      try {
        const token = await user.getIdTokenResult(true);
        if (token.claims.admin === true) {
          session = { user, auth, m };
          renderApp();
        } else {
          session = null;
          renderNoAccess(user, auth, m);
        }
      } catch (e) {
        renderGateError(normalizeError(e));
      }
    });
  } catch (e) {
    renderGateError(normalizeError(e));
  }
}

function renderGateLoading(label = 'Loading') {
  root.replaceChildren(h('div', { class: 'gate' }, h('span', { class: 'spinner', 'aria-hidden': 'true' }), h('span', { class: 'sr-only' }, label)));
}

function gateCard(...children) {
  root.replaceChildren(
    h(
      'main',
      { class: 'gate' },
      h('div', { class: 'card gate-card' }, h('div', { class: 'gate-card__brand' }, logo(40), h('span', 'FriendTrap', h('small', 'Admin console'))), ...children),
    ),
  );
}

function renderGateError(e) {
  const offline = !navigator.onLine || isNetworkError(e);
  gateCard(
    h('h1', offline ? 'Can’t reach FriendTrap' : 'Something went wrong'),
    h('p', offline ? 'Check your connection (or start the emulators when running locally) and try again.' : e.message),
    h('button', { type: 'button', class: 'btn btn--primary btn--block', onclick: () => location.reload() }, icon('refresh', { size: 20 }), 'Try again'),
  );
}

const AUTH_ERRORS = {
  'invalid-credential': 'Wrong email or password.',
  'wrong-password': 'Wrong email or password.',
  'user-not-found': 'Wrong email or password.',
  'invalid-email': 'That email address doesn’t look right.',
  'too-many-requests': 'Too many attempts. Wait a minute and try again.',
  'network-request-failed': 'Network error — check your connection.',
  'popup-closed-by-user': 'Google sign-in was cancelled.',
  'user-disabled': 'This account has been disabled.',
};

async function renderSignIn() {
  const { auth, m } = await getAuthApi();
  const err = h('div', { class: 'form-error', role: 'alert', hidden: true });
  const email = h('input', { class: 'input', id: 'a-email', type: 'email', autocomplete: 'username', required: true, inputmode: 'email' });
  const pass = h('input', { class: 'input', id: 'a-pass', type: 'password', autocomplete: 'current-password', required: true });
  const submit = h('button', { type: 'submit', class: 'btn btn--primary btn--block' }, 'Sign in');
  const showErr = (e) => {
    const code = normalizeError(e).code;
    err.textContent = AUTH_ERRORS[code] || 'Sign-in failed. Please try again.';
    err.hidden = false;
  };
  const form = h(
    'form',
    { style: { display: 'grid', gap: '14px' }, novalidate: true },
    h('div', { class: 'field' }, h('label', { class: 'field__label', for: 'a-email' }, 'Email'), email),
    h('div', { class: 'field' }, h('label', { class: 'field__label', for: 'a-pass' }, 'Password'), pass),
    err,
    submit,
  );
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    err.hidden = true;
    if (!email.value || !pass.value) {
      err.textContent = 'Enter your email and password.';
      err.hidden = false;
      return;
    }
    submit.disabled = true;
    try {
      await m.signInWithEmailAndPassword(auth, email.value.trim(), pass.value);
    } catch (ex) {
      showErr(ex);
      submit.disabled = false;
    }
  });
  const google = h(
    'button',
    { type: 'button', class: 'btn btn--secondary btn--block' },
    h('span', {
      'aria-hidden': 'true',
      html: '<svg width="20" height="20" viewBox="0 0 48 48"><path fill="#FFC107" d="M43.6 20.5H42V20H24v8h11.3C33.7 32.7 29.2 36 24 36c-6.6 0-12-5.4-12-12s5.4-12 12-12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 12.9 4 4 12.9 4 24s8.9 20 20 20 20-8.9 20-20c0-1.3-.1-2.4-.4-3.5z"/><path fill="#FF3D00" d="M6.3 14.7l6.6 4.8C14.7 15.1 19 12 24 12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 16.3 4 9.7 8.3 6.3 14.7z"/><path fill="#4CAF50" d="M24 44c5.2 0 9.9-2 13.4-5.2l-6.2-5.2C29.2 35.1 26.7 36 24 36c-5.2 0-9.6-3.3-11.3-8l-6.5 5C9.5 39.6 16.2 44 24 44z"/><path fill="#1976D2" d="M43.6 20.5H42V20H24v8h11.3c-.8 2.2-2.2 4.2-4.1 5.6l6.2 5.2C37 38.2 44 33 44 24c0-1.3-.1-2.4-.4-3.5z"/></svg>',
    }),
    'Continue with Google',
  );
  google.addEventListener('click', async () => {
    err.hidden = true;
    const provider = new m.GoogleAuthProvider();
    try {
      await m.signInWithPopup(auth, provider, m.browserPopupRedirectResolver);
    } catch (ex) {
      const code = normalizeError(ex).code;
      if (code === 'popup-blocked' || code === 'operation-not-supported-in-this-environment') {
        try {
          sessionStorage.setItem('ft:admin-redirect', '1');
        } catch {
          /* ignore */
        }
        return m.signInWithRedirect(auth, provider, m.browserPopupRedirectResolver);
      }
      showErr(ex);
    }
  });
  gateCard(h('h1', 'Sign in'), h('p', 'Admins only. Access is granted with the admin claim.'), form, h('div', { class: 'or' }, 'or'), google);
}

function renderNoAccess(user, auth, m) {
  gateCard(
    h('div', { class: 'state__art', style: { margin: '0' }, 'aria-hidden': 'true' }, '🔒'),
    h('h1', 'No access'),
    h('p', `${user.email || 'This account'} doesn’t have admin permission.`),
    h('button', { type: 'button', class: 'btn btn--secondary btn--block', onclick: () => m.signOut(auth) }, icon('logout', { size: 20 }), 'Sign out'),
  );
}

// ------------------------------------------------------------------ app shell (admins only)
const VIEWS = {
  overview: { label: 'Overview', icon: 'chart', render: viewOverview },
  reports: { label: 'Reports', icon: 'flag', render: viewReports },
  users: { label: 'Users', icon: 'users', render: viewUsers },
  quizzes: { label: 'Quizzes', icon: 'quiz', render: viewQuizzes },
};
let mainEl, sideNav, bottomNav;

function currentView() {
  const v = location.hash.replace('#', '').split('?')[0];
  return VIEWS[v] ? v : 'overview';
}

function renderApp() {
  if (!session) return;
  const navLinks = (cls) =>
    Object.entries(VIEWS).map(([k, v]) => h('a', { href: `#${k}`, class: cls, dataset: { view: k } }, icon(v.icon, { size: 20 }), h('span', v.label)));
  sideNav = h('nav', { class: 'adm-nav', 'aria-label': 'Admin sections' }, navLinks());
  bottomNav = h(
    'nav',
    { class: 'adm-bottom', 'aria-label': 'Admin sections' },
    navLinks(),
    h('button', { type: 'button', onclick: signOut }, icon('logout', { size: 20 }), h('span', 'Sign out')),
  );
  mainEl = h('main', { class: 'adm-main', id: 'main', tabindex: '-1' });
  root.replaceChildren(
    h(
      'div',
      { class: 'adm' },
      h(
        'aside',
        { class: 'adm-side' },
        h('a', { class: 'brand', href: '#overview' }, logo(30), 'FriendTrap', h('small', 'Admin')),
        sideNav,
        h('div', { class: 'adm-me' }, h('span', 'Signed in as'), h('strong', session.user.email || session.user.uid), h('button', { type: 'button', class: 'btn btn--sm', onclick: signOut }, icon('logout', { size: 18 }), 'Sign out')),
      ),
      mainEl,
      bottomNav,
    ),
  );
  route();
}

async function signOut() {
  if (await confirmDialog({ title: 'Sign out?', confirmText: 'Sign out' })) session?.m.signOut(session.auth);
}

window.addEventListener('hashchange', () => session && route());

function route() {
  const v = currentView();
  for (const a of [...sideNav.querySelectorAll('a'), ...bottomNav.querySelectorAll('a')]) {
    if (a.dataset.view === v) a.setAttribute('aria-current', 'page');
    else a.removeAttribute('aria-current');
  }
  document.title = `${VIEWS[v].label} · FriendTrap Admin`;
  mainEl.replaceChildren();
  VIEWS[v].render(mainEl);
  mainEl.focus({ preventScroll: true });
}

function topbar(title, sub, ...actions) {
  return h('header', { class: 'adm-top' }, h('div', h('h1', title), sub ? h('p', sub) : null), h('div', { class: 'row__actions' }, actions));
}

function errorBox(e, retry) {
  const offline = isNetworkError(e);
  return h(
    'div',
    { class: 'state card' },
    h('div', { class: 'state__art', 'aria-hidden': 'true' }, offline ? '📡' : '⚠️'),
    h('h2', { class: 'state__title' }, offline ? 'Can’t reach the backend' : 'Request failed'),
    h('p', { class: 'state__msg' }, offline ? 'Check your connection or the emulators.' : `${e.code}: ${e.message}`),
    retry ? h('div', { class: 'state__actions' }, h('button', { type: 'button', class: 'btn btn--primary btn--block', onclick: retry }, 'Try again')) : null,
  );
}

const loadingBox = () => h('div', { class: 'state' }, h('span', { class: 'spinner', style: { color: 'var(--primary)' }, 'aria-hidden': 'true' }), h('span', { class: 'sr-only' }, 'Loading'));

/** Runs an admin action with a confirm dialog and a toast. */
async function moderate({ title, message, payload, danger = true, done }) {
  if (!(await confirmDialog({ title, message, confirmText: 'Confirm', danger }))) return false;
  try {
    await call('adminModerate', payload);
    toast('Done', { type: 'success' });
    done?.();
    return true;
  } catch (e) {
    toast(`Failed: ${normalizeError(e).message}`, { type: 'error' });
    return false;
  }
}

// ------------------------------------------------------------------ overview
const pick = (o, keys, d = 0) => {
  for (const k of keys) {
    const v = k.split('.').reduce((acc, p) => (acc == null ? acc : acc[p]), o);
    if (v !== undefined && v !== null) return v;
  }
  return d;
};
const pct = (v) => {
  const n = Number(v) || 0;
  return `${(n <= 1 ? n * 100 : n).toFixed(1).replace(/\.0$/, '')}%`;
};
const inr = (v) => `₹${(Number(v) || 0).toLocaleString('en-IN', { maximumFractionDigits: 0 })}`;

async function viewOverview(el) {
  const refresh = h('button', { type: 'button', class: 'btn btn--secondary btn--sm', onclick: () => viewOverview(el) }, icon('refresh', { size: 18 }), 'Refresh');
  el.replaceChildren(topbar('Overview', 'Product health at a glance', refresh), loadingBox());
  let s;
  try {
    s = (await call('adminStats', {})) || {};
  } catch (e) {
    el.replaceChildren(topbar('Overview', null, refresh), errorBox(normalizeError(e), () => viewOverview(el)));
    return;
  }
  // Accepts both the contract's flat KPI names and the backend's nested shape
  // ({ users:{total,premium}, quizzes:{total}, attempts:{total}, funnel:{...}, daily:[...] }).
  const daily = [...(Array.isArray(s.daily) ? s.daily : s.series || [])].sort((x, y) => String(x.day || x.id).localeCompare(String(y.day || y.id)));
  const latest = daily[daily.length - 1] || {};
  const NA = undefined;
  const dau = pick(s, ['dau', 'dailyActiveUsers'], latest.dau ?? NA);
  const mau = pick(s, ['mau', 'monthlyActiveUsers'], NA);
  const premium = pick(s, ['premiumSubscribers', 'premiumUsers', 'users.premium'], NA);
  const revenue = pick(s, ['revenueEstimate', 'revenueEstimateInr', 'revenue'], NA);
  const show = (v, fmt = formatCount) => (v === undefined || v === null ? '—' : fmt(v));
  const kpis = [
    ['Registered users', show(pick(s, ['registeredUsers', 'users.total', 'totalUsers'], NA)), s.users?.disabled ? `${formatCount(s.users.disabled)} disabled` : null, true],
    ['Daily active', show(dau), mau ? `${pct(dau / mau)} of MAU` : latest.day ? `on ${latest.day}` : null],
    ['Monthly active', show(mau), mau === undefined ? 'Not reported by adminStats' : null],
    ['Total quizzes', show(pick(s, ['totalQuizzes', 'quizzes.total'], NA)), s.quizzes?.published != null ? `${formatCount(s.quizzes.published)} live · ${formatCount(s.quizzes.removed || 0)} removed` : null],
    ['Attempts', show(pick(s, ['totalAttempts', 'attempts.total'], NA))],
    ['Completion rate', show(pick(s, ['completionRate', 'funnel.completionRate'], NA), pct), 'Completions ÷ starts'],
    ['Premium subscribers', show(premium)],
    revenue !== undefined
      ? ['Revenue (est.)', inr(revenue), 'Reported estimate']
      : ['Revenue (est.)', premium !== undefined ? inr(premium * 49) : '—', 'Premium × ₹49/month (upper bound)'],
    s.reports?.open !== undefined ? ['Open reports', formatCount(s.reports.open), null] : null,
  ].filter(Boolean);
  const f = s.funnel || {};
  const funnel = [
    ['Link clicks', pick(f, ['linkClicks', 'clicks'], NA)],
    ['Quiz starts', pick(f, ['starts', 'quizStarts'], NA)],
    ['Completions', pick(f, ['completions', 'attempts'], NA)],
    ['New creators', pick(f, ['newCreators', 'creators'], pick(s, ['newCreators'], NA))],
  ].filter(([, v]) => v !== undefined);
  const top = (s.topTemplates || []).map((t) => [t.title || t.name || t.templateId || t.id || '—', Number(t.count ?? t.uses ?? t.quizzes ?? 0)]);
  const series = daily;

  el.replaceChildren(
    topbar('Overview', s.generatedAt || s.updatedAt ? `Updated ${formatDate(s.generatedAt || s.updatedAt)}` : 'Product health at a glance', refresh),
    h(
      'section',
      { class: 'kpis', 'aria-label': 'Key metrics' },
      kpis.map(([label, value, sub, hero]) => h('div', { class: `kpi${hero ? ' kpi--hero' : ''}` }, h('div', { class: 'kpi__label' }, label), h('div', { class: 'kpi__value' }, value), sub ? h('div', { class: 'kpi__sub' }, sub) : null)),
    ),
    h(
      'div',
      { class: 'panels' },
      h('section', { class: 'panel', 'aria-labelledby': 'p-funnel' }, h('h2', { id: 'p-funnel' }, 'Viral funnel'), funnel.length ? barList(funnel, { conversion: true }) : h('p', { class: 'kpi__sub' }, 'No funnel data yet.')),
      h('section', { class: 'panel', 'aria-labelledby': 'p-tpl' }, h('h2', { id: 'p-tpl' }, 'Top templates'), top.length ? barList(top) : h('p', { class: 'kpi__sub' }, 'No template data yet.')),
      Array.isArray(series) && series.length ? h('section', { class: 'panel', 'aria-labelledby': 'p-series' }, h('h2', { id: 'p-series' }, 'Daily active users'), columnChart(series)) : null,
    ),
  );
}

function barList(rows, { conversion = false } = {}) {
  const max = Math.max(1, ...rows.map((r) => Number(r[1]) || 0));
  return h(
    'ul',
    { class: 'bars' },
    rows.map(([label, value], i) => {
      const v = Number(value) || 0;
      const prev = i > 0 ? Number(rows[i - 1][1]) || 0 : 0;
      const conv = conversion && i > 0 && prev ? ` · ${pct(v / prev)}` : '';
      return h(
        'li',
        { class: 'bars__row' },
        h('div', { class: 'bars__head' }, h('span', label), h('span', `${formatCount(v)}${conv}`)),
        h('div', { class: 'bars__track', role: 'presentation' }, h('div', { class: 'bars__fill', style: { width: `${Math.max(2, (v / max) * 100)}%`, animationDelay: `${i * 80}ms` } })),
      );
    }),
  );
}

function columnChart(series) {
  const data = series.slice(-30).map((d) => ({ label: String(d.date || d.day || String(d.id || '').replace('daily-', '')).slice(5), v: Number(d.dau ?? d.attempts ?? d.value ?? 0) }));
  const W = 600;
  const H = 200;
  const pad = 24;
  const max = Math.max(1, ...data.map((d) => d.v));
  const bw = (W - pad * 2) / data.length;
  const ns = 'http://www.w3.org/2000/svg';
  const svg = document.createElementNS(ns, 'svg');
  svg.setAttribute('viewBox', `0 0 ${W} ${H}`);
  svg.setAttribute('class', 'chart');
  svg.setAttribute('role', 'img');
  svg.setAttribute('aria-label', `Daily active users for the last ${data.length} days, peak ${max}`);
  const add = (tag, attrs, text) => {
    const n = document.createElementNS(ns, tag);
    for (const [k, v] of Object.entries(attrs)) n.setAttribute(k, v);
    if (text) n.textContent = text;
    svg.append(n);
  };
  add('line', { class: 'grid', x1: pad, x2: W - pad, y1: H - pad, y2: H - pad });
  add('text', { x: pad, y: 12 }, formatCount(max));
  data.forEach((d, i) => {
    const bh = ((H - pad * 2) * d.v) / max;
    add('rect', { class: 'bar', x: pad + i * bw + 2, y: H - pad - bh, width: Math.max(2, bw - 4), height: bh, rx: 3 });
    if (i % Math.ceil(data.length / 6) === 0) add('text', { x: pad + i * bw, y: H - 6 }, d.label);
  });
  return svg;
}

// ------------------------------------------------------------------ reports
async function viewReports(el) {
  let status = 'open';
  let cursor = null;
  const list = h('div', { class: 'rows' });
  const more = h('button', { type: 'button', class: 'btn btn--secondary', hidden: true }, 'Load more');
  const tabs = h(
    'div',
    { class: 'tabs', role: 'tablist', 'aria-label': 'Report status' },
    ['open', 'dismissed', 'actioned'].map((s) =>
      h('button', { type: 'button', class: 'chip', role: 'tab', 'aria-selected': String(s === status), onclick: () => ((status = s), paintTabs(), reload()) }, s[0].toUpperCase() + s.slice(1)),
    ),
  );
  const paintTabs = () => tabs.querySelectorAll('button').forEach((b) => b.setAttribute('aria-selected', String(b.textContent.toLowerCase() === status)));

  async function load(append) {
    if (!append) list.replaceChildren(loadingBox());
    more.disabled = true;
    try {
      const res = await call('adminListReports', { status, limit: 20, startAfter: append ? cursor : undefined });
      const reports = res?.reports || [];
      if (!append) list.replaceChildren();
      cursor = reports.length ? reports[reports.length - 1].id || reports[reports.length - 1].reportId : cursor;
      list.append(...reports.map(reportRow));
      if (!list.childElementCount) list.append(h('div', { class: 'state card' }, h('div', { class: 'state__art', 'aria-hidden': 'true' }, '🎉'), h('h2', { class: 'state__title' }, `No ${status} reports`), h('p', { class: 'state__msg' }, status === 'open' ? 'The queue is clear.' : 'Nothing here yet.')));
      more.hidden = reports.length < 20;
    } catch (e) {
      list.replaceChildren(errorBox(normalizeError(e), () => load(false)));
      more.hidden = true;
    } finally {
      more.disabled = false;
    }
  }
  const reload = () => ((cursor = null), load(false));
  more.addEventListener('click', () => load(true));

  function reportRow(r) {
    const id = r.id || r.reportId;
    const isQuiz = r.targetType === 'quiz';
    const row = h('article', { class: 'row' });
    const removeRow = () => (status === 'open' ? row.remove() : reload());
    const act = (action, label, danger = true) =>
      h(
        'button',
        {
          type: 'button',
          class: `btn btn--sm ${danger ? 'btn--danger' : 'btn--secondary'}`,
          onclick: () =>
            moderate({
              title: `${label}?`,
              message: `${label} for ${r.targetType} ${r.targetId}.`,
              danger,
              payload: { reportId: id, targetType: r.targetType, targetId: r.targetId, action },
              done: removeRow,
            }),
        },
        label,
      );
    row.append(
      h(
        'div',
        { class: 'row__main' },
        h('div', { class: 'row__title' }, h('span', { class: `tag ${isQuiz ? 'tag--warn' : 'tag--bad'}` }, r.targetType), h('span', r.reason || 'No reason'), r.status && r.status !== 'open' ? h('span', { class: 'tag' }, r.status) : null),
        r.details ? h('p', { class: 'row__details', style: { margin: 0 } }, r.details) : null,
        h('div', { class: 'row__meta' }, `Target ${r.targetId} · reported ${formatDate(r.createdAt)} · by ${r.reporterId || 'unknown'}`),
      ),
      h(
        'div',
        { class: 'row__actions' },
        isQuiz ? h('a', { class: 'btn btn--ghost btn--sm', href: `#quizzes?id=${encodeURIComponent(r.targetId)}` }, 'View') : null,
        status === 'open' ? act('dismiss', 'Dismiss', false) : null,
        isQuiz ? act('removeQuiz', 'Remove quiz') : null,
        isQuiz ? act('restoreQuiz', 'Restore quiz', false) : null,
        !isQuiz ? act('disableUser', 'Disable user') : null,
      ),
    );
    return row;
  }

  el.replaceChildren(topbar('Reports', 'Moderation queue', h('button', { type: 'button', class: 'btn btn--secondary btn--sm', onclick: reload }, icon('refresh', { size: 18 }), 'Refresh')), h('div', { class: 'toolbar' }, tabs), list, h('div', { class: 'load-more', style: { display: 'flex', justifyContent: 'center', paddingTop: '16px' } }, more));
  load(false);
}

// ------------------------------------------------------------------ users
function viewUsers(el) {
  const input = h('input', { class: 'input', type: 'search', placeholder: 'Username, name, email or uid', 'aria-label': 'Search users', enterkeyhint: 'search' });
  const list = h('div', { class: 'rows' }, h('p', { class: 'kpi__sub' }, 'Search to find a user.'));
  const form = h('form', { role: 'search' }, input, h('button', { type: 'submit', class: 'btn btn--primary btn--sm' }, icon('search', { size: 18 }), 'Search'));
  async function search() {
    const q = input.value.trim();
    if (!q) return;
    list.replaceChildren(loadingBox());
    try {
      const res = await call('adminSearchUsers', { query: q });
      const users = res?.users || [];
      list.replaceChildren(...(users.length ? users.map(userRow) : [h('p', { class: 'kpi__sub' }, `No users match “${q}”.`)]));
    } catch (e) {
      list.replaceChildren(errorBox(normalizeError(e), search));
    }
  }
  form.addEventListener('submit', (e) => (e.preventDefault(), search()));

  function userRow(u) {
    const disabled = u.disabled === true || u.isActive === false;
    const row = h('article', { class: 'row' });
    const paint = (isDisabled) => {
      row.replaceChildren(
        h(
          'div',
          { class: 'user-cell' },
          avatar(u.displayName || u.username, u.photoUrl, 44),
          h(
            'div',
            { class: 'row__main' },
            h('div', { class: 'row__title' }, h('span', u.displayName || '(no name)'), u.username ? h('span', { class: 'kpi__sub' }, `@${u.username}`) : null, h('span', { class: `tag ${isDisabled ? 'tag--bad' : 'tag--ok'}` }, isDisabled ? 'Disabled' : 'Active'), u.plan === 'premium' ? h('span', { class: 'tag tag--warn' }, 'Premium') : null),
            h('div', { class: 'row__meta' }, [u.email, `uid ${u.uid}`, u.createdAt ? `joined ${formatDate(u.createdAt)}` : null, u.stats ? `${u.stats.quizzesCreated ?? 0} quizzes` : null].filter(Boolean).join(' · ')),
          ),
        ),
        h(
          'div',
          { class: 'row__actions' },
          h(
            'button',
            {
              type: 'button',
              class: `btn btn--sm ${isDisabled ? 'btn--secondary' : 'btn--danger'}`,
              onclick: () =>
                moderate({
                  title: isDisabled ? 'Enable this user?' : 'Disable this user?',
                  message: isDisabled ? 'They will be able to sign in again.' : 'They will be signed out and unable to sign in. Their public quizzes are hidden.',
                  danger: !isDisabled,
                  payload: { targetType: 'user', targetId: u.uid, action: isDisabled ? 'enableUser' : 'disableUser' },
                  done: () => paint(!isDisabled),
                }),
            },
            isDisabled ? 'Enable' : 'Disable',
          ),
        ),
      );
    };
    paint(disabled);
    return row;
  }

  el.replaceChildren(topbar('Users', 'Find and manage accounts'), h('div', { class: 'toolbar' }, form), list);
  input.focus();
}

// ------------------------------------------------------------------ quizzes
function viewQuizzes(el) {
  const preset = new URLSearchParams(location.hash.split('?')[1] || '').get('id') || '';
  const input = h('input', { class: 'input', type: 'search', placeholder: 'Quiz slug, link or id', 'aria-label': 'Quiz slug or id', enterkeyhint: 'search', value: preset });
  const out = h('div', h('p', { class: 'kpi__sub' }, 'Look up a quiz by its slug (from /q/<slug>) or its id.'));
  const form = h('form', { role: 'search' }, input, h('button', { type: 'submit', class: 'btn btn--primary btn--sm' }, icon('search', { size: 18 }), 'Look up'));

  async function lookup() {
    let q = input.value.trim();
    const m = q.match(/\/q\/([a-z0-9]+)/i);
    if (m) q = m[1];
    if (!q) return;
    out.replaceChildren(loadingBox());
    try {
      const quiz = await findQuiz(q);
      if (!quiz) return out.replaceChildren(h('p', { class: 'kpi__sub' }, `No quiz found for “${q}”.`));
      out.replaceChildren(quizDetail(quiz, lookup));
    } catch (e) {
      out.replaceChildren(errorBox(normalizeError(e), lookup));
    }
  }
  form.addEventListener('submit', (e) => (e.preventDefault(), lookup()));
  el.replaceChildren(topbar('Quizzes', 'Moderate a single quiz'), h('div', { class: 'toolbar' }, form), out);
  if (preset) lookup();
}

async function findQuiz(q) {
  const looksLikeSlug = /^[a-z0-9]{8}$/.test(q);
  // 1) Firestore (works for removed/disabled quizzes if rules let admins read them)
  try {
    const { db, m } = await getDb();
    if (!looksLikeSlug) {
      const d = await m.getDocFromServer(m.doc(db, 'quizzes', q));
      if (d.exists()) return { id: d.id, ...d.data() };
    }
    const snap = await m.getDocsFromServer(m.query(m.collection(db, 'quizzes'), m.where('slug', '==', q), m.limit(1)));
    if (!snap.empty) return { id: snap.docs[0].id, ...snap.docs[0].data() };
  } catch {
    /* fall through to the callable */
  }
  // 2) getQuiz callable
  try {
    const res = await call('getQuiz', looksLikeSlug ? { slug: q } : { quizId: q });
    return res?.quiz ? { id: res.quiz.quizId || q, ...res.quiz } : null;
  } catch (e) {
    if (normalizeError(e).code === 'not-found') return null;
    throw e;
  }
}

function quizDetail(q, reload) {
  const id = q.quizId || q.id;
  const statusTag = { published: 'tag--ok', disabled: 'tag--warn', removed: 'tag--bad' }[q.status] || '';
  const act = (action, label, danger, targetType = 'quiz', targetId = id) =>
    h(
      'button',
      {
        type: 'button',
        class: `btn btn--sm ${danger ? 'btn--danger' : 'btn--secondary'}`,
        onclick: () => moderate({ title: `${label}?`, message: `${label}: ${targetType} ${targetId}`, danger, payload: { targetType, targetId, action }, done: reload }),
      },
      label,
    );
  const st = q.stats || {};
  return h(
    'article',
    { class: 'panel quiz-detail' },
    h(
      'div',
      { class: 'row__title', style: { fontSize: '20px' } },
      h('span', q.title || 'Untitled'),
      h('span', { class: `tag ${statusTag}` }, q.status || 'unknown'),
      h('span', { class: 'tag' }, q.visibility || '—'),
      q.reportCount ? h('span', { class: 'tag tag--bad' }, `${q.reportCount} reports`) : null,
    ),
    q.description ? h('p', { style: { margin: 0 } }, q.description) : null,
    h(
      'dl',
      { class: 'dl' },
      [
        ['Quiz id', id],
        ['Slug', q.slug],
        ['Owner', `${q.owner?.displayName || '—'} (${q.ownerId || '?'})`],
        ['Category', q.category],
        ['Questions', q.questionCount || q.questions?.length],
        ['Attempts', formatCount(st.totalAttempts)],
        ['Average', st.averageScore != null ? `${Math.round(st.averageScore)}%` : '—'],
        ['Link clicks', formatCount(st.linkClicks)],
        ['Published', formatDate(q.publishedAt || q.createdAt)],
      ].map(([k, v]) => h('div', h('dt', k), h('dd', v ?? '—'))),
    ),
    h(
      'div',
      { class: 'row__actions', style: { justifyContent: 'flex-start' } },
      q.slug ? h('a', { class: 'btn btn--ghost btn--sm', href: `/q/${q.slug}`, target: '_blank', rel: 'noopener' }, icon('link', { size: 18 }), 'Open') : null,
      q.status === 'removed' ? act('restoreQuiz', 'Restore quiz', false) : act('removeQuiz', 'Remove quiz', true),
      q.ownerId ? act('disableUser', 'Disable owner', true, 'user', q.ownerId) : null,
    ),
    Array.isArray(q.questions) && q.questions.length
      ? h('details', h('summary', { style: { cursor: 'pointer', fontWeight: 700, minHeight: '44px', display: 'flex', alignItems: 'center' } }, `Questions (${q.questions.length})`), h('ol', q.questions.map((qq) => h('li', qq.text, h('small', (qq.options || []).map((o) => o.text).join(' · '))))))
      : null,
  );
}

start();
