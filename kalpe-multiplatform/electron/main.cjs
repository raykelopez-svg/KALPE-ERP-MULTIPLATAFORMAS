const { app, BrowserWindow, Menu, shell, ipcMain, session, Notification, dialog } = require('electron');
const path = require('path');
const http = require('http');
const https = require('https');
const fs = require('fs');
const crypto = require('crypto');

// Prevent Chromium/Electron 34 GPU black-screen freezes on Windows GPUs, laptops & RDP sessions
if (process.platform === 'win32') {
  app.disableHardwareAcceleration();
}
// Ensure system proxies or VPNs on Windows never intercept the local bundle server
app.commandLine.appendSwitch('proxy-bypass-list', '<local>;localhost;127.0.0.1;[::1]');

const DIST_DIR = path.join(__dirname, '..', 'dist');
const APP_ICON_PATH = path.join(__dirname, 'icon.png');
const PREFERRED_PORT = 49173;
let staticServer = null;
let staticServerIpv6 = null;
let staticServerPort = null;
let staticServerUrl = null;
let mainWindow = null;

// Ephemeral in-memory print documents served over localhost so large base64 logos & tables print cleanly on Windows
const printHtmlStore = new Map();

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.mjs': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.ico': 'image/x-icon',
  '.json': 'application/json; charset=utf-8',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
  '.woff2': 'font/woff2',
};

// Self-unregistering stub served to Electron instead of Workbox SW so desktop upgrades NEVER hit stale caches
const ELECTRON_NO_SW_SCRIPT = `
if ('serviceWorker' in navigator) {
  navigator.serviceWorker.getRegistrations().then(function(regs) {
    regs.forEach(function(r) { r.unregister(); });
  }).catch(function() {});
}
`;

const ELECTRON_KILL_SW_SCRIPT = `
self.addEventListener('install', function() { self.skipWaiting(); });
self.addEventListener('activate', function(e) {
  e.waitUntil(
    caches.keys().then(function(keys) {
      return Promise.all(keys.map(function(k) { return caches.delete(k); }));
    }).then(function() {
      return self.registration.unregister();
    }).then(function() {
      return self.clients.matchAll({ type: 'window' });
    }).then(function(clients) {
      clients.forEach(function(c) { c.navigate(c.url); });
    })
  );
});
`;

const ALLOWED_LOCAL_PERMISSIONS = new Set([
  'geolocation',
  'media',
  'mediaKeySystem',
  'notifications',
  'clipboard-read',
  'clipboard-sanitized-write',
  'clipboard-write',
  'fullscreen',
  'storage-access',
  'top-level-storage-access',
]);

function isTrustedLocalOrigin(url) {
  if (!url || typeof url !== 'string') return false;
  return (
    url.startsWith(`http://localhost:${PREFERRED_PORT}`) ||
    url.startsWith('http://localhost:') ||
    url.startsWith('http://127.0.0.1:')
  );
}

/**
 * Serves the compiled Vite bundle from http://localhost:49173 inside Electron.
 * Using a FIXED localhost port guarantees Firebase Auth Google Sign-In sessions
 * (localStorage) and Firestore IndexedDB offline cache survive app restarts.
 */
function listenOnPort(server, port, host) {
  return new Promise((resolve, reject) => {
    const onError = (err) => {
      server.removeListener('listening', onListening);
      reject(err);
    };
    const onListening = () => {
      server.removeListener('error', onError);
      resolve(server.address());
    };
    server.once('error', onError);
    server.once('listening', onListening);
    server.listen(port, host);
  });
}

