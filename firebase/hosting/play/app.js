// FriendTrap — no-install web play experience.
// Mounted on <div id="app" data-quiz-id data-slug | data-error="not-found"> rendered by the quizPage function
// (or /play/?s=<slug> for local testing). Contract: docs/ARCHITECTURE.md §3–§5. No ads anywhere in this flow.
import { config } from '/js/config.js';
import { call, ensureUser, getApp, getDb, getStorageApi, isNetworkError, queryServer } from '/js/firebase.js';
import { track } from '/js/analytics.js';
import { reportQuiz } from '/js/report.js';
import {
  h,
  icon,
  logo,
  avatar,
  toast,
  confirmDialog,
  shareLink,
  announce,
  isAndroid,
  appIntentUrl,
  playStoreUrl,
  ensureHeadMeta,
  formatCount,
  reducedMotion,
  LOGO_SVG,
} from '/js/ui.js';

const root = document.getElementById('app');
const params = new URLSearchParams(location.search);

const S = {
  slug: root?.dataset.slug || params.get('s') || '',
  quizId: root?.dataset.quizId || params.get('id') || '',
  key: params.get('k') || '',
  ref: params.get('ref') || '',
  vs: params.get('vs') || '',
  user: null,
  quiz: null,
  answers: {},
  index: 0,
  started: false,
  details: null,
  step: 'loading',
  submitting: false,
  result: null,
};

const QUIZ_STEPS = new Set(['question', 'details-after']);
const storeKey = () => `ft:play:${S.quizId || S.slug}`;

// ---------------------------------------------------------------- session persistence
function saveSession() {
  try {
    sessionStorage.setItem(
      storeKey(),
      JSON.stringify({ answers: S.answers, index: S.index, started: S.started, details: S.details, step: S.step }),
    );
  } catch {
    /* storage unavailable: progress just won't survive a refresh */
  }
}
function loadSession() {
  try {
    return JSON.parse(sessionStorage.getItem(storeKey()) || 'null');
  } catch {
    return null;
  }
}
function clearSession() {
  try {
    sessionStorage.removeItem(storeKey());
  } catch {
    /* ignore */
  }
}
const remembered = {
  get() {
    try {
      return JSON.parse(localStorage.getItem('ft:participant') || '{}');
    } catch {
      return {};
    }
  },
  set(v) {
    try {
      localStorage.setItem('ft:participant', JSON.stringify(v));
    } catch {
      /* ignore */
    }
  },
};

// ---------------------------------------------------------------- shell
let shell, bar, main, dock;

function buildShell() {
  ensureHeadMeta();
  document.body.classList.add('play');
  bar = h('header', { class: 'appbar' });
  main = h('main', { class: 'main', id: 'main', tabindex: '-1' });
  dock = h('div', { class: 'dock', hidden: true });
  shell = h('div', { class: 'shell' }, bar, main, dock);
  root.replaceChildren(shell);
}

function setBar({ left, title, right, progress } = {}) {
  const brand = h('a', { class: 'brand', href: '/', 'aria-label': 'FriendTrap home' }, logo(28), h('span', 'FriendTrap'));
  bar.replaceChildren(
    left || h('span'),
    h('div', { class: 'appbar__title' }, title ?? brand),
    right || h('span'),
  );
  if (progress !== undefined) {
    const fill = h('span');
    const track = h(
      'div',
      {
        class: 'appbar__progress',
        role: 'progressbar',
        'aria-label': 'Quiz progress',
        'aria-valuemin': '0',
        'aria-valuemax': '100',
        'aria-valuenow': String(Math.round(progress * 100)),
      },
      fill,
    );
    bar.append(track);
    requestAnimationFrame(() => (fill.style.width = `${progress * 100}%`));
  }
}

function setDock(...nodes) {
  const list = nodes.flat().filter(Boolean);
  dock.replaceChildren(...list);
  dock.hidden = list.length === 0;
}

function show(screen, { back = false, focus = true } = {}) {
  screen.classList.add('screen');
  if (back) screen.classList.add('screen--back');
  main.replaceChildren(screen);
  window.scrollTo({ top: 0, behavior: 'instant' in window ? 'instant' : 'auto' });
  if (focus) {
    const heading = screen.querySelector('h1, h2, [data-autofocus]');
    if (heading) {
      heading.setAttribute('tabindex', '-1');
      heading.focus({ preventScroll: true });
    }
  }
}

const iconBtn = (name, label, onclick) =>
  h('button', { type: 'button', class: 'icon-btn', 'aria-label': label, onclick }, icon(name));

function btnBusy(btn, busy, text) {
  if (!btn) return;
  btn.disabled = busy;
  btn.setAttribute('aria-busy', busy ? 'true' : 'false');
  if (busy) {
    btn.dataset.label = btn.textContent;
    btn.replaceChildren(h('span', { class: 'spinner', 'aria-hidden': 'true' }), h('span', text || 'Please wait…'));
  } else if (btn.dataset.label) {
    btn.textContent = btn.dataset.label;
  }
}

// ---------------------------------------------------------------- helpers
const ownerName = () => S.quiz?.owner?.displayName || S.result?.ownerName || 'your friend';
const firstName = (n) => String(n || '').trim().split(/\s+/)[0] || n;
const questions = () => S.quiz?.questions || [];
const settings = () => ({
  allowAnonymous: false,
  participantDetails: 'before',
  allowAnswerReview: false,
  showLeaderboard: false,
  ...(S.quiz?.settings || {}),
});

let categoryCache;
async function categoryLabel(score, key) {
  try {
    categoryCache ??= await fetch('/shared/categories.json').then((r) => r.json());
  } catch {
    categoryCache = [];
  }
  const c = categoryCache.find((x) => x.key === key) || categoryCache.find((x) => score >= x.min && score <= x.max);
  return c?.label || '';
}

function quizUrl(extra = {}) {
  const local = location.pathname.startsWith('/play');
  const u = new URL(local ? `/play/` : `/q/${S.slug || S.quiz?.slug}`, location.origin);
  if (local) u.searchParams.set('s', S.slug || S.quiz?.slug);
  if (S.key) u.searchParams.set('k', S.key);
  for (const [k, v] of Object.entries(extra)) if (v) u.searchParams.set(k, v);
  return u.toString();
}

function coverStyle() {
  const g = S.quiz?.theme?.gradient || S.quiz?.gradient;
  if (Array.isArray(g) && g.length >= 2) return `linear-gradient(135deg, ${g[0]}, ${g[1]})`;
  return null;
}

