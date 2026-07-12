/** @type {import('tailwindcss').Config} */
export default {
  darkMode: 'class',
  content: ['./index.html', './src/**/*.{js,jsx}'],
  theme: {
    extend: {
      colors: {
        // Primary brand color — Electric Cyan accent
        brand: {
          50: 'var(--brand-50, #E6FCFF)',
          100: 'var(--brand-100, #B3F7FF)',
          200: 'var(--brand-200, #80F1FF)',
          300: 'var(--brand-300, #4DEBFF)',
          400: 'var(--brand-400, #1AE6FF)',
          500: 'var(--accent-primary, #00E5FF)', // Primary Accent
          600: 'var(--accent-primary-dark, #3B82F6)', // Secondary/Hover Accent
          700: 'var(--brand-700, #2563EB)',
          800: 'var(--brand-800, #1D4ED8)',
          900: 'var(--brand-900, #1E40AF)',
          950: 'var(--brand-950, #0F172A)',
        },
        // Sidebar / deep surface color
        ink: {
          50: '#F8FAFC',  // Primary Text
          100: '#0B1220', // Secondary Background
          200: '#E2E8F0',
          300: '#CBD5E1',
          400: '#94A3B8', // Secondary Text
          500: '#64748B', // Muted Text
          600: '#475569',
          700: '#070D18', // Sidebar
          800: '#1E293B', // Border
          900: '#111827', // Card surface
          950: '#05070D', // Main Background
        },
      },
      fontFamily: {
        sans: ['Inter', 'ui-sans-serif', 'system-ui', 'sans-serif'],
      },
      boxShadow: {
        soft: '0 10px 40px rgba(0,0,0,0.45)',
        card: '0 10px 40px rgba(0,0,0,0.45)',
      },
      keyframes: {
        'fade-in': {
          '0%': { opacity: '0', transform: 'translateY(6px)' },
          '100%': { opacity: '1', transform: 'translateY(0)' },
        },
        'scale-in': {
          '0%': { opacity: '0', transform: 'scale(0.96)' },
          '100%': { opacity: '1', transform: 'scale(1)' },
        },
        'ping-slow': {
          '75%, 100%': { transform: 'scale(2.2)', opacity: '0' },
        },
        shimmer: {
          '100%': { transform: 'translateX(100%)' },
        },
      },
      animation: {
        'fade-in': 'fade-in 0.3s ease-out',
        'scale-in': 'scale-in 0.18s ease-out',
        'ping-slow': 'ping-slow 2s cubic-bezier(0,0,0.2,1) infinite',
        shimmer: 'shimmer 1.6s infinite',
      },
    },
  },
  plugins: [],
}
