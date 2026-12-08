// Shared Firebase bootstrap for every FriendTrap web page.
// - Reads config from Hosting's /__/firebase/init.json (demo config on localhost without the Hosting emulator)
// - Connects to emulators on localhost (auth 9099, firestore 8080, functions 5001)
// - App Check (reCAPTCHA Enterprise) only when config.recaptchaSiteKey is set
// - Modules are lazy-loaded so a page only downloads what it uses.
import { config } from './config.js';

const SDK = `https://www.gstatic.com/firebasejs/${config.firebaseSdkVersion}`;
const host = location.hostname;
export const isLocal =
  host === 'localhost' || host === '127.0.0.1' || host === '[::1]' || host.endsWith('.localhost');

export class AppError extends Error {
  constructor(code, message, details) {
    super(message || code);
    this.code = code;
    this.details = details;
  }
}

const mod = (name) => import(`${SDK}/firebase-${name}.js`);

// Local-only escape hatch for running a second emulator suite on other ports:
// localStorage.setItem('ft:emulators', '{"auth":19099,"firestore":18080,"functions":15001}')
const EMU = { ...config.emulators };
if (isLocal) {
  try {
    Object.assign(EMU, JSON.parse(localStorage.getItem('ft:emulators') || '{}'));
  } catch {
    /* ignore */
  }
}

let appPromise;
let authPromise;
let dbPromise;
let fnPromise;
let storagePromise;

async function loadOptions() {
  const useInitJson = !isLocal || config.hostingEmulatorPorts.includes(location.port);
  if (useInitJson) {
    try {
      const res = await fetch('/__/firebase/init.json', { cache: 'no-store' });
      if (res.ok) return await res.json();
    } catch {
      /* fall through */
    }
  }
  if (isLocal) {
    const id = config.devProjectId;
    return {
      projectId: id,
      apiKey: 'demo-api-key',
      authDomain: `${id}.firebaseapp.com`,
      storageBucket: `${id}.appspot.com`,
      appId: '1:000000000000:web:demo',
    };
  }
  throw new AppError('config', 'Could not load the app configuration.');
}

/** Returns { app, options }. */
export function getApp() {
  appPromise ??= (async () => {
    const [{ initializeApp }, options] = await Promise.all([mod('app'), loadOptions()]);
    const app = initializeApp(options);
    if (config.recaptchaSiteKey) {
      try {
        if (isLocal) self.FIREBASE_APPCHECK_DEBUG_TOKEN = true;
        const { initializeAppCheck, ReCaptchaEnterpriseProvider } = await mod('app-check');
        initializeAppCheck(app, {
          provider: new ReCaptchaEnterpriseProvider(config.recaptchaSiteKey),
          isTokenAutoRefreshEnabled: true,
        });
      } catch (e) {
        console.warn('[FriendTrap] App Check not initialised', e);
      }
    }
    return { app, options };
  })();
  appPromise.catch(() => (appPromise = undefined));
  return appPromise;
}

/** Returns { auth, m } where m is the firebase-auth module. */
export function getAuthApi() {
  authPromise ??= (async () => {
    const [{ app }, m] = await Promise.all([getApp(), mod('auth')]);
    // initializeAuth without a popup/redirect resolver: avoids loading the auth iframe on every page
    // (admin passes m.browserPopupRedirectResolver explicitly to signInWithPopup / signInWithRedirect).
    let auth;
    try {
      auth = m.initializeAuth(app, { persistence: [m.indexedDBLocalPersistence, m.browserLocalPersistence, m.inMemoryPersistence] });
    } catch {
      auth = m.getAuth(app);
    }
    if (isLocal) m.connectAuthEmulator(auth, `http://${host}:${EMU.auth}`, { disableWarnings: true });
    return { auth, m };
  })();
  authPromise.catch(() => (authPromise = undefined));
  return authPromise;
}

/** Returns { db, m } where m is the firebase-firestore module. */
export function getDb() {
  dbPromise ??= (async () => {
    const [{ app }, m] = await Promise.all([getApp(), mod('firestore')]);
    const db = m.getFirestore(app);
    if (isLocal) m.connectFirestoreEmulator(db, host, EMU.firestore);
    return { db, m };
  })();
  dbPromise.catch(() => (dbPromise = undefined));
  return dbPromise;
}

