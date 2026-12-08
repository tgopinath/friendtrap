// Explore: public, published quizzes ordered by trendingScore, with category chips, keyword search and paging.
import { getDb, normalizeError, isNetworkError, queryServer } from './firebase.js';
import { reportQuiz } from './report.js';
import { h, icon, avatar, formatCount } from './ui.js';

const PAGE = 20;
const CATEGORIES = [
  ['', 'Trending', '🔥'],
  ['bestfriends', 'Best Friends', '🤝'],
  ['college', 'College', '🎓'],
  ['couples', 'Couples', '💞'],
  ['family', 'Family', '🏡'],
  ['funny', 'Funny', '😂'],
  ['personality', 'Personality', '✨'],
  ['general', 'General Knowledge About Friends', '🧠'],
];

const els = {
  chips: document.getElementById('chips'),
  results: document.getElementById('results'),
  state: document.getElementById('state'),
  more: document.getElementById('load-more'),
  form: document.getElementById('search-form'),
  input: document.getElementById('search-input'),
  status: document.getElementById('results-status'),
};

const url = new URLSearchParams(location.search);
const S = {
  category: CATEGORIES.some(([k]) => k === url.get('c')) ? url.get('c') : '',
  term: (url.get('q') || '').trim(),
  cursor: null,
  done: false,
  loading: false,
  token: 0,
};
let templates = {};

function renderChips() {
  els.chips.replaceChildren(
    ...CATEGORIES.map(([key, label, emoji]) =>
      h(
        'button',
        {
          type: 'button',
          class: 'chip',
          'aria-pressed': String(!S.term && S.category === key),
          onclick: () => {
            S.category = key;
            S.term = '';
            els.input.value = '';
            reset();
          },
        },
        h('span', { 'aria-hidden': 'true' }, emoji),
        label,
      ),
    ),
  );
}

function syncUrl() {
  const p = new URLSearchParams();
  if (S.term) p.set('q', S.term);
  else if (S.category) p.set('c', S.category);
  const qs = p.toString();
  history.replaceState(null, '', qs ? `?${qs}` : location.pathname);
}

function searchToken(term) {
  // searchKeywords holds lower-case keywords; array-contains matches one keyword.
  return term.toLowerCase().replace(/[^\p{L}\p{N}\s]/gu, ' ').trim().split(/\s+/)[0] || '';
}

function reset() {
  S.cursor = null;
  S.done = false;
  S.token++;
  els.results.replaceChildren();
  els.state.replaceChildren();
  renderChips();
  syncUrl();
  load();
}

function skeletons() {
  return Array.from({ length: 6 }, () => h('div', { class: 'skeleton sk-card', 'aria-hidden': 'true' }));
}

async function load() {
  if (S.loading || S.done) return;
  S.loading = true;
  const token = S.token;
  els.more.hidden = true;
  const sk = skeletons();
  els.results.append(...sk);
  els.results.setAttribute('aria-busy', 'true');
  try {
    const { db, m } = await getDb();
    const c = [m.where('visibility', '==', 'public'), m.where('status', '==', 'published')];
    const tok = searchToken(S.term);
    if (tok) c.push(m.where('searchKeywords', 'array-contains', tok));
    else if (S.category) c.push(m.where('category', '==', S.category));
    c.push(m.orderBy('trendingScore', 'desc'));
    if (S.cursor) c.push(m.startAfter(S.cursor));
    c.push(m.limit(PAGE));
    const snap = await queryServer(m.query(m.collection(db, 'quizzes'), ...c));
    if (token !== S.token) return;
    sk.forEach((n) => n.remove());
    const docs = snap.docs;
    S.cursor = docs[docs.length - 1] || S.cursor;
    S.done = docs.length < PAGE;
    els.results.append(...docs.map((d) => card({ id: d.id, ...d.data() })));
    if (!els.results.childElementCount) empty();
    els.status.textContent = `${els.results.childElementCount} quizzes shown`;
    els.more.hidden = S.done;
  } catch (e) {
    if (token !== S.token) return;
    sk.forEach((n) => n.remove());
    error(normalizeError(e));
  } finally {
    if (token === S.token) {
      S.loading = false;
      els.results.removeAttribute('aria-busy');
    }
  }
}

