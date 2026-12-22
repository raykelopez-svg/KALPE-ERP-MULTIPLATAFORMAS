const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('kalpeDesktop', {
  platform: process.platform,
  openExternal: (url) => ipcRenderer.invoke('kalpe:openExternal', url),
  print: () => ipcRenderer.invoke('kalpe:print'),
  printHtml: (title, html) => ipcRenderer.invoke('kalpe:printHtml', { title, html }),
});