function handleStaticRequest(req, res) {
  let reqUrl = '/';
  try {
    reqUrl = decodeURIComponent((req.url || '/').split('?')[0]);
  } catch {
    reqUrl = (req.url || '/').split('?')[0];
  }

  // Disable Service Workers inside Electron desktop so upgrades always load fresh bundle files
  if (reqUrl === '/registerSW.js') {
    res.writeHead(200, {
      'Content-Type': 'application/javascript; charset=utf-8',
      'Cache-Control': 'no-store, no-cache, must-revalidate',
    });
    res.end(ELECTRON_NO_SW_SCRIPT);
    return;
  }
  if (reqUrl === '/sw.js') {
    res.writeHead(200, {
      'Content-Type': 'application/javascript; charset=utf-8',
      'Cache-Control': 'no-store, no-cache, must-revalidate',
    });
    res.end(ELECTRON_KILL_SW_SCRIPT);
    return;
  }

  // Serve ephemeral HTML documents for native Windows print/PDF jobs
  if (reqUrl.startsWith('/__kalpe_print/')) {
    const token = reqUrl.slice('/__kalpe_print/'.length);
    const html = printHtmlStore.get(token);
    if (html) {
      res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store' });
      res.end(html);
      return;
    }
    res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
    res.end('Documento de impresión expirado.');
    return;
  }

  const normalizedRel = reqUrl.replace(/^\/+/, '');
  const requestedPath = path.resolve(DIST_DIR, normalizedRel || 'index.html');
  const distRootResolved = path.resolve(DIST_DIR);
  const insideDist =
    requestedPath === distRootResolved || requestedPath.startsWith(distRootResolved + path.sep);

  let targetPath = requestedPath;
  let existsAsFile = false;
  if (insideDist) {
    try {
      existsAsFile = fs.existsSync(requestedPath) && fs.statSync(requestedPath).isFile();
    } catch {
      existsAsFile = false;
    }
  }

  if (!existsAsFile) {
    // NEVER return index.html for missing JS/CSS/image assets (causes MIME error & black screen)
    const reqExt = path.extname(reqUrl).toLowerCase();
    if (reqUrl.startsWith('/assets/') || (reqExt && reqExt !== '.html')) {
      res.writeHead(404, {
        'Content-Type': 'text/plain; charset=utf-8',
        'Cache-Control': 'no-store',
      });
      res.end('Asset no encontrado');
      return;
    }
    targetPath = path.join(DIST_DIR, 'index.html');
  }

  const ext = path.extname(targetPath).toLowerCase();
  fs.readFile(targetPath, (err, data) => {
    if (err) {
      res.writeHead(500, {
        'Content-Type': 'text/plain; charset=utf-8',
        'Cache-Control': 'no-store',
      });
      res.end(`Error cargando archivo local: ${err.message}`);
      return;
    }
    res.writeHead(200, {
      'Content-Type': MIME_TYPES[ext] || 'application/octet-stream',
      'Cache-Control': 'no-store, no-cache, must-revalidate',
    });
    res.end(data);
  });
}

async function startLocalBundleServer() {
  if (staticServer && staticServerUrl) {
    return staticServerUrl;
  }

  const server = http.createServer(handleStaticRequest);
  let address;
  try {
    address = await listenOnPort(server, PREFERRED_PORT, '127.0.0.1');
  } catch (err) {
    if (err && err.code === 'EADDRINUSE') {
      address = await listenOnPort(server, 0, '127.0.0.1');
    } else {
      throw err;
    }
  }

  staticServer = server;
  staticServerPort = address.port;
  staticServerUrl = `http://localhost:${address.port}`;

  // Also bind IPv6 ::1 on the same port (best-effort) so Windows localhost (which prefers ::1) responds instantly
  try {
    const server6 = http.createServer(handleStaticRequest);
    await listenOnPort(server6, address.port, '::1');
    staticServerIpv6 = server6;
  } catch {
    // IPv6 loopback optional; IPv4 127.0.0.1 is already active
  }

  return staticServerUrl;
}

async function clearStaleCachesAndReload() {
  try {
    await session.defaultSession.clearStorageData({
      storages: ['serviceworkers', 'cachestorage'],
    });
    await session.defaultSession.clearCache();
  } catch {
    // Non-fatal
  }
  if (mainWindow && !mainWindow.isDestroyed()) {
    const appUrl = process.env.KALPE_DEV_URL || (await startLocalBundleServer());
    void mainWindow.loadURL(appUrl);
  }
}

