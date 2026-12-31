// Shared decorative context field. No text, data or controls are rendered into canvas.
const GLYPHS = '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdef<>[]{}:;+λ';
const smooth = t => {
  const x = Math.max(0, Math.min(1, t));
  return x * x * (3 - 2 * x);
};
const mixSeed = key => {
  const value = Math.sin(key * 127.1 + 311.7) * 43758.5453;
  return value - Math.floor(value);
};

export function makeLanes(width) {
  const count = Math.max(6, Math.min(14, Math.floor(width / 85)));
  return Array.from({length: count}, (_, i) => ({
    x: width * (.015 + .97 * (i + mixSeed(i + 32) * .8) / count),
    speed: 30 + mixSeed(i + 7) * 72,
    length: 5 + Math.floor(mixSeed(i + 17) * 13),
    spacing: 12 + mixSeed(i + 206) * 4,
    phase: mixSeed(i + 75),
    end: .64 + mixSeed(i + 519) * .35,
    gap: 55 + mixSeed(i + 631) * 115,
    fadeIn: 40 + mixSeed(i + 751) * 28,
    fadeOut: 75 + mixSeed(i + 821) * 85,
    index: i,
  }));
}

export function rainGlyphs(lane, height, seconds) {
  const end = height * lane.end;
  const span = end + lane.spacing * (lane.length - 1) + lane.gap;
  const distance = lane.phase * span + lane.speed * seconds;
  const cycle = Math.floor(distance / span);
  const head = distance % span;
  const glyphs = [];
  for (let i = 0; i < lane.length; i++) {
    const y = head - i * lane.spacing;
    if (y <= 0 || y >= end) continue;
    const visibility = smooth(y / lane.fadeIn) * smooth((end - y) / lane.fadeOut);
    const alpha = .68 * (1 - i / lane.length) ** 1.25 * visibility;
    if (alpha < .012) continue;
    const char = GLYPHS[Math.floor(mixSeed(lane.index * 71 + i * 4 + cycle * 31) * GLYPHS.length)];
    glyphs.push({x: lane.x, y, char, alpha});
  }
  return glyphs;
}

export function motionAllowed({paused, reduced, visible, hidden}) {
  return !paused && !reduced && visible && !hidden;
}

export function mountContextField(host, button) {
  const canvas = host.querySelector('canvas');
  const ctx = canvas?.getContext('2d');
  if (!ctx) return;
  const reduced = matchMedia('(prefers-reduced-motion: reduce)');
  const fine = matchMedia('(hover: hover) and (pointer: fine)');
  const systemDark = matchMedia('(prefers-color-scheme: dark)');
  let width = 0, height = 0, ratio = 1, frame = null, previous = 0, seconds = 0, visible = true;
  let paused = false;
  try { paused = localStorage.getItem('rtok-field-paused') === 'true'; } catch {}
  const pointer = {x:0,y:0,active:false};
  let palette, lanes = [];
  const syncTheme = () => {
    const style = getComputedStyle(canvas);
    palette = ['--wire','--rain','--halo','--surface'].map(key => style.getPropertyValue(key).trim());
    draw();
  };

  function draw(animate = false) {
    if (!width || !height || !palette) return;
    ctx.setTransform(ratio,0,0,ratio,0,0);
    ctx.clearRect(0,0,width,height);
    const [, rain] = palette;
    const modelTime = animate ? seconds : 0;
    ctx.font = '600 12px ui-monospace, monospace';
    ctx.fillStyle = rain;
    for (const lane of lanes) {
      // Leave room for the headline; the tails stay quieter than the graph.
      const offset = Math.abs(lane.x / width - .5);
      const quiet = .08 + .44 * smooth((offset - .19) / .15);
      for (const glyph of rainGlyphs(lane, height, modelTime)) {
        ctx.globalAlpha = glyph.alpha * quiet;
        ctx.fillText(glyph.char,glyph.x,glyph.y);
      }
    }
    // The precise graph geometry is rendered from Figma's static SVG assets.
    // Only the sparse glyph rain is drawn on this canvas; never redraw the brand artwork.
    ctx.globalAlpha = 1;
  }

  function resize() {
    const size = canvas.getBoundingClientRect();
    width = Math.round(size.width);
    height = Math.round(size.height);
    lanes = makeLanes(width);
    ratio = Math.min(devicePixelRatio || 1, 2, width && height ? Math.sqrt(4_000_000 / (width * height)) : 1);
    canvas.width = Math.round(width * ratio);
    canvas.height = Math.round(height * ratio);
    draw();
  }
  const canAnimate = () => motionAllowed({paused, reduced:reduced.matches, visible, hidden:document.hidden});
  function tick(now) {
    frame = null;
    if (!canAnimate()) return;
    if (!previous || now - previous >= 30) {
      const delta = previous ? Math.min((now - previous) / 1000,.08) : 0;
      previous = now;seconds += delta;
      draw(true);
    }
    frame = requestAnimationFrame(tick);
  }

  function syncRun() {
    button.hidden = reduced.matches;
    button.dataset.paused = String(paused);
    button.textContent = paused ? 'Resume motion' : 'Pause motion';
    if (!canAnimate()) {
      if (frame !== null) cancelAnimationFrame(frame);
      frame = null;previous = 0;pointer.active = false;clearGraph();
      if (visible && !document.hidden) draw();
    } else if (frame === null) {
      previous = 0;
      frame = requestAnimationFrame(tick);
    }
  }

  const clearGraph = () => {
    for (const direction of ['west','east']) {
      host.style.removeProperty(`--${direction}-x`);
      host.style.removeProperty(`--${direction}-y`);
    }
  };
  const pointerLeave = () => { pointer.active = false; clearGraph(); };
  host.addEventListener('pointermove', event => {
    if (!fine.matches || event.pointerType !== 'mouse' || !canAnimate()) return;
    const box = host.getBoundingClientRect();
    pointer.x = event.clientX - box.left;
    pointer.y = event.clientY - box.top;
    pointer.active = true;
    // The Figma prototype gently responds at the periphery, with a 360ms ease.
    const relative = pointer.x / Math.max(1, box.width);
    clearGraph();
    if (relative < .28 || relative > .72) {
      const side = relative < .28 ? 'west' : 'east';
      const amount = relative < .28 ? 1 - relative / .28 : (relative - .72) / .28;
      host.style.setProperty(`--${side}-x`, `${(side === 'west' ? 1 : -1) * 5 * amount}px`);
      host.style.setProperty(`--${side}-y`, `${Math.max(-4, Math.min(4, (pointer.y - 150) / 40))}px`);
    }
  }, {passive:true});
  host.addEventListener('pointerleave',pointerLeave);
  host.addEventListener('pointercancel',pointerLeave);
  fine.addEventListener('change',pointerLeave);
  const observer = new ResizeObserver(resize);
  observer.observe(host);
  const visibility = new IntersectionObserver(([entry]) => {visible = entry.isIntersecting;syncRun();});
  visibility.observe(host);
  button.addEventListener('click',() => {
    paused = !paused;
    try {localStorage.setItem('rtok-field-paused',String(paused));} catch {}
    syncRun();
  });
  reduced.addEventListener('change',syncRun);
  systemDark.addEventListener('change',syncTheme);
  document.addEventListener('visibilitychange',syncRun);
  document.addEventListener('rtok-theme-change',syncTheme);
  resize();syncTheme();syncRun();
}