// ---------------------------------------------------------------- errors
const ERRORS = {
  'not-found': {
    art: '🔍',
    title: 'Quiz not found',
    msg: 'This link might be broken, or the quiz was deleted by its creator.',
  },
  disabled: {
    art: '💤',
    title: 'This quiz is taking a break',
    msg: 'The creator paused this quiz, or it is no longer available.',
  },
  private: {
    art: '🔒',
    title: 'This quiz is private',
    msg: 'Private quizzes need the full secret link. Ask your friend to send it again.',
  },
  owner: {
    art: '🪞',
    title: 'This is your own quiz!',
    msg: 'You can’t play your own FriendTrap — share it and see how well your friends really know you.',
  },
  blocked: {
    art: '🚫',
    title: 'You can’t take this quiz',
    msg: 'The creator has limited who can play this quiz.',
  },
  rate: {
    art: '⏳',
    title: 'Whoa, quiz champion!',
    msg: 'You’ve played a lot of quizzes in the last hour. Take a breather and try again in a little while.',
  },
  offline: {
    art: '📡',
    title: 'Can’t reach FriendTrap',
    msg: 'Check your internet connection and try again. Your answers on this device are safe.',
  },
  generic: {
    art: '😵‍💫',
    title: 'Something went wrong',
    msg: 'That wasn’t supposed to happen. Please try again.',
  },
};

function classify(e) {
  const code = e?.code;
  const reason = e?.details?.reason;
  const msg = String(e?.message || '').toLowerCase();
  if (!navigator.onLine || code === 'offline' || isNetworkError(e)) return 'offline';
  if (code === 'not-found') return 'not-found';
  if (reason === 'private') return 'private';
  if (reason === 'own-quiz') return 'owner';
  if (reason === 'blocked') return 'blocked';
  if (reason === 'disabled' || reason === 'expired') return 'disabled';
  if (code === 'failed-precondition') return 'disabled';
  if (code === 'resource-exhausted') return 'rate';
  if (code === 'permission-denied') {
    if (msg.includes('your own')) return 'owner';
    if (msg.includes('private')) return 'private';
    return 'blocked';
  }
  return 'generic';
}

function renderError(kind, { retry } = {}) {
  S.step = 'error';
  const e = ERRORS[kind] || ERRORS.generic;
  setBar({});
  setDock();
  const actions = h('div', { class: 'state__actions' });
  if (retry && (kind === 'offline' || kind === 'generic' || kind === 'rate')) {
    actions.append(
      h('button', { type: 'button', class: 'btn btn--primary btn--block', onclick: retry }, icon('refresh', { size: 20 }), 'Try again'),
    );
  }
  if (kind === 'owner') {
    actions.append(
      h(
        'button',
        {
          type: 'button',
          class: 'btn btn--primary btn--block',
          onclick: async () => {
            const ch = await shareLink({ title: S.quiz?.title || 'FriendTrap', text: shareText(), url: quizUrl({ ref: S.user?.uid }) });
            if (ch !== 'cancelled') recordShare(ch === 'native' ? 'system' : 'copy', 'owner_link');
          },
        },
        icon('share', { size: 20 }),
        'Share my quiz',
      ),
    );
  }
  actions.append(
    h('a', { class: `btn ${actions.childElementCount ? 'btn--secondary' : 'btn--primary'} btn--block`, href: '/explore/' }, 'Explore other quizzes'),
  );
  if (kind !== 'offline' && kind !== 'owner') {
    actions.append(
      h('a', { class: 'btn btn--ghost btn--block', href: playStoreUrl('web_error'), rel: 'noopener' }, 'Create your own FriendTrap'),
    );
  }
  show(
    h(
      'section',
      { class: 'state', style: { margin: 'auto 0' }, 'aria-labelledby': 'err-title' },
      h('div', { class: 'state__art', 'aria-hidden': 'true' }, e.art),
      h('h1', { class: 'state__title', id: 'err-title' }, e.title),
      h('p', { class: 'state__msg' }, e.msg),
      actions,
    ),
  );
  announce(e.title);
}

function shareText() {
  return 'Think you know me? 😏\nI created a FriendTrap quiz about myself.\nLet’s see how well you know me!\nTake the challenge:';
}

/** channel must be one of the backend SHARE_CHANNELS (system, copy, other, ...); kind is for analytics only. */
function recordShare(channel, kind) {
  const quizId = S.quizId || S.result?.quizId;
  track('quiz_shared', { channel, kind, platform: 'web' });
  if (quizId) call('recordShare', { quizId, channel }).catch(() => {});
}

// ---------------------------------------------------------------- loading
function renderLoading() {
  setBar({});
  setDock();
  show(
    h(
      'div',
      { 'aria-busy': 'true', 'aria-label': 'Loading quiz' },
      h(
        'div',
        { class: 'hero' },
        h('div', { class: 'skeleton sk-hero' }),
        h('div', { class: 'skeleton sk-line', style: { width: '40%', marginTop: '22px' } }),
        h('div', { class: 'skeleton sk-line', style: { width: '80%', height: '28px' } }),
        h('div', { class: 'skeleton sk-line', style: { width: '65%', marginBottom: '24px' } }),
      ),
      h('p', { class: 'sr-only' }, 'Loading quiz…'),
    ),
    { focus: false },
  );
}

// ---------------------------------------------------------------- boot
async function boot() {
  if (root?.dataset.error === 'not-found') return renderError('not-found');
  if (!S.slug && !S.quizId) return renderError('not-found');
  if (root?.dataset.private === 'true' && !S.key) return renderError('private');
  renderLoading();
  try {
    S.user = await ensureUser();
    const res = await call('getQuiz', { slug: S.slug || undefined, quizId: S.slug ? undefined : S.quizId, key: S.key });
    const quiz = res?.quiz;
    if (!quiz) return renderError('not-found');
    S.quiz = quiz;
    S.quizId = quiz.quizId || quiz.id || S.quizId;
    S.slug = quiz.slug || S.slug;
    track('link_open', { quiz_id: S.quizId });
    if (quiz.title) document.title = `${quiz.title} · FriendTrap`;

    if (quiz.status && quiz.status !== 'published') return renderError('disabled');
    if (quiz.ownerId && quiz.ownerId === S.user.uid) return renderError('owner');
    if (res.alreadyAttemptedId) return showExistingResult(res.alreadyAttemptedId);

    const saved = loadSession();
    if (saved && saved.started && QUIZ_STEPS.has(saved.step)) {
      Object.assign(S, { answers: saved.answers || {}, index: saved.index || 0, started: true, details: saved.details });
      toast('Welcome back! We kept your answers.');
      enterQuizHistory();
      if (saved.step === 'details-after') return renderDetails('after');
      return renderQuestion(Math.min(S.index, questions().length - 1));
    }
    if (saved?.details) S.details = saved.details;
    renderLanding();
  } catch (e) {
    console.warn('[FriendTrap] load failed', e);
    renderError(classify(e), { retry: boot });
  }
}

