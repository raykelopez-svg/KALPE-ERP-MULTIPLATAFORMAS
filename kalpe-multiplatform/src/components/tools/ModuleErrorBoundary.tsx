import React from 'react';
import { AlertTriangle, RefreshCw } from 'lucide-react';

interface State {
  hasError: boolean;
  errorMessage: string;
}

interface Props {
  moduleName?: string;
  children: React.ReactNode;
}

export class ModuleErrorBoundary extends React.Component<Props, State> {
  state: State = { hasError: false, errorMessage: '' };

  static getDerivedStateFromError(error: Error): State {
    return {
      hasError: true,
      errorMessage: error?.message || 'Error inesperado renderizando el módulo.',
    };
  }

  componentDidCatch(error: Error) {
    console.error('[Kalpe ModuleErrorBoundary]', this.props.moduleName, error);
  }

  render() {
    if (this.state.hasError) {
      return (
        <div className="mx-auto my-8 max-w-xl rounded-2xl border border-kalpe-crimson/35 bg-kalpe-surface p-6 text-center shadow-lg">
          <div className="mx-auto mb-3 flex h-12 w-12 items-center justify-center rounded-2xl bg-kalpe-crimson-soft text-kalpe-crimson">
            <AlertTriangle className="h-6 w-6" />
          </div>
          <h3 className="text-base font-extrabold text-kalpe-ink">
            Se protegió el módulo {this.props.moduleName || 'actual'}
          </h3>
          <p className="mt-1.5 text-xs text-kalpe-inkMuted">
            Ocurrió un imprevisto visual al procesar los datos. Tus registros en la nube están seguros.
          </p>
          <div className="mt-3 rounded-xl bg-kalpe-surfaceAlt p-2.5 font-mono text-[11px] text-kalpe-crimson">
            {this.state.errorMessage}
          </div>
          <button
            type="button"
            onClick={() => this.setState({ hasError: false, errorMessage: '' })}
            className="mt-4 inline-flex items-center gap-2 rounded-xl bg-kalpe-primary px-4 py-2 text-xs font-bold text-kalpe-primaryInk"
          >
            <RefreshCw className="h-3.5 w-3.5" /> Reintentar cargar módulo
          </button>
        </div>
      );
    }
    return this.props.children;
  }
}
