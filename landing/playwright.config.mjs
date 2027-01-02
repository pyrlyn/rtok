import { defineLandingConfig } from '@pyrlyn/landing-kit/playwright';

export default defineLandingConfig({
  artifactDir: 'dist',
  testDir: 'test/e2e',
  port: 4319,
  rendererId: 'pw-1.66.1-noble-amd64-6e4815b5',
  // This landing already checks its own five-width/two-theme matrix.
  functionalMode: 'single',
});
