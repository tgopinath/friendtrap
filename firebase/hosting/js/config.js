// FriendTrap web configuration. Edit these values per environment.
// Firebase project config itself is NOT here: it is read at runtime from Hosting's reserved
// /__/firebase/init.json (or a demo config when running against the local emulators).
export const config = {
  appName: 'FriendTrap',
  tagline: 'How well do your friends really know you?',

  // Android app
  appPackage: 'com.gopinath.friendtrap',
  playStoreUrl: 'https://play.google.com/store/apps/details?id=com.gopinath.friendtrap',

  // App Check (reCAPTCHA Enterprise). Leave empty to disable App Check on the web.
  recaptchaSiteKey: '',

  // Contact address shown on Terms / Privacy / footers. Replace before launch.
  supportEmail: 'support@your-domain.example',

  // Firebase
  firebaseSdkVersion: '12.6.0',
  functionsRegion: 'asia-south1',

  // Local development: project id used when /__/firebase/init.json is not available
  // (e.g. when the hosting folder is served by `python3 -m http.server`).
  devProjectId: 'demo-friendtrap',
  // Port of the Hosting emulator; on this port /__/firebase/init.json is fetched even on localhost.
  hostingEmulatorPorts: ['5000', '5002'],
  emulators: { auth: 9099, firestore: 8080, functions: 5001, storage: 9199 },
};

export default config;
