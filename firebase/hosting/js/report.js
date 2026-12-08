// "Report quiz" sheet shared by the play app and Explore. Calls reportContent.
import { call, ensureUser } from './firebase.js';
import { h, openDialog, toast } from './ui.js';

// Must match REPORT_REASONS in functions/src/domain/requests.ts
const REASONS = [
  ['inappropriate', 'Inappropriate or offensive'],
  ['harassment', 'Bullying or harassment'],
  ['hate', 'Hate speech'],
  ['privacy', 'Shares someone’s private info'],
  ['impersonation', 'Pretends to be someone else'],
  ['spam', 'Spam or scam'],
  ['other', 'Something else'],
];

export function reportQuiz(quizId, title = 'this quiz') {
  const name = `reason-${Math.random().toString(36).slice(2, 7)}`;
  const list = h(
    'div',
    { class: 'radio-list', role: 'radiogroup', 'aria-label': 'Reason' },
    REASONS.map(([value, label], i) =>
      h('label', h('input', { type: 'radio', name, value, checked: i === 0 }), label),
    ),
  );
  const details = h('textarea', {
    class: 'input',
    rows: '3',
    maxlength: '500',
    placeholder: 'Anything else we should know? (optional)',
    'aria-label': 'Details (optional)',
    style: { resize: 'vertical' },
  });
  openDialog({
    title: 'Report quiz',
    body: [h('p', `Tell us what’s wrong with “${title}”. Reports are anonymous to the creator.`), list, details],
    actions: [
      { label: 'Cancel', value: 'cancel' },
      {
        label: 'Send report',
        variant: 'danger',
        onClick: async (close) => {
          const btn = document.activeElement;
          if (btn) btn.disabled = true;
          try {
            await ensureUser();
            const reason = list.querySelector('input:checked')?.value || 'other';
            await call('reportContent', { targetType: 'quiz', targetId: quizId, reason, details: details.value.trim() });
            toast('Thanks — our team will review it.', { type: 'success' });
            close('ok');
          } catch (e) {
            if (btn) btn.disabled = false;
            const msg =
              e.code === 'resource-exhausted'
                ? 'You’ve sent a lot of reports today. Try again tomorrow.'
                : 'Couldn’t send the report. Check your connection and try again.';
            toast(msg, { type: 'error' });
          }
          return true; // keep open until we close it ourselves
        },
      },
    ],
  });
}
