/** @type {import('tailwindcss').Config} */
module.exports = {
  darkMode: 'class',
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      fontFamily: {
        sans: ['"Plus Jakarta Sans"', 'system-ui', '-apple-system', 'sans-serif'],
        mono: ['"JetBrains Mono"', 'ui-monospace', 'SFMono-Regular', 'monospace'],
      },
      colors: {
        kalpe: {
          bg: 'var(--kalpe-bg)',
          surface: 'var(--kalpe-surface)',
          surfaceAlt: 'var(--kalpe-surface-alt)',
          border: 'var(--kalpe-border)',
          ink: 'var(--kalpe-ink)',
          inkMuted: 'var(--kalpe-ink-muted)',
          primary: 'var(--kalpe-primary)',
          primaryInk: 'var(--kalpe-primary-ink)',
          primarySoft: 'var(--kalpe-primary-soft)',
          'primary-soft': 'var(--kalpe-primary-soft)',
          secondary: 'var(--kalpe-secondary)',
          amber: 'var(--kalpe-amber)',
          amberSoft: 'var(--kalpe-amber-soft)',
          'amber-soft': 'var(--kalpe-amber-soft)',
          emerald: 'var(--kalpe-emerald)',
          emeraldSoft: 'var(--kalpe-emerald-soft)',
          'emerald-soft': 'var(--kalpe-emerald-soft)',
          crimson: 'var(--kalpe-crimson)',
          crimsonSoft: 'var(--kalpe-crimson-soft)',
          'crimson-soft': 'var(--kalpe-crimson-soft)',
          navy: 'var(--kalpe-navy)',
          teal: 'var(--kalpe-teal)',
          tealSoft: 'var(--kalpe-teal-soft)',
          'teal-soft': 'var(--kalpe-teal-soft)',
        },
      },
    },
  },
  plugins: [],
};
