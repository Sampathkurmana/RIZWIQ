import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    host: true,
    open: false,
  },
  optimizeDeps: {
    include: [
      'firebase/app',
      'firebase/database',
      'firebase/firestore',
      'firebase/auth',
    ],
  },
  build: {
    rollupOptions: {
      output: {
        // Split heavy vendors into separate chunks for better caching / smaller initial JS.
        manualChunks(id) {
          if (id.includes('node_modules')) {
            if (id.includes('recharts') || id.includes('d3-') || id.includes('victory')) return 'charts'
            if (id.includes('react-router')) return 'router'
            if (id.includes('react') || id.includes('scheduler')) return 'react'
            if (id.includes('firebase')) return 'firebase'
            return 'vendor'
          }
        },
      },
    },
  },
})
