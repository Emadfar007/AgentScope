import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', 'AGENTSCOPE_');
  return {
    plugins: [react()],
    server: {
      port: 5173,
      strictPort: true,
      proxy: {
        '/api': { target: env.AGENTSCOPE_API_URL || 'http://127.0.0.1:8080', changeOrigin: true },
      },
    },
    build: { chunkSizeWarningLimit: 750 },
  };
});