function buildAppMenu() {
  const template = [
    {
      label: 'Archivo',
      submenu: [
        {
          label: 'Imprimir / Guardar PDF',
          accelerator: 'CmdOrCtrl+P',
          click: () => mainWindow?.webContents.print({ silent: false, printBackground: true }),
        },
        { type: 'separator' },
        { role: 'quit', label: 'Salir de Kalpe ERP' },
      ],
    },
    {
      label: 'Edición',
      submenu: [
        { role: 'undo', label: 'Deshacer' },
        { role: 'redo', label: 'Rehacer' },
        { type: 'separator' },
        { role: 'cut', label: 'Cortar' },
        { role: 'copy', label: 'Copiar' },
        { role: 'paste', label: 'Pegar' },
        { role: 'selectAll', label: 'Seleccionar todo' },
      ],
    },
    {
      label: 'Ver',
      submenu: [
        { role: 'reload', label: 'Recargar' },
        {
          label: 'Limpiar caché y recargar',
          accelerator: 'CmdOrCtrl+Shift+R',
          click: () => void clearStaleCachesAndReload(),
        },
        { type: 'separator' },
        { role: 'zoomIn', label: 'Acercar' },
        { role: 'zoomOut', label: 'Alejar' },
        { role: 'resetZoom', label: 'Tamaño real' },
        { type: 'separator' },
        { role: 'togglefullscreen', label: 'Pantalla completa' },
        {
          label: 'Diagnóstico (DevTools)',
          accelerator: 'F12',
          click: () => mainWindow?.webContents.toggleDevTools(),
        },
      ],
    },
  ];
  Menu.setApplicationMenu(Menu.buildFromTemplate(template));
}

function focusMainWindow() {
  if (!mainWindow || mainWindow.isDestroyed()) return;
  if (mainWindow.isMinimized()) mainWindow.restore();
  mainWindow.show();
  mainWindow.focus();
}

