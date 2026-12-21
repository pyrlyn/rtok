// Shared decorative context field. No text, data or controls are rendered into canvas.
const GLYPHS = '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdef<>[]{}:;+λ';
const smooth = t => {
  const x = Math.max(0, Math.min(1, t));
  return x * x * (3 - 2 * x);
};
const GRAPH = [
  [.02,.13],[.09,.21],[.15,.12],[.21,.28],[.05,.39],[.12,.52],[.23,.53],[.04,.66],[.18,.69],
  [.25,.15],[.32,.29],[.31,.59],[.04,.85],[.12,.90],
  [.97,.15],[.91,.23],[.84,.12],[.78,.28],[.95,.38],[.88,.52],[.77,.54],[.96,.67],[.84,.70],
  [.75,.15],[.68,.29],[.69,.58],[.96,.86],[.89,.92],
];
const LINKS = [
  [0,1],[0,4],[1,2],[1,3],[1,4],[2,9],[2,3],[3,6],[3,9],[3,10],[4,5],[4,7],[5,6],[5,7],[5,8],[6,8],[6,11],[7,12],[8,11],[8,13],[12,13],
  [14,15],[14,18],[15,16],[15,17],[15,18],[16,23],[16,17],[17,20],[17,23],[17,24],[18,19],[18,21],[19,20],[19,21],[19,22],[20,22],[20,25],[21,26],[22,25],[22,27],[26,27],
];
const mixSeed = key => {
  const value = Math.sin(key * 127.1 + 311.7) * 43758.5453;
  return value - Math.floor(value);
};

export function makeLanes(width) {
  const count = Math.max(6, Math.min(54, Math.floor(width / 25)));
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

// Bounded attraction; easing and a slow idle drift return the network to rest.
export function graphFrame(width, height, seconds, pointer, animate = true) {
  const radius = Math.min(170, width * .34);
  const nodes = GRAPH.map(([u,v], i) => {
    const x = width * u;
    const y = height * v;
    let dx = 0, dy = 0;
    if (animate) {
      dx = Math.sin(seconds * .75 + i * .81) * 2.7;
      dy = Math.cos(seconds * .82 + i * 1.02) * 3.8;
      if (pointer?.strength > 0) {
        const px = pointer.x - x, py = pointer.y - y;
        const distance = Math.hypot(px,py);
        if (distance > 0 && distance < radius) {
          const pull = 15 * (1 - distance / radius) ** 1.5 * pointer.strength;
          dx += px / distance * pull;
          dy += py / distance * pull;
        }
      }
    }
    return {x:x+dx,y:y+dy, size: i % 4 === 1 ? 3.4 : 2.3};
  });
  return {nodes, links: LINKS.map(([a,b]) => [nodes[a],nodes[b]])};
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
  const pointer = {x:0,y:0,strength:0,active:false};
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
    const [wire, rain, halo, surface] = palette;
    const modelTime = animate ? seconds : 0;
    ctx.font = '600 12px ui-monospace, monospace';
    ctx.fillStyle = rain;
    for (const lane of lanes) {
      // Leave room for the headline; the tails stay quieter than the graph.
      const offset = Math.abs(lane.x / width - .5);
      const quiet = .20 + .80 * smooth((offset - .19) / .15);
      for (const glyph of rainGlyphs(lane, height, modelTime)) {
        ctx.globalAlpha = glyph.alpha * quiet;
        ctx.fillText(glyph.char,glyph.x,glyph.y);
      }
    }
    const {nodes,links} = graphFrame(width,height,modelTime,pointer,animate);
    const centerQuiet = x => Math.abs(x / width - .5) < .23 ? .37 : 1;
    ctx.strokeStyle = wire;
    ctx.lineWidth = 1.18;
    for (const [a,b] of links) {
      ctx.globalAlpha = .53 * centerQuiet((a.x+b.x)/2);
      ctx.beginPath();ctx.moveTo(a.x,a.y);ctx.lineTo(b.x,b.y);ctx.stroke();
    }
    for (const {x,y,size} of nodes) {
      ctx.fillStyle = halo;
      ctx.globalAlpha = .47 * centerQuiet(x);
      ctx.beginPath();ctx.arc(x,y,size+3.1,0,2*Math.PI);ctx.fill();
      ctx.fillStyle = surface;
      ctx.strokeStyle = wire;
      ctx.globalAlpha = .83 * centerQuiet(x);
      ctx.beginPath();ctx.arc(x,y,size,0,2*Math.PI);ctx.fill();ctx.stroke();
    }
    ctx.globalAlpha = 1;
  }

  function resize() {
    const size = host.getBoundingClientRect();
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
      const target = fine.matches && pointer.active ? 1 : 0;
      pointer.strength += (target - pointer.strength) * (1 - Math.exp(-10 * delta));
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
      frame = null;previous = 0;pointer.active = false;pointer.strength = 0;
      if (visible && !document.hidden) draw();
    } else if (frame === null) {
      previous = 0;
      frame = requestAnimationFrame(tick);
    }
  }

  const pointerLeave = () => { pointer.active = false; };
  host.addEventListener('pointermove', event => {
    if (!fine.matches || event.pointerType !== 'mouse' || !canAnimate()) return;
    const box = host.getBoundingClientRect();
    pointer.x = event.clientX - box.left;
    pointer.y = event.clientY - box.top;
    pointer.active = true;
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