async function showExistingResult(attemptId, note = 'You’ve already played this quiz — here’s how you did.') {
  renderLoading();
  try {
    const result = await call('getAttemptResult', { attemptId });
    clearSession();
    renderResults(result, { note });
  } catch (e) {
    renderError(classify(e), { retry: () => showExistingResult(attemptId, note) });
  }
}

// ---------------------------------------------------------------- landing
function renderLanding() {
  S.step = 'landing';
  const q = S.quiz;
  const name = ownerName();
  const count = q.questionCount || questions().length;
  const plays = q.stats?.totalAttempts || 0;
  const cover = h('div', { class: 'hero__cover' });
  const grad = coverStyle();
  if (grad) cover.style.background = grad;
  if (q.coverImage && /^https?:\/\//.test(q.coverImage)) {
    const img = h('img', { src: q.coverImage, alt: '', loading: 'eager' });
    img.addEventListener('error', () => img.remove());
    cover.append(img);
  } else {
    cover.append(
      h('div', { class: 'hero__cover-pattern', 'aria-hidden': 'true' }, Array.from({ length: 24 }, (_, i) => h('span', ['💜', '✨', '🤝', '😂', '💘', '⭐'][i % 6]))),
      h('div', { class: 'hero__emoji', 'aria-hidden': 'true' }, q.emoji || '💘'),
    );
  }

  setBar({
    right: iconBtn('flag', 'Report this quiz', () => reportQuiz(S.quizId, q.title)),
  });

  const screen = h(
    'section',
    { 'aria-labelledby': 'quiz-title' },
    S.vs
      ? h('div', { class: 'banner fade-up', role: 'note' }, icon('swords'), h('span', 'You’ve been challenged! Finish the quiz to see who knows ', name, ' better.'))
      : null,
    h(
      'article',
      { class: 'hero fade-up' },
      cover,
      h(
        'div',
        { class: 'hero__body' },
        h('div', { class: 'hero__avatar avatar-wrap' }, avatar(name, q.owner?.photoUrl, 76)),
        h('div', { class: 'hero__by' }, `${name} created a FriendTrap`),
        h('h1', { class: 'hero__title', id: 'quiz-title' }, q.title || 'How well do you know me?'),
        q.description ? h('p', { class: 'hero__desc' }, q.description) : null,
        h(
          'div',
          { class: 'hero__meta' },
          h('span', { class: 'pill' }, icon('quiz', { size: 16 }), `${count} questions`),
          h('span', { class: 'pill' }, '⏱ ', `~${Math.max(1, Math.round(count * 0.15))} min`),
          plays ? h('span', { class: 'pill' }, icon('users', { size: 16 }), `${formatCount(plays)} played`) : null,
        ),
      ),
    ),
    h(
      'div',
      { class: 'challenge fade-up', style: { animationDelay: '.08s' } },
      h('p', { class: 'challenge__title' }, `Take ${firstName(name)}’s friendship challenge!`),
      h('p', { class: 'challenge__sub' }, 'Can you beat everyone else?'),
    ),
    footer(),
  );
  show(screen);
  const start = h('button', { type: 'button', class: 'btn btn--primary btn--lg' }, 'Start Quiz', icon('next', { size: 20 }));
  start.addEventListener('click', () => {
    if (settings().participantDetails === 'before' && !S.details) renderDetails('before');
    else beginQuiz(start);
  });
  setDock(start);
}

function footer() {
  return h(
    'p',
    { class: 'foot' },
    'No sign-up needed · ',
    h('a', { href: '/terms/' }, 'Terms'),
    ' · ',
    h('a', { href: '/privacy/' }, 'Privacy'),
  );
}

// ---------------------------------------------------------------- participant details
let photoBlob = null;
let photoUrlCache = '';

async function storageAvailable() {
  try {
    const { options } = await getApp();
    return Boolean(options.storageBucket);
  } catch {
    return false;
  }
}

