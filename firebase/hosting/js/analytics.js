// Firebase Analytics wrapper. Events are sent only when the Firebase config has a measurementId
// and Analytics is supported. Calls before initialisation are queued; failures are silent.
// Contract events used on the web: link_open, quiz_start, quiz_complete {score}, quiz_shared {channel}.
import { config } from './config.js';
import { getApp, isLocal } from './firebase.js';

let ready;

function init() {
  ready ??= (async () => {
    if (isLocal) return null; // never pollute production analytics from local runs
    const { app, options } = await getApp();
    if (!options.measurementId) return null;
    const m = await import(`https://www.gstatic.com/firebasejs/${config.firebaseSdkVersion}/firebase-analytics.js`);
    if (!(await m.isSupported())) return null;
    const analytics = m.getAnalytics(app);
    return (name, params) => m.logEvent(analytics, name, params);
  })().catch(() => null);
  return ready;
}

export function track(name, params = {}) {
  init().then((log) => {
    try {
      log?.(name, params);
    } catch {
      /* ignore */
    }
  });
}
