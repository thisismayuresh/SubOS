/** @type {import('tailwindcss').Config} */
module.exports = {
  content: ['./index.html', './script.js'],
  theme: {
    extend: {
      colors: {
        paper: '#F2EEE4',
        paper2: '#E8E1D3',
        card: '#FBF8F1',
        ink: '#171814',
        muted: '#65645A',
        moss: '#2F4A3C',
        moss2: '#263F33',
        rust: '#D6532B',
        butter: '#EDCE6E',
        sage: '#B9C9B5'
      },
      fontFamily: {
        sans: ['Manrope', 'ui-sans-serif', 'system-ui', 'sans-serif'],
        serif: ['"Instrument Serif"', 'Georgia', 'serif'],
        mono: ['"IBM Plex Mono"', 'ui-monospace', 'monospace']
      },
      boxShadow: {
        hard: '4px 4px 0 0 #171814',
        bright: '5px 5px 0 0 #EDCE6E',
        moss: '12px 12px 0 0 #2F4A3C',
        soft: '0 24px 60px -32px rgba(23, 24, 20, 0.45)'
      }
    }
  },
  plugins: []
};