async function renderDetails(phase) {
  S.step = phase === 'before' ? 'details-before' : 'details-after';
  if (phase === 'after') saveSession();
  const st = settings();
  const prev = S.details || remembered.get();
  const nameId = 'p-name';
  const errId = 'p-name-err';

  const nameInput = h('input', {
    id: nameId,
    class: 'input',
    type: 'text',
    name: 'nickname',
    autocomplete: 'nickname',
    maxlength: '40',
    enterkeyhint: 'done',
    placeholder: 'e.g. Priya',
    'aria-describedby': errId,
    value: prev.displayName && prev.displayName !== 'Anonymous' ? prev.displayName : S.user?.displayName || '',
  });
  const nameErr = h('div', { class: 'field__error', id: errId, 'aria-live': 'polite' });
  const nameField = h(
    'div',
    { class: 'field' },
    h('label', { class: 'field__label', for: nameId }, 'Your name'),
    nameInput,
    h('span', { class: 'field__hint' }, `${firstName(ownerName())} will see this name with your score.`),
    nameErr,
  );

  const anon = h('input', { type: 'checkbox', class: 'switch', id: 'p-anon', checked: Boolean(prev.isAnonymous) && st.allowAnonymous });
  const hide = h('input', { type: 'checkbox', class: 'switch', id: 'p-hide', checked: Boolean(prev.hideFromLeaderboard) });
  const syncAnon = () => {
    nameField.hidden = anon.checked;
    photoField && (photoField.hidden = anon.checked);
  };
  anon.addEventListener('change', syncAnon);

  let photoField = null;
  if (await storageAvailable()) {
    const file = h('input', { type: 'file', id: 'p-photo', accept: 'image/*' });
    const preview = h('span', { class: 'photo-pick__btn', 'aria-hidden': 'true' }, icon('camera'));
    if (photoUrlCache || prev.photoUrl) preview.append(h('img', { src: photoUrlCache || prev.photoUrl, alt: '' }));
    file.addEventListener('change', async () => {
      const f = file.files?.[0];
      if (!f) return;
      if (!f.type.startsWith('image/')) return toast('Please pick an image file', { type: 'error' });
      try {
        photoBlob = await resizeImage(f, 320);
        photoUrlCache = '';
        preview.querySelector('img')?.remove();
        preview.append(h('img', { src: URL.createObjectURL(photoBlob), alt: '' }));
      } catch {
        toast('Couldn’t read that photo', { type: 'error' });
      }
    });
    photoField = h(
      'div',
      { class: 'photo-pick' },
      file,
      h('label', { for: 'p-photo', style: { display: 'contents', cursor: 'pointer' } }, preview),
      h('div', h('label', { for: 'p-photo', class: 'field__label', style: { cursor: 'pointer' } }, 'Add a photo'), h('div', { class: 'field__hint' }, 'Optional · shown next to your score')),
    );
  }

  const form = h(
    'form',
    { class: 'card form-card', novalidate: true },
    nameField,
    photoField,
    h('div', { class: 'divider', role: 'presentation' }),
    st.allowAnonymous
      ? h(
          'label',
          { class: 'switch-row', for: 'p-anon' },
          h('span', { class: 'switch-row__text' }, h('strong', 'Play anonymously'), h('span', 'Your name and photo stay hidden.')),
          anon,
        )
      : null,
    h(
      'label',
      { class: 'switch-row', for: 'p-hide' },
      h('span', { class: 'switch-row__text' }, h('strong', 'Hide me from leaderboards'), h('span', 'Your score still counts for you.')),
      hide,
    ),
  );
  syncAnon();

  const submitBtn = h('button', { type: 'button', class: 'btn btn--primary btn--lg' }, phase === 'before' ? 'Continue' : 'See my score');
  const onSubmit = async (ev) => {
    ev?.preventDefault();
    const isAnonymous = st.allowAnonymous && anon.checked;
    const displayName = nameInput.value.trim().replace(/\s+/g, ' ');
    if (!isAnonymous && displayName.length < 1) {
      nameInput.setAttribute('aria-invalid', 'true');
      nameErr.textContent = 'Please enter a name (or play anonymously).';
      nameInput.focus();
      return;
    }
    nameInput.removeAttribute('aria-invalid');
    nameErr.textContent = '';
    let photoUrl = isAnonymous ? '' : photoUrlCache || prev.photoUrl || '';
    if (!isAnonymous && photoBlob) {
      btnBusy(submitBtn, true, 'Uploading photo…');
      photoUrl = (await uploadPhoto(photoBlob)) || '';
      btnBusy(submitBtn, false);
    }
    S.details = {
      displayName: isAnonymous ? 'Anonymous' : displayName,
      photoUrl: photoUrl || undefined,
      isAnonymous,
      hideFromLeaderboard: hide.checked,
    };
    if (!isAnonymous) remembered.set({ displayName, photoUrl, hideFromLeaderboard: hide.checked });
    saveSession();
    if (phase === 'before') beginQuiz(submitBtn);
    else submit(submitBtn);
  };
  form.addEventListener('submit', onSubmit);
  submitBtn.addEventListener('click', onSubmit);

  setBar({
    left: iconBtn('back', 'Back', () => (phase === 'before' ? renderLanding() : renderQuestion(questions().length - 1, true))),
    title: h('span', phase === 'before' ? 'About you' : 'Almost there!'),
    progress: phase === 'after' ? 1 : undefined,
  });
  show(
    h(
      'section',
      { 'aria-labelledby': 'details-title' },
      h(
        'div',
        { class: 'screen__head' },
        h('h1', { id: 'details-title' }, phase === 'before' ? 'Who’s playing?' : 'Last step before your score'),
        h('p', 'No phone number or email — just a name for the scoreboard.'),
      ),
      form,
    ),
  );
  setDock(submitBtn);
}

function resizeImage(file, max) {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.onload = () => {
      const scale = Math.min(1, max / Math.max(img.width, img.height));
      const c = document.createElement('canvas');
      c.width = Math.round(img.width * scale);
      c.height = Math.round(img.height * scale);
      c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
      URL.revokeObjectURL(img.src);
      c.toBlob((b) => (b ? resolve(b) : reject(new Error('encode'))), 'image/jpeg', 0.85);
    };
    img.onerror = reject;
    img.src = URL.createObjectURL(file);
  });
}

async function uploadPhoto(blob) {
  try {
    const { storage, m } = await getStorageApi();
    const r = m.ref(storage, `users/${S.user.uid}/participant/${S.quizId}-${Date.now()}.jpg`);
    const upload = m.uploadBytes(r, blob, { contentType: 'image/jpeg' });
    const timeout = new Promise((_, rej) => setTimeout(() => rej(new Error('timeout')), 15000));
    await Promise.race([upload, timeout]);
    const url = await m.getDownloadURL(r);
    photoUrlCache = url;
    photoBlob = null;
    return url;
  } catch (e) {
    console.warn('[FriendTrap] photo upload skipped', e);
    toast('Couldn’t upload your photo — continuing without it.');
    photoBlob = null;
    return '';
  }
}

// ---------------------------------------------------------------- quiz
function enterQuizHistory() {
  try {
    history.pushState({ ftQuiz: true }, '');
  } catch {
    /* ignore */
  }
}

window.addEventListener('popstate', async () => {
  if (!QUIZ_STEPS.has(S.step)) return;
  enterQuizHistory();
  if (await confirmExit()) renderLanding();
});

function confirmExit() {
  return confirmDialog({
    title: 'Leave the quiz?',
    message: 'Your answers stay saved on this device, so you can pick up where you left off.',
    confirmText: 'Leave',
    cancelText: 'Keep playing',
  });
}

async function beginQuiz(btn) {
  if (!questions().length) return renderError('generic', { retry: boot });
  if (!S.started) {
    btnBusy(btn, true, 'Starting…');
    try {
      await call('startAttempt', { quizId: S.quizId, key: S.key });
      S.started = true;
      track('quiz_start', { quiz_id: S.quizId });
    } catch (e) {
      btnBusy(btn, false);
      if (e.code === 'already-exists') return showExistingResult(e.details?.attemptId || `${S.quizId}_${S.user.uid}`);
      const kind = classify(e);
      if (kind === 'offline') return toast('You’re offline — check your connection and tap again.', { type: 'error' });
      return renderError(kind, { retry: boot });
    }
  }
  enterQuizHistory();
  renderQuestion(Math.min(S.index, questions().length - 1));
}

