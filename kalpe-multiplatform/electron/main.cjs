const { app, BrowserWindow, Menu, shell, ipcMain, session, Notification } = require('electron');
const path = require('path');
const http = require('http');
const https = require('https');
const fs = require('fs');
const crypto = require('crypto');

const DIST_DIR = path.join(__dirname, '..', 'dist');
const APP_ICON_PATH = path.join(__dirname, 'icon.png');
const PREFERRED_PORT = 49173;
let staticServer = null;
let staticServerUrl = null;
let mainWindow = null;

// Ephemeral in-memory print documents served over localhost so large base64 logos & tables print cleanly on Windows
const printHtmlStore = new Map();

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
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

const ALLOWED_LOCAL_PERMISSIONS = new Set([
  'geolocation',
  'media',
  'mediaKeySystem',
  'notifications',
  'clipboard-read',
  'clipboard-sanitized-write',
  'fullscreen',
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
function listenOnPort(server, port) {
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
    server.listen(port, '127.0.0.1');
  });
}

async function startLocalBundleServer() {
  if (staticServer && staticServerUrl) {
    return staticServerUrl;
  }

  const server = http.createServer((req, res) => {
    const reqUrl = (req.url || '/').split('?')[0];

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

    let targetPath = path.join(DIST_DIR, reqUrl === '/' ? 'index.html' : reqUrl);
    if (!targetPath.startsWith(DIST_DIR) || !fs.existsSync(targetPath) || fs.statSync(targetPath).isDirectory()) {
      targetPath = path.join(DIST_DIR, 'index.html');
    }
    const ext = path.extname(targetPath).toLowerCase();
    res.writeHead(200, { 'Content-Type': MIME_TYPES[ext] || 'application/octet-stream' });
    fs.createReadStream(targetPath).pipe(res);
  });

  let address;
  try {
    address = await listenOnPort(server, PREFERRED_PORT);
  } catch (err) {
    if (err && err.code === 'EADDRINUSE') {
      address = await listenOnPort(server, 0);
    } else {
      throw err;
    }
  }

  staticServer = server;
  staticServerUrl = `http://localhost:${address.port}`;
  return staticServerUrl;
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
        { role: 'zoomIn', label: 'Acercar' },
        { role: 'zoomOut', label: 'Alejar' },
        { role: 'resetZoom', label: 'Tamaño real' },
        { type: 'separator' },
        { role: 'togglefullscreen', label: 'Pantalla completa' },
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
    mainWindow = null;
  });

  await mainWindow.loadURL(appUrl);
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
      }, 250);
    });

    void printWin.loadURL(`${baseUrl}/__kalpe_print/${token}`).catch((err) => {
      clearTimeout(timeout);
      finish({ ok: false, reason: err instanceof Error ? err.message : 'Error cargando documento' });
    });
  });
});

// Single-instance lock: prevent multiple desktop windows fighting over localhost port and Firestore offline cache
const gotSingleInstanceLock = app.requestSingleInstanceLock();
if (!gotSingleInstanceLock) {
  app.quit();
} else {
  app.on('second-instance', () => {
    if (mainWindow) {
      focusMainWindow();
    } else {
      void createWindow();
    }
  });

  app.whenReady().then(() => {
    session.defaultSession.setPermissionCheckHandler((webContents, permission, requestingOrigin) => {
      const originUrl = requestingOrigin || webContents?.getURL() || '';
      if (isTrustedLocalOrigin(originUrl) && ALLOWED_LOCAL_PERMISSIONS.has(permission)) {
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

    void createWindow();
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
    if (staticServer) {
      staticServer.close();
      staticServer = null;
      staticServerUrl = null;
    }
    app.quit();
  }
});

app.on('before-quit', () => {
  printHtmlStore.clear();
  if (staticServer) {
    staticServer.close();
    staticServer = null;
    staticServerUrl = null;
  }
});
