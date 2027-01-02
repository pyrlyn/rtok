import { defineConfig } from 'vitest/config';

export default defineConfig({
  test: {
    include: ['test/*.test.mjs'],
    testTimeout: 30_000,
    coverage: {
      provider: "v8",
      include: ["src/**/*.{js,mjs}"],
      reporter: ["text", "lcov"],
    },
  },
});