function renderQuestion(i, back = false) {
  const qs = questions();
  const q = qs[i];
  S.index = i;
  S.step = 'question';
  saveSession();
  const total = qs.length;
  const isLast = i === total - 1;
  const selected = () => S.answers[q.id];

  setBar({
    left: iconBtn('close', 'Exit quiz', async () => {
      if (await confirmExit()) renderLanding();
    }),
    title: h('span', { 'aria-hidden': 'true' }, `${i + 1} / ${total}`),
    progress: (i + (selected() ? 1 : 0)) / total,
  });

  const opts = h('div', { class: 'options', role: 'radiogroup', 'aria-labelledby': `q-${i}` });
  const nextBtn = h('button', { type: 'button', class: 'btn btn--primary btn--lg' });
  const nextLabel = () =>
    isLast ? (settings().participantDetails === 'after' && !S.details ? 'Continue' : 'Submit answers') : 'Next';
  const paintNext = () => {
    nextBtn.replaceChildren(nextLabel(), isLast ? icon('check', { size: 20 }) : icon('next', { size: 20 }));
    nextBtn.disabled = !selected();
  };

  const buttons = (q.options || []).map((o, k) => {
    const b = h(
      'button',
      {
        type: 'button',
        class: 'option',
        role: 'radio',
        'aria-checked': String(selected() === o.id),
        tabindex: '-1',
        dataset: { id: o.id },
      },
      h('span', { class: 'option__key', 'aria-hidden': 'true' }, 'ABCD'[k] || k + 1),
      h('span', o.text),
      h('span', { class: 'option__check', 'aria-hidden': 'true' }, icon('check', { size: 18 })),
    );
    b.addEventListener('click', () => choose(o.id, b));
    return b;
  });
  const focusable = buttons.find((b) => b.dataset.id === selected()) || buttons[0];
  if (focusable) focusable.tabIndex = 0;
  opts.append(...buttons);

  function choose(id, btn) {
    S.answers[q.id] = id;
    saveSession();
    for (const b of buttons) {
      const on = b.dataset.id === id;
      b.setAttribute('aria-checked', String(on));
      b.tabIndex = on ? 0 : -1;
    }
    btn?.focus();
    navigator.vibrate?.(8);
    paintNext();
    const fill = document.querySelector('.appbar__progress > span');
    if (fill) fill.style.width = `${((i + 1) / total) * 100}%`;
  }

  opts.addEventListener('keydown', (e) => {
    const idx = buttons.indexOf(document.activeElement);
    if (idx < 0) return;
    let to = null;
    if (e.key === 'ArrowDown' || e.key === 'ArrowRight') to = (idx + 1) % buttons.length;
    if (e.key === 'ArrowUp' || e.key === 'ArrowLeft') to = (idx - 1 + buttons.length) % buttons.length;
    if (to !== null) {
      e.preventDefault();
      choose(buttons[to].dataset.id, buttons[to]);
    } else if (e.key === 'Enter' && selected()) {
      e.preventDefault();
      nextBtn.click();
    }
  });

  const screen = h(
    'section',
    { 'aria-labelledby': `q-${i}` },
    h(
      'div',
      { class: 'q-count' },
      h('span', `Question ${i + 1} of ${total}`),
      q.category ? h('span', { class: 'pill' }, cap(q.category)) : null,
    ),
    h(
      'div',
      { class: 'q-card' },
      h('h1', { class: 'q-card__text', id: `q-${i}` }, q.text),
      q.imageUrl && /^https?:\/\//.test(q.imageUrl) ? h('img', { class: 'q-card__img', src: q.imageUrl, alt: '' }) : null,
    ),
    opts,
  );
  show(screen, { back });

  nextBtn.addEventListener('click', () => {
    if (!selected() || S.submitting) return;
    if (!isLast) return renderQuestion(i + 1);
    if (settings().participantDetails === 'after' && !S.details) return renderDetails('after');
    submit(nextBtn);
  });
  paintNext();
  const backBtn = i > 0 ? h('button', { type: 'button', class: 'btn btn--ghost btn--lg', 'aria-label': 'Previous question' }, icon('back', { size: 20 }), 'Back') : null;
  backBtn?.addEventListener('click', () => renderQuestion(i - 1, true));
  setDock(backBtn, nextBtn);
  announce(`Question ${i + 1} of ${total}`);
}

const cap = (s) => String(s).charAt(0).toUpperCase() + String(s).slice(1);

async function submit(btn) {
  if (S.submitting) return;
  const qs = questions();
  const missing = qs.findIndex((q) => !S.answers[q.id]);
  if (missing >= 0) {
    toast('Answer every question first');
    return renderQuestion(missing);
  }
  S.submitting = true;
  btnBusy(btn, true, 'Scoring…');
  for (const b of dock.querySelectorAll('button')) b.disabled = true;
  const participant = S.details || { displayName: 'Anonymous', isAnonymous: true, hideFromLeaderboard: true };
  try {
    const result = await call(
      'submitAttempt',
      {
        quizId: S.quizId,
        key: S.key,
        answers: S.answers,
        participant: {
          displayName: participant.displayName,
          ...(participant.photoUrl ? { photoUrl: participant.photoUrl } : {}),
          isAnonymous: Boolean(participant.isAnonymous),
          hideFromLeaderboard: Boolean(participant.hideFromLeaderboard),
        },
        vsAttemptId: S.vs,
        ref: S.ref,
      },
      { timeout: 30000 },
    );
    clearSession();
    track('quiz_complete', { score: result.score, quiz_id: S.quizId });
    S.submitting = false;
    renderResults(result, { fresh: true });
  } catch (e) {
    S.submitting = false;
    if (e.code === 'already-exists') return showExistingResult(e.details?.attemptId || `${S.quizId}_${S.user.uid}`, 'Your answers were already submitted — here’s your result.');
    const kind = classify(e);
    btnBusy(btn, false);
    for (const b of dock.querySelectorAll('button')) b.disabled = false;
    if (kind === 'offline') return toast('Couldn’t submit — you seem to be offline. Your answers are saved; tap Submit to retry.', { type: 'error', duration: 5000 });
    if (kind === 'rate') return toast(ERRORS.rate.msg, { type: 'error', duration: 5000 });
    renderError(kind, { retry: () => renderQuestion(qs.length - 1) });
  }
}

