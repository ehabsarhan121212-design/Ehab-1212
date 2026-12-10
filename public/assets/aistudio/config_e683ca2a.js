/**
 * TidyBoxHub Web Configuration
 * Powered by Cloudflare Pages + Cloudflare R2 + Paddle (Merchant of Record) + Firebase.
 */
window.TIDYBOXHUB_CONFIG = {
  brandName: "TidyBoxHub",
  supportEmail: "ahmedsamara1277@gmail.com",
  defaultLanguage: "en", // "en" (Global default) or "ar"

  // Set "owner/repo" once pushed to GitHub (auto-filled during GitHub Pages deploy)
  // so macOS (.dmg), Windows (.exe), and Android (.apk) download directly from Releases.
  githubRepo: "ahmedsamara1277/TidyBoxHub",

  // Optional custom URLs (overrides GitHub Releases, e.g. Cloudflare R2 / Google Play)
  downloads: {
    macos: "",
    windows: "",
    android: ""
  },

  // Paddle (Merchant of Record) checkout links
  checkout: {
    proMonthly: "", // $7.99 / month
    proAnnual: "",  // $44.99 / year
    lifetime: "",   // $49.99 one-time
    teams: ""       // $4 / user / month
  },

  // Firebase Web client identifiers matching the provisioned Android backend
  firebase: {
    apiKey: "AIzaSyDuUDmr9_FE5OuaetbcS6nqge-dJgn-8g0",
    authDomain: "gen-lang-client-0897197190.firebaseapp.com",
    projectId: "gen-lang-client-0897197190",
    storageBucket: "gen-lang-client-0897197190.firebasestorage.app",
    messagingSenderId: "352499755255",
    appId: "1:352499755255:android:40d12a9a70a62b10308bf2",
    databaseId: "ai-studio-android-remixfil-b11ed2f9-004e-4635-b7eb-b66ea83e5291"
  }
};
