// Lumen für Windows – öffnet die App von claude.ai in einem eigenen Fenster
// und lädt Spotify-Cover (die claude.ai im Browser blockiert).
const { app, BrowserWindow, ipcMain, net, shell, Menu, clipboard, session, dialog } = require('electron');
const path = require('path');
const fs = require('fs');
const FULLSCREEN_JS = fs.readFileSync(path.join(__dirname, 'fullscreen.js'), 'utf8');
let inLogin = false;

const START = 'https://claude.ai/artifact/VbXGUpKKowM9LNwWgq1nKC';
const COVER_HOSTS = h => h === 'i.scdn.co' || h.endsWith('.scdn.co') || h.endsWith('.spotifycdn.com');
const INTERNAL = u => { try { const h = new URL(u).hostname; return h === 'claude.ai' || h.endsWith('.claude.ai') || h.endsWith('claudeusercontent.com') || h.endsWith('.anthropic.com'); } catch { return false; } };

let win;
const cache = new Map();

async function fetchCover(u) {
  let url; try { url = new URL(u); } catch { return ''; }
  if (url.protocol !== 'https:' || !COVER_HOSTS(url.hostname)) return '';
  if (cache.has(u)) return cache.get(u);
  try {
    const r = await net.fetch(u);
    if (!r.ok) return '';
    const type = (r.headers.get('content-type') || 'image/jpeg').split(';')[0];
    if (!type.startsWith('image/')) return '';
    const buf = Buffer.from(await r.arrayBuffer());
    if (buf.length > 1500000) return '';
    const data = `data:${type};base64,${buf.toString('base64')}`;
    cache.set(u, data); if (cache.size > 40) cache.delete(cache.keys().next().value);
    return data;
  } catch { return ''; }
}
// synchroner Aufruf aus der Seite (wie in der Android-App)
ipcMain.on('hard-reload', () => { if (win) session.defaultSession.clearCache().then(() => win.loadURL(START)); });
ipcMain.on('open-login', () => { inLogin = true; if (win) win.loadURL('https://claude.ai/login'); });
ipcMain.on('fetch-image', (e, u) => { fetchCover(String(u || '')).then(d => { e.returnValue = d; }).catch(() => { e.returnValue = ''; }); });

function pasteLogin() {
  const t = (clipboard.readText() || '').trim();
  if (/^https:\/\/([a-z0-9-]+\.)*claude\.ai\//i.test(t)) { win.loadURL(t); return; }
  dialog.showMessageBox(win, { type: 'info', title: 'Anmelden', message: 'Kopiere zuerst den Anmelde-Link aus der E-Mail von Claude (Rechtsklick auf den Link → Link-Adresse kopieren) und wähle dann noch einmal „Login-Link einfügen“.' });
}

function createWindow() {
  win = new BrowserWindow({
    width: 1440, height: 920, minWidth: 900, minHeight: 600,
    backgroundColor: '#000000', title: 'Lumen', autoHideMenuBar: true,
    icon: path.join(__dirname, 'icon.png'),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, nodeIntegrationInSubFrames: true, sandbox: false, spellcheck: true }
  });
  win.loadURL(START);
  const inject = () => { const u = win.webContents.getURL(); if (INTERNAL(u)) win.webContents.executeJavaScript(FULLSCREEN_JS).catch(() => {}); };
  const afterNav = (url) => {
    const login = /claude\.ai\/(login|magic-link|onboarding)/.test(url);
    if (login) inLogin = true;
    else if (inLogin && /claude\.ai/.test(url) && !/\/artifact\//.test(url)) { inLogin = false; win.loadURL(START); return; }
    inject();
  };
  win.webContents.on('did-finish-load', () => afterNav(win.webContents.getURL()));
  win.webContents.on('did-navigate-in-page', (e, url, isMain) => { if (isMain) afterNav(url); });
  win.on('page-title-updated', e => { e.preventDefault(); win.setTitle('Lumen'); });
  // fremde Links im Standardbrowser, claude.ai-Fenster (z. B. Anmeldung) in der App
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (INTERNAL(url)) return { action: 'allow', overrideBrowserWindowOptions: { backgroundColor: '#000000', autoHideMenuBar: true } };
    shell.openExternal(url); return { action: 'deny' };
  });
  win.webContents.on('will-navigate', (e, url) => { if (!INTERNAL(url) && !/accounts\.google\.com|appleid\.apple\.com/.test(url)) { e.preventDefault(); shell.openExternal(url); } });
  Menu.setApplicationMenu(Menu.buildFromTemplate([
    { label: 'Lumen', submenu: [
      { label: 'Startseite', accelerator: 'Alt+Home', click: () => win.loadURL(START) },
      { label: 'Login-Link einfügen', accelerator: 'Ctrl+Shift+L', click: pasteLogin },
      { label: 'Bei Claude anmelden', click: () => { inLogin = true; win.loadURL('https://claude.ai/login'); } },
      { label: 'claude.ai-Leiste zeigen/verstecken', accelerator: 'Ctrl+Shift+B', click: () => win.webContents.executeJavaScript('window.__lumenOff=!window.__lumenOff').catch(() => {}) },
      { type: 'separator' },
      { label: 'Neu laden (Update holen)', accelerator: 'Ctrl+R', click: () => session.defaultSession.clearCache().then(() => win.loadURL(START)) }, { role: 'togglefullscreen', label: 'Vollbild' },
      { role: 'zoomIn', label: 'Größer' }, { role: 'zoomOut', label: 'Kleiner' }, { role: 'resetZoom', label: 'Normale Größe' },
      { type: 'separator' }, { role: 'quit', label: 'Beenden' }
    ]},
    { label: 'Bearbeiten', submenu: [{ role: 'undo', label: 'Rückgängig' }, { role: 'redo', label: 'Wiederholen' }, { type: 'separator' }, { role: 'cut', label: 'Ausschneiden' }, { role: 'copy', label: 'Kopieren' }, { role: 'paste', label: 'Einfügen' }, { role: 'selectAll', label: 'Alles auswählen' }] },
    { label: 'Hilfe', submenu: [{ label: 'Entwicklertools', accelerator: 'Ctrl+Shift+I', click: () => win.webContents.toggleDevTools() }] }
  ]));
}

app.whenReady().then(() => {
  // Mikrofon (Diktieren/Sprechen) nur für claude.ai erlauben
  session.defaultSession.setPermissionRequestHandler((wc, perm, cb, details) => {
    const ok = ['media', 'clipboard-sanitized-write', 'fullscreen', 'notifications'].includes(perm) && INTERNAL(details.requestingUrl || wc.getURL());
    cb(ok);
  });
  session.defaultSession.clearCache().finally(createWindow);
});
app.on('window-all-closed', () => app.quit());
const lock = app.requestSingleInstanceLock();
if (!lock) app.quit(); else app.on('second-instance', () => { if (win) { if (win.isMinimized()) win.restore(); win.focus(); } });
