import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'
import { loadEnv } from 'vite'

export default defineConfig(({ mode }) => {
  const backendTarget = loadEnv(mode, '.', 'VITE_').VITE_BACKEND_TARGET || 'http://localhost:8080'
  return {
    plugins: [react()],
    server: {
      // The admin portal reads provider type files kept beside the other shared config.
      fs: { allow: ['.', '../config/providers'] },
      proxy: {
        '/api': backendTarget,
        '/mock': backendTarget,
      },
    },
    test: {
      environment: 'jsdom',
      setupFiles: './src/test-setup.ts',
    },
  }
})
