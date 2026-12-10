# TidyBoxHub Website, Account Portal & GitHub CI/CD (`web/`)

Static bilingual (**English LTR default** + **Arabic RTL toggle**) marketing, pricing, download hub, and **Firebase Account Portal** engineered for **GitHub Releases + GitHub Pages** (or **Cloudflare Pages + R2**) + **Paddle** + **Firebase Auth & Firestore**.

## Automated Build & Linking via GitHub Actions
1. **Build Mac (`.dmg`), Windows (`.exe`), and Android (`.apk`)**:
   - Open your GitHub repository -> **Actions** -> **Build & Publish TidyBoxHub Apps** -> **Run workflow** (or push a tag like `v1.0.0`).
   - GitHub Actions compiles on `macos-latest`, `windows-latest`, and `ubuntu-latest` and publishes all 3 installers to **GitHub Releases** (`latest`).
2. **Deploy Website with Auto-Linked Downloads**:
   - In GitHub repository **Settings -> Pages**, set **Source** to **GitHub Actions**.
   - Pushing changes to `web/` automatically deploys the site AND populates `githubRepo` in `web/config.js` so all `.DMG`, `.EXE`, and Android download buttons link directly to `releases/latest/download/...`.
   - *(If hosting externally on Cloudflare Pages / Vercel, set `githubRepo: "owner/repo"` inside `web/config.js`.)*
3. **Firebase Google Sign-In Domain**:
   - Add your live Pages domain (e.g. `username.github.io` or custom domain) in Firebase Console -> **Authentication -> Settings -> Authorized domains**.
