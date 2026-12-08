// Landing page: renders the templates preview from /shared/templates.json.
import { h } from './ui.js';

const grid = document.getElementById('templates');

async function renderTemplates() {
  if (!grid) return;
  try {
    const res = await fetch('/shared/templates.json');
    if (!res.ok) throw new Error(String(res.status));
    const templates = await res.json();
    grid.replaceChildren(
      ...templates.slice(0, 8).map((t, i) => {
        const [a, b] = t.gradient || ['#7657F6', '#FF5C93'];
        return h(
          'li',
          {
            class: 'tpl',
            style: { background: `linear-gradient(135deg, ${a}, ${b})`, animationDelay: `${i * 40}ms` },
          },
          h('span', { class: 'tpl__emoji', 'aria-hidden': 'true' }, t.emoji || '💜'),
          h('span', { class: 'tpl__count' }, `${t.questions?.length || 10} questions`),
          h('h3', t.title),
          h('p', t.description),
        );
      }),
    );
  } catch {
    grid.replaceChildren(h('li', { class: 'pill' }, 'Templates are loading slowly — open the app to see them all.'));
  }
}

renderTemplates();
