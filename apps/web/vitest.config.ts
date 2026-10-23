import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  test: {
    environment: 'jsdom',
    include: ['tests/client/**/*.{test,spec}.{ts,tsx}'],
    maxWorkers: 2,
    restoreMocks: true,
    clearMocks: true,
    testTimeout: 10_000,
  },
});
