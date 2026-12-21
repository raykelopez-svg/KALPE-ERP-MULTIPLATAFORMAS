const { app, BrowserWindow, Menu, shell, ipcMain, session } = require('electron');
const path = require('path');
const http = require('http');
const fs = require('fs');

const DIST_DIR = path.join(__dirname, '..', 'dist');
const APP_ICON_PATH = path.join(__dirname, 'icon.png');
const PREFERRED_PORT = 49173;
let staticServer = null;
let staticServerUrl = null;
let mainWindow = null;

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
          click: () => mainWindow?.webContents.print(),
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

  // Allow Google Auth popups inside a controlled window while opening external Maps/docs links in OS browser
  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (
      url.startsWith('https://accounts.google.com') ||
      url.includes('firebaseapp.com/__/auth') ||
      url.startsWith('about:blank')
    ) {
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
    shell.openExternal(url);
    return { action: 'deny' };
  });

  mainWindow.on('closed', () => {
    mainWindow = null;
  });

  await mainWindow.loadURL(appUrl);
  buildAppMenu();
}

ipcMain.handle('kalpe:openExternal', (_evt, url) => {
  if (typeof url === 'string' && (url.startsWith('https://') || url.startsWith('http://'))) {
    return shell.openExternal(url);
  }
  return undefined;
});

ipcMain.handle('kalpe:print', () => {
  mainWindow?.webContents.print();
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
    session.defaultSession.setPermissionRequestHandler((webContents, permission, callback) => {
      const originUrl = webContents?.getURL() || '';
      const isLocalOrigin = originUrl.startsWith(`http://localhost:${PREFERRED_PORT}`) || originUrl.startsWith('http://localhost:');
      if (isLocalOrigin && (permission === 'geolocation' || permission === 'media' || permission === 'notifications')) {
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
  if (staticServer) {
    staticServer.close();
    staticServer = null;
    staticServerUrl = null;
  }
});
