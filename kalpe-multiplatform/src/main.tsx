import React from 'react';
import ReactDOM from 'react-dom/client';
import { App } from './App';
import './styles/theme.css';

// Inside Electron Desktop, proactively unregister any stale PWA Service Workers so updates never freeze on old assets
if (typeof window !== 'undefined' && window.kalpeDesktop && 'serviceWorker' in navigator) {
  navigator.serviceWorker
    .getRegistrations()
    .then((regs) => {
      regs.forEach((r) => {
        void r.unregister();
      });
    })
    .catch(() => {});
}

interface RootErrorState {
  hasError: boolean;
  message: string;
}

class GlobalErrorBoundary extends React.Component<{ children: React.ReactNode }, RootErrorState> {
  state: RootErrorState = { hasError: false, message: '' };

  static getDerivedStateFromError(error: unknown): RootErrorState {
    return {
      hasError: true,
      message: error instanceof Error ? error.message : String(error || 'Error inesperado al iniciar Kalpe ERP.'),
    };
  }

  componentDidCatch(error: unknown) {
    console.error('[Kalpe GlobalErrorBoundary]', error);
  }

  handleResetAndReload = () => {
    try {
      localStorage.removeItem('kalpe_selected_ws');
      localStorage.removeItem('kalpe_firebase_web_config_v1');
    } catch {
      // ignore
    }
    window.location.reload();
  };

  render() {
    if (this.state.hasError) {
      return (
        <div
          style={{
            minHeight: '100vh',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            backgroundColor: '#111318',
            color: '#f4f6fb',
            padding: '24px',
            fontFamily: 'system-ui, -apple-system, Segoe UI, sans-serif',
          }}
        >
          <div
            style={{
              maxWidth: '520px',
              width: '100%',
              backgroundColor: '#1a1e29',
              border: '1px solid #2e3445',
              borderRadius: '16px',
              padding: '24px',
              textAlign: 'center',
            }}
          >
            <h2 style={{ margin: '0 0 8px', fontSize: '18px', fontWeight: 800 }}>
              Kalpe ERP se protegió ante un error visual
            </h2>
            <p style={{ margin: '0 0 14px', fontSize: '13px', color: '#9aa4bd', lineHeight: 1.5 }}>
              Tus datos en la nube están seguros. Puedes reintentar o volver al selector de proyectos.
            </p>
            <div
              style={{
                backgroundColor: '#0f121a',
                color: '#f87171',
                padding: '10px 12px',
                borderRadius: '10px',
                fontSize: '12px',
                fontFamily: 'monospace',
                wordBreak: 'break-word',
                marginBottom: '16px',
              }}
            >
              {this.state.message}
            </div>
            <div style={{ display: 'flex', gap: '10px', justifyContent: 'center', flexWrap: 'wrap' }}>
              <button
                type="button"
                onClick={() => window.location.reload()}
                style={{
                  backgroundColor: '#2563eb',
                  color: '#ffffff',
                  border: 0,
                  borderRadius: '10px',
                  padding: '10px 16px',
                  fontSize: '13px',
                  fontWeight: 700,
                  cursor: 'pointer',
                }}
              >
                Recargar aplicación
              </button>
              <button
                type="button"
                onClick={this.handleResetAndReload}
                style={{
                  backgroundColor: '#2a3040',
                  color: '#f4f6fb',
                  border: '1px solid #3c455c',
                  borderRadius: '10px',
                  padding: '10px 16px',
                  fontSize: '13px',
                  fontWeight: 600,
                  cursor: 'pointer',
                }}
              >
                Volver a proyectos
              </button>
            </div>
          </div>
        </div>
      );
    }
    return this.props.children;
  }
}

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <GlobalErrorBoundary>
      <App />
    </GlobalErrorBoundary>
  </React.StrictMode>
);
