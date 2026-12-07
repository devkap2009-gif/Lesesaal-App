// Stellt der Lumen-Seite dieselbe Brücke bereit wie die Android-App –
// aber nur das Laden von Spotify-Covern und nur auf claude.ai-Seiten.
const { contextBridge, ipcRenderer } = require('electron');
const h = location.hostname;
const allowed = h === 'claude.ai' || h.endsWith('.claude.ai') || h.endsWith('claudeusercontent.com');
if (allowed) {
  try {
    contextBridge.exposeInMainWorld('LesesaalAndroid', {
      fetchImage: u => ipcRenderer.sendSync('fetch-image', String(u || '')),
      voiceCaps: () => '{"listen":false,"speak":false}',
      openLogin: () => ipcRenderer.send('open-login'),
      reload: () => ipcRenderer.send('hard-reload'),
      desktop: true
    });
  } catch (e) { /* Seite ohne Brücke */ }
}
