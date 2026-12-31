import {test} from 'vitest';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {makeLanes, rainGlyphs, motionAllowed, mountContextField} from '../src/context-field.mjs';

test('rain follows sparse Figma stream density with varied independent letters and digits', () => {
  const large = makeLanes(1440), narrow = makeLanes(390);
  assert.equal(large.length,14);
  assert.equal(narrow.length,6);
  assert.ok(new Set(large.map(lane => lane.speed)).size > 4);
  assert.ok(new Set(large.map(lane => lane.length)).size > 4);
  assert.ok(new Set(large.map(lane => lane.end)).size > 4);
  assert.ok(narrow.every(lane => lane.x > 0 && lane.x < 390));
  for (const time of [0,3,11]) {
    const glyphs = large.flatMap(lane => rainGlyphs(lane,690,time));
    assert.ok(glyphs.length > 20);
    assert.ok(glyphs.some(g => /[a-z]/i.test(g.char)));
    assert.ok(glyphs.some(g => /[0-9]/.test(g.char)));
    assert.ok(glyphs.every(g => g.y > 0 && g.y < 690 && g.alpha <= .68));
  }
});

test('falling glyphs fade in, travel steadily, fade out and leave a quiet gap', () => {
  const lane = {...makeLanes(1440)[0], phase:0};
  const height=690, end=lane.end*height;
  const frame = y => rainGlyphs(lane,height,y/lane.speed);
  assert.deepEqual(frame(0),[]);
  const [newborn] = frame(lane.fadeIn*.35);
  const [brighter] = frame(lane.fadeIn*.75);
  const [mature] = frame(lane.fadeIn);
  assert.ok(newborn.alpha > 0 && newborn.alpha < brighter.alpha && brighter.alpha < mature.alpha);
  assert.equal(newborn.char,mature.char);
  const [fading] = frame(end-lane.fadeOut*.6);
  const [nearEnd] = frame(end-lane.fadeOut*.3);
  assert.ok(fading.alpha < mature.alpha && nearEnd.alpha < fading.alpha);
  assert.ok(frame(end+1).every(g => g.y < end));
  assert.deepEqual(frame(end+lane.spacing*(lane.length-1)+lane.gap*.5),[]);
});

test('each motion stop condition independently suspends animation', () => {
  const base = {paused:false,reduced:false,visible:true,hidden:false};
  assert.equal(motionAllowed(base),true);
  assert.equal(motionAllowed({...base,paused:true}),false);
  assert.equal(motionAllowed({...base,reduced:true}),false);
  assert.equal(motionAllowed({...base,visible:false}),false);
  assert.equal(motionAllowed({...base,hidden:true}),false);
});

