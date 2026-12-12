# ARCHON Website

A responsive one-page landing website for ARCHON, built with plain HTML, CSS and JavaScript. No build tools or paid services are required.

## Preview locally

1. Extract the project folder.
2. Open `index.html` in a modern browser.
3. For a local development server, run `python -m http.server 8000` from this folder and visit `http://localhost:8000`.

## Publish for free with GitHub Pages

1. Create a GitHub repository, for example `archon-website`.
2. Upload `index.html`, `styles.css`, `script.js`, `README.md`, and the `assets` folder to the repository root.
3. Open **Settings → Pages**.
4. Under **Build and deployment**, select **Deploy from a branch**.
5. Select the `main` branch and `/ (root)`, then save.
6. GitHub will provide the public website URL after deployment completes.

Netlify is another free static-hosting option: drag the extracted project folder into Netlify's manual deploy area.

## Before publishing

- Replace the placeholder release messaging when real Windows/Android builds are ready.
- Add real download URLs to the platform cards when you have release files.
- The Contact section uses `mailto:archonaiassistant5@gmail.com` to open the visitor's email app. It does not send messages through the website or store visitor data.
- The update button currently displays an on-page message only; it does not collect email addresses because no mailing-list service/backend is connected.

## Files

- `index.html` — page content and structure
- `styles.css` — layout, colours, responsive design and effects
- `script.js` — mobile navigation and small interactions
- `assets/archon-mark.svg` — original ARCHON-inspired symbol