// ---------------------------------------------------------------- results
async function renderResults(result, { fresh = false, note } = {}) {
  S.result = result;
  S.step = 'results';
  const score = Math.max(0, Math.min(100, Math.round(Number(result.score) || 0)));
  const total = result.totalQuestions || questions().length || 0;
  const correct = result.correctAnswers ?? Math.round((score / 100) * total);
  const label = result.categoryLabel || (await categoryLabel(score, result.category));
  const owner = result.ownerName || ownerName();

  setBar({
    right: iconBtn('share', 'Share your result', () => shareResultImage(result, label)),
  });

  const R = 84;
  const C = 2 * Math.PI * R;
  const ringBar = svgEl('circle', { class: 'ring__bar', cx: '100', cy: '100', r: String(R), fill: 'none', stroke: 'url(#ring-grad)', 'stroke-width': '18', 'stroke-linecap': 'round', 'stroke-dasharray': C.toFixed(2), 'stroke-dashoffset': C.toFixed(2) });
  const ringSvg = svgEl(
    'svg',
    { viewBox: '0 0 200 200', 'aria-hidden': 'true' },
    svgEl('defs', {}, svgEl('linearGradient', { id: 'ring-grad', x1: '0', y1: '0', x2: '1', y2: '1' }, svgEl('stop', { offset: '0', 'stop-color': '#7657F6' }), svgEl('stop', { offset: '1', 'stop-color': '#FF5C93' }))),
    svgEl('circle', { class: 'ring__track', cx: '100', cy: '100', r: String(R), fill: 'none', 'stroke-width': '18' }),
    ringBar,
  );
  const num = h('span', '0');
  const ring = h(
    'div',
    { class: 'ring', role: 'img', 'aria-label': `Score ${score} percent` },
    ringSvg,
    h('div', { class: 'ring__label', 'aria-hidden': 'true' }, h('div', { class: 'ring__score' }, num, h('small', '%')), h('div', { class: 'ring__caption' }, 'Friendship score')),
  );

  const challengeBtn = h('button', { type: 'button', class: 'btn btn--primary btn--lg btn--block' }, icon('swords', { size: 20 }), 'Challenge a friend');
  challengeBtn.addEventListener('click', async () => {
    const url = quizUrl({ vs: result.attemptId, ref: S.user?.uid });
    const ch = await shareLink({
      title: result.quizTitle || S.quiz?.title || 'FriendTrap',
      text: `I scored ${score}% on ${owner}’s FriendTrap quiz 😏\nThink you know ${firstName(owner)} better than me? Prove it:`,
      url,
    });
    if (ch !== 'cancelled') recordShare(ch === 'native' ? 'system' : 'copy', 'challenge');
  });
  const shareBtn = h('button', { type: 'button', class: 'btn btn--secondary btn--block' }, icon('share', { size: 20 }), 'Share result card');
  shareBtn.addEventListener('click', () => shareResultImage(result, label, shareBtn));

  const screen = h(
    'section',
    { 'aria-labelledby': 'result-title' },
    note ? h('p', { class: 'note', role: 'note' }, note) : null,
    h(
      'div',
      { class: 'result-hero fade-up' },
      ring,
      h('h1', { class: 'result-label', id: 'result-title' }, label || `${score}%`),
      h('p', { class: 'result-sub' }, `${correct} of ${total} right on ${owner}’s quiz`),
      h(
        'div',
        { class: 'tally' },
        h('div', { class: 'tally__item tally__item--ok' }, h('span', { class: 'tally__num' }, correct), h('span', { class: 'tally__lbl' }, 'Correct')),
        h('div', { class: 'tally__item tally__item--bad' }, h('span', { class: 'tally__num' }, Math.max(0, total - correct)), h('span', { class: 'tally__lbl' }, 'Incorrect')),
      ),
    ),
    result.vs ? renderVs(result) : null,
    h('div', { class: 'actions' }, challengeBtn, shareBtn),
    settings().showLeaderboard && (S.quizId || result.quizId) ? renderBoard(result, fresh) : null,
    Array.isArray(result.review) && result.review.length ? renderReview(result.review) : null,
    h(
      'div',
      { class: 'section cta-card' },
      h('h2', 'Create your own FriendTrap'),
      h('p', 'Make a quiz about yourself in a minute, share the link, and find out who really knows you.'),
      h(
        'div',
        { class: 'actions' },
        h('a', { class: 'btn btn--primary btn--block', href: playStoreUrl('web_result'), rel: 'noopener' }, icon('app', { size: 20 }), 'Get the free app'),
        isAndroid() ? h('a', { class: 'btn btn--ghost btn--block', href: appIntentUrl(`/q/${S.slug || S.quiz?.slug || ''}`) }, 'Open in app') : null,
      ),
    ),
    h('div', { class: 'actions' }, h('a', { class: 'btn btn--tonal btn--block', href: '/explore/' }, 'Try another quiz')),
    h(
      'p',
      { class: 'foot' },
      h('a', { href: '/terms/' }, 'Terms'),
      ' · ',
      h('a', { href: '/privacy/' }, 'Privacy'),
      S.quizId ? [' · ', h('a', { href: '#report', onclick: (e) => (e.preventDefault(), reportQuiz(S.quizId, result.quizTitle)) }, 'Report quiz')] : null,
    ),
  );
  show(screen);
  setDock();
  announce(`You scored ${score} percent. ${label}`);

  // Animate ring + count-up
  const offset = C * (1 - score / 100);
  if (reducedMotion()) {
    ringBar.style.strokeDashoffset = offset;
    num.textContent = score;
  } else {
    requestAnimationFrame(() => requestAnimationFrame(() => (ringBar.style.strokeDashoffset = offset)));
    const t0 = performance.now();
    const tick = (t) => {
      const p = Math.min(1, (t - t0) / 1600);
      num.textContent = Math.round(score * (1 - Math.pow(1 - p, 3)));
      if (p < 1) requestAnimationFrame(tick);
    };
    requestAnimationFrame(tick);
    if (fresh && score >= 80) setTimeout(confetti, 700);
  }
}

function svgEl(tag, attrs = {}, ...children) {
  const el = document.createElementNS('http://www.w3.org/2000/svg', tag);
  for (const [k, v] of Object.entries(attrs)) el.setAttribute(k, v);
  el.append(...children);
  return el;
}

