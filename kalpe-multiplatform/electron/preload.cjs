const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('kalpeDesktop', {
  platform: process.platform,
  openExternal: (url) => ipcRenderer.invoke('kalpe:openExternal', url),
  print: () => ipcRenderer.invoke('kalpe:print'),
  printHtml: (title, html) => ipcRenderer.invoke('kalpe:printHtml', { title, html }),
  saveFile: (payload) => ipcRenderer.invoke('kalpe:saveFile', payload),
  savePdf: (payload) => ipcRenderer.invoke('kalpe:savePdf', payload),
  resolveMapsLink: (url) => ipcRenderer.invoke('kalpe:resolveMapsLink', url),
  showNotification: (title, body) => ipcRenderer.invoke('kalpe:showNotification', { title, body }),
  getApproxLocation: () => ipcRenderer.invoke('kalpe:getApproxLocation'),
});
