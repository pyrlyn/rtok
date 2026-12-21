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