function renderVs(result) {
  const vs = result.vs;
  const a = vs.a || {};
  const b = vs.b || {};
  const meIsA = a.attemptId ? a.attemptId === result.attemptId : true;
  const me = meIsA ? a : b;
  const them = meIsA ? b : a;
  const myWin = vs.winner === 'tie' ? null : (vs.winner === 'a') === meIsA;
  const side = (s, who, win) =>
    h(
      'div',
      { class: `vs__side${win ? ' vs__side--win' : ''}` },
      avatar(s.participantName || who, s.participantPhoto || s.photoUrl, 52),
      h('span', { class: 'vs__name' }, who),
      h('span', { class: 'vs__score' }, `${Math.round(s.score ?? 0)}%`),
    );
  const verdict =
    vs.winner === 'tie'
      ? 'It’s a tie! 🤝'
      : myWin
        ? `You win by ${Math.abs(vs.difference ?? (me.score ?? 0) - (them.score ?? 0))} points! 🏆`
        : `${firstName(them.participantName) || 'Your friend'} wins this round 😅`;
  return h(
    'div',
    { class: 'section' },
    h('h2', { class: 'section__title' }, icon('swords'), 'Versus'),
    h(
      'div',
      { class: 'vs fade-up', role: 'group', 'aria-label': 'Versus comparison' },
      side(me, 'You', myWin === true),
      h('span', { class: 'vs__mid', 'aria-hidden': 'true' }, 'VS'),
      side(them, them.participantName || 'Friend', myWin === false),
      h('p', { class: 'vs__verdict' }, verdict),
    ),
  );
}

function renderReview(review) {
  const byId = Object.fromEntries(questions().map((q) => [q.id, q]));
  const optText = (q, id) => q?.options?.find((o) => o.id === id)?.text || '—';
  return h(
    'div',
    { class: 'section' },
    h('h2', { class: 'section__title' }, icon('check'), 'Answer review'),
    h(
      'ol',
      { class: 'review', style: { listStyle: 'none', padding: 0, margin: 0 } },
      review.map((r, i) => {
        const q = byId[r.questionId];
        return h(
          'li',
          { class: 'review__item' },
          h(
            'div',
            { class: 'review__q' },
            h('span', { class: `review__badge review__badge--${r.isCorrect ? 'ok' : 'bad'}`, role: 'img', 'aria-label': r.isCorrect ? 'Correct' : 'Incorrect' }, icon(r.isCorrect ? 'check' : 'x', { size: 16 })),
            h('span', q?.text || `Question ${i + 1}`),
          ),
          h('p', { class: 'review__ans' }, 'You said: ', h('b', optText(q, r.selectedOptionId))),
          r.isCorrect ? null : h('p', { class: 'review__ans' }, 'Answer: ', h('b', optText(q, r.correctOptionId))),
        );
      }),
    ),
  );
}

function renderBoard(result, fresh) {
  const list = h('ol', { class: 'board', 'aria-label': 'Top 10 leaderboard' }, h('li', { class: 'board__empty' }, h('span', { class: 'spinner', 'aria-hidden': 'true' }), h('span', { class: 'sr-only' }, 'Loading leaderboard')));
  const quizId = S.quizId || result.quizId;
  let tries = 0;
  const load = async () => {
    tries++;
    try {
      const { db, m } = await getDb();
      const snap = await queryServer(m.query(m.collection(db, 'quizzes', quizId, 'leaderboard'), m.orderBy('score', 'desc'), m.limit(10)));
      const rows = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      // Fresh result not on the board yet (trigger still running)? Poll a couple more times.
      const meListed = rows.some((r) => (r.participantId || r.id) === S.user?.uid);
      if (fresh && !meListed && tries < 3 && !S.details?.isAnonymous && !S.details?.hideFromLeaderboard) setTimeout(load, 3000);
      if (!rows.length) {
        list.replaceChildren(h('li', { class: 'board__empty' }, 'No one on the board yet — you could be first!'));
        return;
      }
      list.replaceChildren(
        ...rows.map((r, i) =>
          h(
            'li',
            { class: (r.participantId || r.id) === S.user?.uid ? 'is-me' : '' },
            h('span', { class: 'board__rank' }, ['🥇', '🥈', '🥉'][i] || i + 1),
            avatar(r.displayName, r.photoUrl, 36),
            h('span', { class: 'board__name' }, r.displayName || 'Friend', (r.participantId || r.id) === S.user?.uid ? ' (you)' : ''),
            h('span', { class: 'board__score' }, `${Math.round(r.score ?? 0)}%`),
          ),
        ),
      );
    } catch (e) {
      console.warn('[FriendTrap] leaderboard unavailable', e);
      list.replaceChildren(h('li', { class: 'board__empty' }, 'Leaderboard is unavailable right now.'));
    }
  };
  // The leaderboard is written by a Firestore trigger; give a fresh submission a moment to land.
  setTimeout(load, fresh ? 1500 : 0);
  return h('div', { class: 'section' }, h('h2', { class: 'section__title' }, icon('trophy'), 'Leaderboard'), list);
}

// ---------------------------------------------------------------- share image (canvas)
async function shareResultImage(result, label, btn) {
  btnBusy(btn, true, 'Making your card…');
  try {
    const blob = await drawResultCard(result, label);
    const file = new File([blob], 'friendtrap-result.png', { type: 'image/png' });
    const url = quizUrl({ vs: result.attemptId, ref: S.user?.uid });
    const text = `I scored ${Math.round(result.score)}% on ${result.ownerName || ownerName()}’s FriendTrap! Can you beat me? ${url}`;
    if (navigator.canShare?.({ files: [file] })) {
      try {
        await navigator.share({ files: [file], title: 'My FriendTrap score', text });
        recordShare('system', 'result_image');
      } catch (e) {
        if (e?.name !== 'AbortError') downloadBlob(blob);
      }
    } else {
      downloadBlob(blob);
      recordShare('other', 'result_download');
      toast('Result card saved — post it anywhere!', { type: 'success' });
    }
  } catch (e) {
    console.warn(e);
    toast('Couldn’t create the result card', { type: 'error' });
  } finally {
    btnBusy(btn, false);
  }
}

function downloadBlob(blob) {
  const a = h('a', { href: URL.createObjectURL(blob), download: 'friendtrap-result.png' });
  document.body.append(a);
  a.click();
  setTimeout(() => (URL.revokeObjectURL(a.href), a.remove()), 1000);
}