function buildLoadFailureHtml(reason, retryUrl) {
  const safeReason = String(reason || 'No se pudo cargar la aplicación local.').replace(/[<>&"]/g, '');
  const safeUrl = String(retryUrl || '').replace(/[<>&"]/g, '');
  return `data:text/html;charset=utf-8,${encodeURIComponent(`<!doctype html>
<html lang="es"><head><meta charset="utf-8"><title>Kalpe ERP — Recuperación</title>
<style>
  body { margin:0; font-family: "Segoe UI", system-ui, sans-serif; background:#111318; color:#f4f6fb; display:flex; align-items:center; justify-content:center; height:100vh; }
  .card { max-width:520px; background:#1a1e29; border:1px solid #2e3445; border-radius:16px; padding:28px; text-align:center; }
  h1 { font-size:18px; margin:0 0 8px; }
  p { font-size:13px; color:#9aa4bd; margin:0 0 14px; line-height:1.5; }
  code { display:block; background:#0f121a; color:#f87171; padding:10px; border-radius:10px; font-size:12px; margin-bottom:16px; word-break:break-word; }
  button { background:#2563eb; color:#fff; border:0; border-radius:10px; padding:10px 18px; font-weight:700; cursor:pointer; }
</style></head><body><div class="card">
  <h1>Kalpe ERP encontró un problema al abrir</h1>
  <p>Si actualizaste la aplicación recientemente, pulsa el botón para recargar con caché limpia.</p>
  <code>${safeReason}</code>
  <button onclick="location.href='${safeUrl}'">Reintentar ahora</button>
</div></body></html>`)}`;
}

async function createWindow() {
  const appUrl = process.env.KALPE_DEV_URL || (await startLocalBundleServer());
  const windowIcon = fs.existsSync(APP_ICON_PATH) ? APP_ICON_PATH : undefined;

  if (process.platform === 'darwin' && windowIcon && app.dock) {
    app.dock.setIcon(windowIcon);
  }

  mainWindow = new BrowserWindow({
    width: 1360,
    height: 860,
    minWidth: 960,
    minHeight: 640,
    show: false,
    title: 'Kalpe ERP — Escritorio',
    icon: windowIcon,
    backgroundColor: '#111318',
    autoHideMenuBar: false,
    webPreferences: {
      preload: path.join(__dirname, 'preload.cjs'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });

  const revealTimer = setTimeout(() => {
    if (mainWindow && !mainWindow.isDestroyed() && !mainWindow.isVisible()) {
      mainWindow.show();
    }
  }, 2500);

  mainWindow.once('ready-to-show', () => {
    clearTimeout(revealTimer);
    if (mainWindow && !mainWindow.isDestroyed()) {
      mainWindow.show();
    }
  });

  let triedIpv4Fallback = false;
  mainWindow.webContents.on('did-fail-load', (_event, errorCode, errorDescription, validatedURL, isMainFrame) => {
    if (!isMainFrame || errorCode === -3) return; // -3 = ERR_ABORTED (normal navigation cancel)
    if (!triedIpv4Fallback && staticServerPort && validatedURL.startsWith('http://localhost:')) {
      triedIpv4Fallback = true;
      void mainWindow?.loadURL(`http://127.0.0.1:${staticServerPort}`);
      return;
    }
    const fallbackUrl = staticServerUrl || `http://127.0.0.1:${staticServerPort || PREFERRED_PORT}`;
    void mainWindow?.loadURL(buildLoadFailureHtml(`${errorCode}: ${errorDescription}`, fallbackUrl));
    if (mainWindow && !mainWindow.isDestroyed() && !mainWindow.isVisible()) {
      mainWindow.show();
    }
  });

  mainWindow.webContents.on('render-process-gone', () => {
    if (mainWindow && !mainWindow.isDestroyed()) {
      setTimeout(() => {
        if (mainWindow && !mainWindow.isDestroyed()) {
          void mainWindow.loadURL(appUrl);
        }
      }, 600);
    }
  });

  // Allow Google Auth popups (520x680) and printable blank windows (960x780); route external URLs to OS browser
  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    const isAuthPopup =
      url.startsWith('https://accounts.google.com') ||
      url.includes('firebaseapp.com/__/auth') ||
      url.startsWith('https://apis.google.com');

    if (isAuthPopup) {
      return {
        action: 'allow',
        overrideBrowserWindowOptions: {
          width: 520,
          height: 680,
          icon: windowIcon,
          autoHideMenuBar: true,
          webPreferences: {
            contextIsolation: true,
            nodeIntegration: false,
            sandbox: true,
          },
        },
      };
    }

    if (url.startsWith('about:blank') || isTrustedLocalOrigin(url)) {
      return {
        action: 'allow',
        overrideBrowserWindowOptions: {
          width: 980,
          height: 800,
          icon: windowIcon,
          autoHideMenuBar: true,
          webPreferences: {
            contextIsolation: true,
            nodeIntegration: false,
            sandbox: true,
          },
        },
      };
    }

    if (
      url.startsWith('https://') ||
      url.startsWith('http://') ||
      url.startsWith('mailto:') ||
      url.startsWith('tel:') ||
      url.startsWith('sms:') ||
      url.startsWith('ms-settings:')
    ) {
      void shell.openExternal(url);
    }
    return { action: 'deny' };
  });

  mainWindow.on('closed', () => {
    clearTimeout(revealTimer);
    mainWindow = null;
  });

  try {
    await mainWindow.loadURL(appUrl);
  } catch (err) {
    const msg = err instanceof Error ? err.message : String(err || 'Error de carga');
    void mainWindow.loadURL(buildLoadFailureHtml(msg, appUrl));
    if (!mainWindow.isVisible()) mainWindow.show();
  }
  buildAppMenu();
}

function extractCoordsFromMapsUrl(rawUrl) {
  const text = String(rawUrl || '').trim();
  if (!text) return null;
  const patterns = [
    /!3d(-?\d+(?:\.\d+)?)!4d(-?\d+(?:\.\d+)?)/,
    /@(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)/,
    /[?&](?:q|ll|destination|origin|center)=(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)/,
    /\/search\/(-?\d+(?:\.\d+)?),\+?(-?\d+(?:\.\d+)?)/,
  ];
  for (const re of patterns) {
    const m = text.match(re);
    if (m) {
      const lat = Number(m[1]);
      const lng = Number(m[2]);
      if (Number.isFinite(lat) && Number.isFinite(lng) && lat >= -90 && lat <= 90 && lng >= -180 && lng <= 180) {
        return { lat: Number(lat.toFixed(6)), lng: Number(lng.toFixed(6)) };
      }
    }
  }
  return null;
}

function followUrlRedirects(initialUrl, maxHops = 6) {
  return new Promise((resolve) => {
    let current = String(initialUrl || '').trim();
    let hops = 0;

    const step = (targetUrl) => {
      if (!targetUrl || hops >= maxHops) {
        resolve({ finalUrl: current, bodySnippet: '' });
        return;
      }
      let parsed;
      try {
        parsed = new URL(targetUrl);
      } catch {
        resolve({ finalUrl: current, bodySnippet: '' });
        return;
      }
      if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') {
        resolve({ finalUrl: current, bodySnippet: '' });
        return;
      }
      const mod = parsed.protocol === 'https:' ? https : http;
      const req = mod.request(
        parsed,
        {
          method: 'GET',
          timeout: 7000,
          headers: {
            'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0.0.0 Safari/537.36',
            'Accept-Language': 'es-VE,es;q=0.9',
          },
        },
        (res) => {
          const status = res.statusCode || 0;
          const loc = res.headers.location;
          if (status >= 300 && status < 400 && loc) {
            res.resume();
            hops += 1;
            current = new URL(loc, parsed).toString();
            step(current);
            return;
          }
          let snippet = '';
          res.setEncoding('utf8');
          res.on('data', (chunk) => {
            if (snippet.length < 32768) snippet += chunk;
          });
          res.on('end', () => resolve({ finalUrl: current, bodySnippet: snippet }));
        }
      );
      req.on('timeout', () => {
        req.destroy();
        resolve({ finalUrl: current, bodySnippet: '' });
      });
      req.on('error', () => resolve({ finalUrl: current, bodySnippet: '' }));
      req.end();
    };

    step(current);
  });
}

function fetchJsonNode(urlStr, timeoutMs = 5000) {
  return new Promise((resolve) => {
    try {
      const parsed = new URL(urlStr);
      const mod = parsed.protocol === 'https:' ? https : http;
      const req = mod.get(
        parsed,
        { timeout: timeoutMs, headers: { 'User-Agent': 'KalpeERP-Desktop/1.0' } },
        (res) => {
          if ((res.statusCode || 0) < 200 || (res.statusCode || 0) >= 300) {
            res.resume();
            resolve(null);
            return;
          }
          let raw = '';
          res.setEncoding('utf8');
          res.on('data', (c) => {
            if (raw.length < 16384) raw += c;
          });
          res.on('end', () => {
            try {
              resolve(JSON.parse(raw));
            } catch {
              resolve(null);
            }
          });
        }
      );
      req.on('timeout', () => {
        req.destroy();
        resolve(null);
      });
      req.on('error', () => resolve(null));
    } catch {
      resolve(null);
    }
  });
}

ipcMain.handle('kalpe:openExternal', (_evt, url) => {
  if (
    typeof url === 'string' &&
    (url.startsWith('https://') ||
      url.startsWith('http://') ||
      url.startsWith('mailto:') ||
      url.startsWith('tel:') ||
      url.startsWith('sms:') ||
      url.startsWith('ms-settings:'))
  ) {
    return shell.openExternal(url);
  }
  return undefined;
});

ipcMain.handle('kalpe:resolveMapsLink', async (_evt, rawUrl) => {
  const input = typeof rawUrl === 'string' ? rawUrl.trim() : '';
  if (!input) return { ok: false, finalUrl: '', lat: null, lng: null };
  const direct = extractCoordsFromMapsUrl(input);
  if (direct) {
    return { ok: true, finalUrl: input, lat: direct.lat, lng: direct.lng };
  }
  const { finalUrl, bodySnippet } = await followUrlRedirects(input, 6);
  const fromFinal = extractCoordsFromMapsUrl(finalUrl) || extractCoordsFromMapsUrl(bodySnippet);
  return {
    ok: Boolean(fromFinal || finalUrl),
    finalUrl: finalUrl || input,
    lat: fromFinal ? fromFinal.lat : null,
    lng: fromFinal ? fromFinal.lng : null,
  };
});

ipcMain.handle('kalpe:showNotification', (_evt, payload) => {
  try {
    if (!Notification.isSupported()) return false;
    const title = typeof payload?.title === 'string' && payload.title.trim() ? payload.title.trim() : 'Kalpe ERP';
    const body = typeof payload?.body === 'string' ? payload.body.trim() : '';
    const icon = fs.existsSync(APP_ICON_PATH) ? APP_ICON_PATH : undefined;
    const notif = new Notification({ title, body, icon });
    notif.on('click', () => focusMainWindow());
    notif.show();
    return true;
  } catch {
    return false;
  }
});

ipcMain.handle('kalpe:getApproxLocation', async () => {
  const endpoints = [
    { url: 'https://ipwho.is/', parse: (d) => ({ lat: Number(d.latitude), lng: Number(d.longitude), city: [d.city, d.region, d.country].filter(Boolean).join(', ') }) },
    { url: 'https://ipapi.co/json/', parse: (d) => ({ lat: Number(d.latitude), lng: Number(d.longitude), city: [d.city, d.region, d.country_name].filter(Boolean).join(', ') }) },
  ];
  for (const ep of endpoints) {
    const data = await fetchJsonNode(ep.url, 5000);
    if (!data) continue;
    const p = ep.parse(data);
    if (Number.isFinite(p.lat) && Number.isFinite(p.lng) && (p.lat !== 0 || p.lng !== 0)) {
      return { lat: Number(p.lat.toFixed(6)), lng: Number(p.lng.toFixed(6)), city: p.city || '' };
    }
  }
  return null;
});

ipcMain.handle('kalpe:print', () => {
  if (!mainWindow || mainWindow.isDestroyed()) return false;
  return new Promise((resolve) => {
    mainWindow.webContents.print({ silent: false, printBackground: true }, (success) => {
      resolve(Boolean(success));
    });
  });
});

function sanitizeFileName(name, fallback = 'documento') {
  const clean = String(name || fallback)
    .replace(/[<>:"/\\|?*\x00-\x1f]/g, '_')
    .replace(/\s+/g, '_')
    .slice(0, 120);
  return clean || fallback;
}

ipcMain.handle('kalpe:saveFile', async (_evt, payload) => {
  try {
    const defaultFileName = sanitizeFileName(payload?.defaultFileName, 'archivo.bin');
    const base64Data = typeof payload?.base64Data === 'string' ? payload.base64Data : '';
    const filters = Array.isArray(payload?.filters) ? payload.filters : undefined;
    const downloadsDir = app.getPath('downloads');
    const dialogOpts = {
      title: 'Guardar archivo',
      defaultPath: path.join(downloadsDir, defaultFileName),
      ...(filters && filters.length > 0 ? { filters } : {}),
    };
    const res = mainWindow && !mainWindow.isDestroyed()
      ? await dialog.showSaveDialog(mainWindow, dialogOpts)
      : await dialog.showSaveDialog(dialogOpts);
    if (res.canceled || !res.filePath) {
      return { ok: false, canceled: true };
    }
    const buf = Buffer.from(base64Data, 'base64');
    fs.writeFileSync(res.filePath, buf);
    return { ok: true, canceled: false, filePath: res.filePath };
  } catch (err) {
    return { ok: false, canceled: false, reason: err instanceof Error ? err.message : 'Error guardando archivo' };
  }
});

ipcMain.handle('kalpe:savePdf', async (_evt, payload) => {
  const html = typeof payload?.html === 'string' ? payload.html : '';
  const defaultFileName = sanitizeFileName(payload?.defaultFileName, 'documento.pdf');
  const ensurePdf = defaultFileName.toLowerCase().endsWith('.pdf') ? defaultFileName : `${defaultFileName}.pdf`;
  if (!html) return { ok: false, canceled: false, reason: 'Documento HTML vacío' };

  const downloadsDir = app.getPath('downloads');
  const dialogOpts = {
    title: 'Guardar como PDF',
    defaultPath: path.join(downloadsDir, ensurePdf),
    filters: [{ name: 'Documento PDF', extensions: ['pdf'] }],
  };
  const saveRes = mainWindow && !mainWindow.isDestroyed()
    ? await dialog.showSaveDialog(mainWindow, dialogOpts)
    : await dialog.showSaveDialog(dialogOpts);
  if (saveRes.canceled || !saveRes.filePath) {
    return { ok: false, canceled: true };
  }

  const baseUrl = await startLocalBundleServer();
  const token = crypto.randomBytes(12).toString('hex');
  printHtmlStore.set(token, html);

  const windowIcon = fs.existsSync(APP_ICON_PATH) ? APP_ICON_PATH : undefined;
  const isLandscape = Boolean(payload?.landscape) || /@page\s*\{[^}]*size\s*:\s*landscape/i.test(html);
  const pdfWin = new BrowserWindow({
    show: false,
    width: isLandscape ? 1180 : 920,
    height: 820,
    icon: windowIcon,
    webPreferences: {
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });

  return new Promise((resolve) => {
    let settled = false;
    const finish = (result) => {
      if (settled) return;
      settled = true;
      printHtmlStore.delete(token);
      if (!pdfWin.isDestroyed()) pdfWin.destroy();
      resolve(result);
    };

    const timeout = setTimeout(() => {
      finish({ ok: false, canceled: false, reason: 'Tiempo agotado generando el PDF.' });
    }, 30000);

    pdfWin.webContents.once('did-fail-load', (_e, _code, desc) => {
      clearTimeout(timeout);
      finish({ ok: false, canceled: false, reason: desc || 'Error cargando contenido PDF.' });
    });

    pdfWin.webContents.once('did-finish-load', () => {
      setTimeout(async () => {
        if (pdfWin.isDestroyed()) return;
        try {
          const pdfBuffer = await pdfWin.webContents.printToPDF({
            printBackground: true,
            landscape: isLandscape,
            pageSize: 'Letter',
            margins: { top: 0.35, bottom: 0.35, left: 0.35, right: 0.35 },
          });
          fs.writeFileSync(saveRes.filePath, pdfBuffer);
          clearTimeout(timeout);
          finish({ ok: true, canceled: false, filePath: saveRes.filePath });
        } catch (err) {
          clearTimeout(timeout);
          finish({ ok: false, canceled: false, reason: err instanceof Error ? err.message : 'Error generando PDF' });
        }
      }, 90);
    });

    void pdfWin.loadURL(`${baseUrl}/__kalpe_print/${token}`).catch((err) => {
      clearTimeout(timeout);
      finish({ ok: false, canceled: false, reason: err instanceof Error ? err.message : 'Error cargando HTML' });
    });
  });
});

ipcMain.handle('kalpe:printHtml', async (_evt, payload) => {
  const html = typeof payload?.html === 'string' ? payload.html : '';
  const title = typeof payload?.title === 'string' ? payload.title : 'Kalpe ERP — Documento';
  if (!html) return { ok: false, reason: 'HTML vacío' };

  const baseUrl = await startLocalBundleServer();
  const token = crypto.randomBytes(12).toString('hex');
  printHtmlStore.set(token, html);

  const windowIcon = fs.existsSync(APP_ICON_PATH) ? APP_ICON_PATH : undefined;
  const printWin = new BrowserWindow({
    show: false,
    width: 980,
    height: 820,
    title,
    icon: windowIcon,
    webPreferences: {
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });

  return new Promise((resolve) => {
    let settled = false;
    const finish = (result) => {
      if (settled) return;
      settled = true;
      printHtmlStore.delete(token);
      if (!printWin.isDestroyed()) {
        printWin.destroy();
      }
      resolve(result);
    };

    const timeout = setTimeout(() => {
      finish({ ok: false, reason: 'Tiempo de espera agotado preparando el documento.' });
    }, 30000);

    printWin.webContents.once('did-fail-load', (_e, _code, desc) => {
      clearTimeout(timeout);
      finish({ ok: false, reason: desc || 'No se pudo cargar la vista previa de impresión.' });
    });

    printWin.webContents.once('did-finish-load', () => {
      setTimeout(() => {
        if (printWin.isDestroyed()) return;
        printWin.webContents.print({ silent: false, printBackground: true }, (success, failureReason) => {
          clearTimeout(timeout);
          finish({ ok: Boolean(success), reason: failureReason || '' });
        });
      }, 90);
    });

    void printWin.loadURL(`${baseUrl}/__kalpe_print/${token}`).catch((err) => {
      clearTimeout(timeout);
      finish({ ok: false, reason: err instanceof Error ? err.message : 'Error cargando documento' });
    });
  });
});

function closeStaticServers() {
  if (staticServer) {
    try { staticServer.close(); } catch {}
    staticServer = null;
  }
  if (staticServerIpv6) {
    try { staticServerIpv6.close(); } catch {}
    staticServerIpv6 = null;
  }
  staticServerPort = null;
  staticServerUrl = null;
}

// Single-instance lock: prevent multiple desktop windows fighting over localhost port and Firestore offline cache
const gotSingleInstanceLock = app.requestSingleInstanceLock();
if (!gotSingleInstanceLock) {
  app.quit();
} else {
  app.on('second-instance', () => {
    if (mainWindow && !mainWindow.isDestroyed()) {
      focusMainWindow();
    } else {
      void createWindow();
    }
  });

  app.whenReady().then(async () => {
    // Purge stale Workbox service workers & HTTP caches from previous versions (keeps localStorage + IndexedDB login)
    try {
      await session.defaultSession.clearStorageData({
        storages: ['serviceworkers', 'cachestorage'],
      });
      await session.defaultSession.clearCache();
    } catch {
      // Non-fatal
    }

    session.defaultSession.setPermissionCheckHandler((webContents, permission, requestingOrigin) => {
      const originUrl = requestingOrigin || webContents?.getURL() || '';
      if (isTrustedLocalOrigin(originUrl) && ALLOWED_LOCAL_PERMISSIONS.has(permission)) {
        return true;
      }
      if (permission === 'storage-access' || permission === 'top-level-storage-access') {
        return true;
      }
      return false;
    });

    session.defaultSession.setPermissionRequestHandler((webContents, permission, callback, details) => {
      const originUrl = (details && details.requestingUrl) || webContents?.getURL() || '';
      if (isTrustedLocalOrigin(originUrl) && ALLOWED_LOCAL_PERMISSIONS.has(permission)) {
        callback(true);
        return;
      }
      callback(false);
    });

    await createWindow();
    app.on('activate', () => {
      if (BrowserWindow.getAllWindows().length === 0) {
        void createWindow();
      } else {
        focusMainWindow();
      }
    });
  });
}

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') {
    closeStaticServers();
    app.quit();
  }
});

app.on('before-quit', () => {
  printHtmlStore.clear();
  closeStaticServers();
});
