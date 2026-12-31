import {mountContextField} from './context-field.mjs';

const root = document.documentElement;
const theme = document.querySelector('#theme');
const applyTheme = value => {
  if (value === 'light' || value === 'dark') root.dataset.theme = value;
  else delete root.dataset.theme;
  theme.value = root.dataset.theme || 'system';
  document.dispatchEvent(new Event('rtok-theme-change'));
};
try { applyTheme(localStorage.getItem('rtok-site-theme')); } catch { applyTheme(null); }
theme.closest('label').hidden = false;
theme.addEventListener('change',() => {
  applyTheme(theme.value);
  try { localStorage.setItem('rtok-site-theme',theme.value); } catch {}
});

const field = document.querySelector('[data-context-field]');
mountContextField(field, document.querySelector('#motion'));

const status = document.querySelector('#copy-status');
for (const button of document.querySelectorAll('[data-copy]')) {
  const code = document.getElementById(button.dataset.copy);
  if (!code) continue;
  button.hidden = false;
  button.addEventListener('click', async () => {
    try {
      await navigator.clipboard.writeText(code.textContent);
      status.textContent = 'Commands copied.';
    } catch {
      const selection = window.getSelection();
      if (selection) {
        const range = document.createRange();
        range.selectNodeContents(code);
        selection.removeAllRanges();
        selection.addRange(range);
      }
      status.textContent = 'Clipboard unavailable. Select and copy the commands manually.';
    }
  });
}

// Desktop pipeline playback is a native HTML progressive enhancement; all stages remain readable.
const pipeline = document.querySelector('[data-pipeline]');
const play = document.querySelector('#play-pipeline');
const stages = [...pipeline.querySelectorAll('[data-stage]')];
const pipelineStatus = document.querySelector('#pipeline-status');
const reduced = matchMedia('(prefers-reduced-motion: reduce)');
const mobile = matchMedia('(max-width: 767px)');
let timer = null;
let generation = 0;
const clearPipeline = () => {
  generation++;
  if (timer !== null) clearTimeout(timer);
  timer = null;
  for (const stage of stages) delete stage.dataset.active;
  play.textContent = '▷ Play pipeline';
};
const syncPlayback = () => {
  clearPipeline();
  play.hidden = reduced.matches || mobile.matches;
};
play.addEventListener('click', () => {
  if (reduced.matches || mobile.matches) return;
  if (timer !== null) { clearPipeline(); pipelineStatus.textContent = 'Pipeline paused. All stages remain visible.'; return; }
  const current = ++generation;
  let index = 0;
  play.textContent = 'Ⅱ Pause pipeline';
  const advance = () => {
    if (generation !== current) return;
    for (const stage of stages) delete stage.dataset.active;
    if (index === stages.length) {
      clearPipeline();
      pipelineStatus.textContent = 'Pipeline complete. All stages are visible.';
      return;
    }
    const stage = stages[index++];
    stage.dataset.active = 'true';
    pipelineStatus.textContent = stage.querySelector('strong').textContent;
    timer = setTimeout(advance, 750);
  };
  advance();
});
reduced.addEventListener('change', syncPlayback);
mobile.addEventListener('change', syncPlayback);
document.addEventListener('visibilitychange', () => { if (document.hidden) clearPipeline(); });
syncPlayback();