test('mounted canvas redraws on theme change and stops on pause, hidden document, or reduced motion', () => {
  const media = new Map();
  const frames = new Map();
  const events = target => Object.assign(target,{
    events:new Map(),
    addEventListener(type,cb) {this.events.set(type,cb);},
    emit(type,value) {this.events.get(type)?.(value);},
  });
  let next = 0, intersections, palette = ['#2955db','#3f64a2','#a5bbf6','#ffffff'];
  const colors = new Set();
  const ctx = new Proxy({
    set strokeStyle(value){colors.add(value);},
    set fillStyle(value){colors.add(value);},
  },{get:(obj,key) => key in obj ? obj[key] : () => {}});
  const properties = {
    document:events({hidden:false}),
    devicePixelRatio:1,
    localStorage:{getItem:()=>null,setItem:()=>{}},
    matchMedia:key => {
      const target = events({matches:key.includes('pointer: fine')});
      media.set(key,target);
      return target;
    },
    getComputedStyle:() => ({getPropertyValue:key => palette[['--wire','--rain','--halo','--surface'].indexOf(key)]}),
    requestAnimationFrame:cb => { frames.set(++next,cb);return next; },
    cancelAnimationFrame:id => frames.delete(id),
    ResizeObserver: class { observe(){} },
    IntersectionObserver:class {constructor(cb){intersections=cb;} observe(){}},
  };
  const descriptors = Object.fromEntries(Object.keys(properties).map(name => [name,Object.getOwnPropertyDescriptor(globalThis,name)]));
  for (const [name,value] of Object.entries(properties)) Object.defineProperty(globalThis,name,{value,configurable:true,writable:true});
  try {
    const canvas = {getContext:() => ctx,getBoundingClientRect:() => ({width:390,height:378,left:0,top:0})};
    const host=events({style:{removeProperty(){},setProperty(){}},querySelector:() => canvas,getBoundingClientRect:() => ({width:390,height:720,left:0,top:0})});
    const button=events({dataset:{},hidden:true});
    mountContextField(host,button);
    assert.equal(canvas.width,390);
    assert.equal(button.hidden,false);
    assert.equal(frames.size,1);
    assert.ok(colors.has('#3f64a2'));
    palette = ['#87a7fa','#7797d7','#294b93','#14223a'];
    document.emit('rtok-theme-change');
    assert.ok(colors.has('#7797d7'));
    button.emit('click');
    assert.equal(frames.size,0);
    assert.equal(button.textContent,'Resume motion');
    button.emit('click');
    assert.equal(frames.size,1);
    document.hidden = true;
    document.emit('visibilitychange');
    assert.equal(frames.size,0);
    document.hidden = false;
    document.emit('visibilitychange');
    assert.equal(frames.size,1);
    intersections([{isIntersecting:false}]);
    assert.equal(frames.size,0);
    intersections([{isIntersecting:true}]);
    assert.equal(frames.size,1);
    const rm=media.get('(prefers-reduced-motion: reduce)');
    rm.matches=true;
    rm.emit('change');
    assert.equal(button.hidden,true);
    assert.equal(frames.size,0);
  } finally {
    for (const [name,desc] of Object.entries(descriptors)) {
      if (desc) Object.defineProperty(globalThis,name,desc);
      else delete globalThis[name];
    }
  }
});

test('landing ships exact design assets, current installer commands and no stale packages', async () => {
  const p = name => new URL('../'+name,import.meta.url);
  const html = await readFile(p('src/pages/index.astro'),'utf8');
  const css = await readFile(p('src/styles.css'),'utf8');
  const assets = JSON.parse(await readFile(p('src/lib/design-assets.json'),'utf8'));
  const {createHash} = await import('node:crypto');
  assert.equal(Object.keys(assets.assets).length,42);
  for (const [name, info] of Object.entries(assets.assets)) {
    const bytes = await readFile(p('public/assets/figma/'+name));
    assert.equal(createHash('sha256').update(bytes).digest('hex'), info.sha256, name);
    assert.ok(info.width && info.height && info.viewBox);
  }
  for (const refs of Object.values(assets.refs)) for (const f of Object.values(refs)) assert.ok(assets.assets[f]);
  assert.match(html,/https:\/\/github\.com\/pyrlyn\/rtok/);
  assert.match(html,/https:\/\/docs\.rtok\.dev\/docs\//);
  assert.match(html,/brew install pyrlyn\/tap\/rtok/);
  assert.match(html,/0\.21\.0/);
  assert.match(html,/irm https:\/\/rtok\.dev\/install\.ps1 \| iex/);
  assert.match(html,/install-windows\.bat -AddToPath/);
  assert.doesNotMatch(html,/0\.20\.1|npm i -g rtok-cli|does not include Windows binaries/);
  assert.match(css,/data-theme=dark/);
  assert.match(css,/max-width:767px/);
  const redirects = await readFile(p('public/_redirects'),'utf8');
  const expected = [
    '/docs https://docs.rtok.dev/docs/ 301', '/docs/* https://docs.rtok.dev/docs/:splat 301',
    '/install.sh https://docs.rtok.dev/install.sh 302', '/install.ps1 https://docs.rtok.dev/install.ps1 302',
    '/uninstall.sh https://docs.rtok.dev/uninstall.sh 302', '/uninstall.ps1 https://docs.rtok.dev/uninstall.ps1 302',
    '/pagefind/* https://docs.rtok.dev/pagefind/:splat 301',
    '/search-index.json https://docs.rtok.dev/search-index.json 301',
    '/assets/pyrlyn.css https://docs.rtok.dev/assets/pyrlyn.css 301',
    '/assets/site.js https://docs.rtok.dev/assets/site.js 301',
  ];
  assert.deepEqual(redirects.split('\n').filter(line => line && !line.startsWith('#')), expected);
  assert.doesNotMatch(redirects,/^\/\*\s/m);
});