function getFns() {
  fnPromise ??= (async () => {
    const [{ app }, m] = await Promise.all([getApp(), mod('functions')]);
    const functions = m.getFunctions(app, config.functionsRegion);
    if (isLocal) m.connectFunctionsEmulator(functions, host, EMU.functions);
    return { functions, m };
  })();
  fnPromise.catch(() => (fnPromise = undefined));
  return fnPromise;
}

/** Returns { storage, m } or throws if Storage is not configured. */
export function getStorageApi() {
  storagePromise ??= (async () => {
    const [{ app, options }, m] = await Promise.all([getApp(), mod('storage')]);
    if (!options.storageBucket) throw new AppError('storage-unavailable', 'Storage is not configured.');
    const storage = m.getStorage(app);
    if (isLocal) m.connectStorageEmulator(storage, host, EMU.storage);
    return { storage, m };
  })();
  storagePromise.catch(() => (storagePromise = undefined));
  return storagePromise;
}

/** Waits for the persisted auth state and returns the current user (may be null). */
export async function currentUser() {
  const { auth } = await getAuthApi();
  await auth.authStateReady();
  return auth.currentUser;
}

/** Reuses the signed-in user or signs in anonymously. */
export async function ensureUser() {
  const { auth, m } = await getAuthApi();
  await auth.authStateReady();
  if (auth.currentUser) return auth.currentUser;
  try {
    const cred = await m.signInAnonymously(auth);
    return cred.user;
  } catch (e) {
    throw normalizeError(e);
  }
}

/** Removes undefined / null / '' values so callables receive clean payloads. */
function clean(obj) {
  const out = {};
  for (const [k, v] of Object.entries(obj || {})) {
    if (v === undefined || v === null || v === '') continue;
    out[k] = v;
  }
  return out;
}

/** Calls an HTTPS callable in asia-south1 and returns response.data. Throws AppError. */
export async function call(name, data = {}, { timeout = 25000 } = {}) {
  if (!navigator.onLine) throw new AppError('offline', 'You appear to be offline.');
  try {
    const { functions, m } = await getFns();
    const fn = m.httpsCallable(functions, name, { timeout });
    const res = await fn(clean(data));
    return res.data;
  } catch (e) {
    throw normalizeError(e);
  }
}

const NETWORK_CODES = new Set([
  'internal',
  'unavailable',
  'deadline-exceeded',
  'network-request-failed',
  'offline',
  'config',
]);

/** Normalises Firebase errors to AppError with a short code (no "functions/" or "auth/" prefix). */
export function normalizeError(e) {
  if (e instanceof AppError) return e;
  const raw = String(e?.code || 'unknown');
  let code = raw.includes('/') ? raw.split('/').pop() : raw;
  if (!navigator.onLine) code = 'offline';
  // A failed fetch to the callable endpoint surfaces as "internal" with message "internal".
  if (code === 'internal' && (!e?.message || e.message === 'internal')) code = 'unavailable';
  // HTTP 404 from the callable endpoint itself (function not deployed / emulator still loading) has no server message.
  if (code === 'not-found' && /^not[-_ ]?found$/i.test(String(e?.message || '').trim())) code = 'unavailable';
  return new AppError(code, e?.message || code, e?.details);
}

export function isNetworkError(e) {
  return NETWORK_CODES.has(e?.code) || e?.name === 'TypeError';
}

/** Runs a Firestore query against the server (never a silent empty cache result), with a timeout. */
export async function queryServer(q, { timeout = 12000 } = {}) {
  const { m } = await getDb();
  let timer;
  const t = new Promise((_, rej) => {
    timer = setTimeout(() => rej(new AppError('unavailable', 'Timed out reaching the database.')), timeout);
  });
  try {
    return await Promise.race([m.getDocsFromServer(q), t]);
  } catch (e) {
    throw normalizeError(e);
  } finally {
    clearTimeout(timer);
  }
}