function card(q) {
  const t = templates[q.templateId] || {};
  const g = q.theme?.gradient || t.gradient || ['#7657F6', '#FF5C93'];
  const cover = h('div', { class: 'qcard__cover', style: { background: `linear-gradient(135deg, ${g[0]}, ${g[1]})` } });
  if (q.coverImage && /^https?:\/\//.test(q.coverImage)) {
    const img = h('img', { src: q.coverImage, alt: '', loading: 'lazy' });
    img.addEventListener('error', () => img.remove());
    cover.append(img);
  } else cover.append(h('span', { class: 'qcard__emoji', 'aria-hidden': 'true' }, t.emoji || '💘'));
  if (q.featured) cover.append(h('span', { class: 'qcard__badge' }, '⭐ Quiz of the Week'));
  const owner = q.owner?.displayName || 'A friend';
  const titleId = `qt-${q.id}`;
  return h(
    'article',
    { class: 'qcard', 'aria-labelledby': titleId },
    cover,
    h(
      'div',
      { class: 'qcard__body' },
      h('div', { class: 'qcard__owner' }, avatar(owner, q.owner?.photoUrl, 26), h('span', owner)),
      h('h2', { id: titleId }, q.title || 'Untitled quiz'),
      h(
        'div',
        { class: 'qcard__meta' },
        h('span', { class: 'pill' }, `${q.questionCount || q.questions?.length || 0} questions`),
        h('span', { class: 'pill' }, `${formatCount(q.stats?.totalAttempts)} played`),
      ),
      h(
        'div',
        { class: 'qcard__actions' },
        h('a', { class: 'btn btn--primary btn--sm', href: `/q/${encodeURIComponent(q.slug || '')}`, 'aria-label': `Play ${q.title || 'quiz'}` }, icon('play', { size: 18 }), 'Play'),
        h('button', { type: 'button', class: 'icon-btn', 'aria-label': `Report ${q.title || 'quiz'}`, onclick: () => reportQuiz(q.id, q.title) }, icon('flag', { size: 20 })),
      ),
    ),
  );
}

function stateView(art, title, msg, action) {
  els.state.replaceChildren(
    h('div', { class: 'state' }, h('div', { class: 'state__art', 'aria-hidden': 'true' }, art), h('h2', { class: 'state__title' }, title), h('p', { class: 'state__msg' }, msg), action ? h('div', { class: 'state__actions' }, action) : null),
  );
}

function empty() {
  if (S.term) stateView('🔎', `No quizzes for “${S.term}”`, 'Try another keyword, or browse a category instead.');
  else stateView('🌱', 'Nothing here yet', 'Be the first — create a quiz in the app and it could show up here.');
}

function error(e) {
  const offline = !navigator.onLine || isNetworkError(e);
  stateView(
    offline ? '📡' : '😵‍💫',
    offline ? 'Can’t reach FriendTrap' : 'Couldn’t load quizzes',
    offline ? 'Check your connection and try again.' : 'Something went wrong on our side. Please try again.',
    h('button', { type: 'button', class: 'btn btn--primary btn--block', onclick: () => ((S.done = false), els.state.replaceChildren(), load()) }, icon('refresh', { size: 20 }), 'Try again'),
  );
  console.warn('[FriendTrap] explore query failed', e.code, e.message);
}

els.more.addEventListener('click', load);
els.form.addEventListener('submit', (e) => {
  e.preventDefault();
  S.term = els.input.value.trim();
  reset();
});
els.input.addEventListener('search', () => {
  if (!els.input.value && S.term) {
    S.term = '';
    reset();
  }
});
addEventListener('online', () => {
  if (els.state.childElementCount && !els.results.childElementCount) reset();
});

els.input.value = S.term;
renderChips();
fetch('/shared/templates.json')
  .then((r) => (r.ok ? r.json() : []))
  .then((list) => (templates = Object.fromEntries(list.map((t) => [t.id, t]))))
  .catch(() => {})
  .finally(load);