async function drawResultCard(result, label) {
  const W = 1080;
  const H = 1350;
  const c = document.createElement('canvas');
  c.width = W;
  c.height = H;
  const x = c.getContext('2d');
  try {
    await Promise.all([document.fonts.load('800 80px "Plus Jakarta Sans"'), document.fonts.load('600 40px "Plus Jakarta Sans"')]);
  } catch {
    /* fall back to system font */
  }
  const F = '"Plus Jakarta Sans", system-ui, sans-serif';
  const score = Math.round(Number(result.score) || 0);

  const bg = x.createLinearGradient(0, 0, W, H);
  bg.addColorStop(0, '#7657F6');
  bg.addColorStop(1, '#FF5C93');
  x.fillStyle = bg;
  x.fillRect(0, 0, W, H);
  // playful blobs
  x.globalAlpha = 0.18;
  x.fillStyle = '#FFC857';
  circle(x, 930, 170, 150);
  x.fillStyle = '#fff';
  circle(x, 120, 1220, 220);
  x.globalAlpha = 1;

  // card
  x.fillStyle = '#fff';
  roundRect(x, 70, 150, W - 140, H - 300, 64);
  x.fill();

  // brand
  const logoImg = await loadImage(`data:image/svg+xml;charset=utf-8,${encodeURIComponent(LOGO_SVG.replace('<svg ', '<svg xmlns="http://www.w3.org/2000/svg" '))}`).catch(() => null);
  if (logoImg) x.drawImage(logoImg, 70, 50, 72, 72);
  x.fillStyle = '#fff';
  x.font = `800 48px ${F}`;
  x.textBaseline = 'middle';
  x.fillText('FriendTrap', 160, 88);

  x.textAlign = 'center';
  x.fillStyle = '#89849A';
  x.font = `700 34px ${F}`;
  x.fillText('MY FRIENDSHIP SCORE', W / 2, 250);

  // ring
  const cx = W / 2;
  const cy = 520;
  const r = 200;
  x.lineWidth = 44;
  x.lineCap = 'round';
  x.strokeStyle = '#F1EEFB';
  x.beginPath();
  x.arc(cx, cy, r, 0, Math.PI * 2);
  x.stroke();
  const rg = x.createLinearGradient(cx - r, cy - r, cx + r, cy + r);
  rg.addColorStop(0, '#7657F6');
  rg.addColorStop(1, '#FF5C93');
  x.strokeStyle = rg;
  x.beginPath();
  x.arc(cx, cy, r, -Math.PI / 2, -Math.PI / 2 + (Math.PI * 2 * Math.max(score, 0.5)) / 100);
  x.stroke();
  x.fillStyle = '#211B35';
  x.font = `800 150px ${F}`;
  x.fillText(`${score}%`, cx, cy + 6);

  x.font = `800 56px ${F}`;
  wrap(x, label || '', cx, 820, W - 260, 66, 2);
  x.fillStyle = '#645F78';
  x.font = `600 38px ${F}`;
  wrap(x, `on ${result.ownerName || ownerName()}’s quiz “${result.quizTitle || S.quiz?.title || 'FriendTrap'}”`, cx, 960, W - 260, 50, 2);

  x.fillStyle = '#7657F6';
  x.font = `800 40px ${F}`;
  x.fillText('Think you can beat me?', cx, 1110);

  x.fillStyle = '#fff';
  x.font = `700 34px ${F}`;
  x.fillText(quizUrl().replace(/^https?:\/\//, ''), cx, H - 80);

  return new Promise((res, rej) => c.toBlob((b) => (b ? res(b) : rej(new Error('toBlob'))), 'image/png'));
}

function circle(x, cx, cy, r) {
  x.beginPath();
  x.arc(cx, cy, r, 0, Math.PI * 2);
  x.fill();
}
function roundRect(x, X, Y, w, hh, r) {
  x.beginPath();
  x.moveTo(X + r, Y);
  x.arcTo(X + w, Y, X + w, Y + hh, r);
  x.arcTo(X + w, Y + hh, X, Y + hh, r);
  x.arcTo(X, Y + hh, X, Y, r);
  x.arcTo(X, Y, X + w, Y, r);
  x.closePath();
}
function wrap(x, text, cx, y, maxW, lh, maxLines) {
  const words = String(text).split(/\s+/);
  const lines = [];
  let line = '';
  for (const w of words) {
    const t = line ? `${line} ${w}` : w;
    if (x.measureText(t).width > maxW && line) {
      lines.push(line);
      line = w;
    } else line = t;
  }
  if (line) lines.push(line);
  lines.slice(0, maxLines).forEach((l, i) => {
    const last = i === maxLines - 1 && lines.length > maxLines;
    x.fillText(last ? `${l.slice(0, -1)}…` : l, cx, y + i * lh);
  });
}
function loadImage(src) {
  return new Promise((res, rej) => {
    const i = new Image();
    i.onload = () => res(i);
    i.onerror = rej;
    i.src = src;
  });
}

// ---------------------------------------------------------------- confetti (respects reduced motion)
function confetti() {
  if (reducedMotion()) return;
  const c = h('canvas', { class: 'confetti', 'aria-hidden': 'true' });
  document.body.append(c);
  const dpr = Math.min(2, devicePixelRatio || 1);
  c.width = innerWidth * dpr;
  c.height = innerHeight * dpr;
  const x = c.getContext('2d');
  x.scale(dpr, dpr);
  const colors = ['#7657F6', '#FF5C93', '#FFC857', '#22C58B', '#A18AFF'];
  const parts = Array.from({ length: 120 }, () => ({
    x: innerWidth / 2,
    y: innerHeight * 0.35,
    vx: (Math.random() - 0.5) * 12,
    vy: Math.random() * -12 - 4,
    s: Math.random() * 6 + 5,
    r: Math.random() * Math.PI,
    vr: (Math.random() - 0.5) * 0.3,
    c: colors[(Math.random() * colors.length) | 0],
  }));
  const t0 = performance.now();
  const step = (t) => {
    x.clearRect(0, 0, innerWidth, innerHeight);
    for (const p of parts) {
      p.vy += 0.35;
      p.x += p.vx;
      p.y += p.vy;
      p.r += p.vr;
      x.save();
      x.translate(p.x, p.y);
      x.rotate(p.r);
      x.fillStyle = p.c;
      x.fillRect(-p.s / 2, -p.s / 4, p.s, p.s / 2);
      x.restore();
    }
    if (t - t0 < 2600) requestAnimationFrame(step);
    else c.remove();
  };
  requestAnimationFrame(step);
}

// ---------------------------------------------------------------- go
if (root) {
  buildShell();
  window.addEventListener('online', () => {
    if (S.step === 'error') boot();
  });
  boot();
}
