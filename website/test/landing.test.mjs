import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {graphFrame, makeLanes, rainGlyphs, motionAllowed, mountContextField} from '../context-field.mjs';

test('graph links stay attached and pointer pull stays local and bounded', () => {
  const w = 1440, h = 690;
  const idle = graphFrame(w,h,0,null);
  const near = {x:idle.nodes[0].x+28,y:idle.nodes[0].y,strength:1};
  const pulled = graphFrame(w,h,0,near);
  assert.ok(pulled.nodes[0].x > idle.nodes[0].x);
  assert.ok(pulled.nodes[0].x - idle.nodes[0].x <= 15);
  assert.deepEqual(pulled.nodes.at(-1),idle.nodes.at(-1));
  assert.ok(pulled.links.every(([a,b]) => pulled.nodes.includes(a) && pulled.nodes.includes(b)));
  const a = graphFrame(w,h,0,null,false);
  assert.deepEqual(a,graphFrame(w,h,500,near,false));
});

test('rain is denser across widths with varied independent letters and digits', () => {
  const large = makeLanes(1440), narrow = makeLanes(390);
  assert.equal(large.length,54);
  assert.equal(narrow.length,15);
  assert.ok(new Set(large.map(lane => lane.speed)).size > 4);
  assert.ok(new Set(large.map(lane => lane.length)).size > 4);
  assert.ok(new Set(large.map(lane => lane.end)).size > 4);
  assert.ok(narrow.every(lane => lane.x > 0 && lane.x < 390));
  for (const time of [0,3,11]) {
    const glyphs = large.flatMap(lane => rainGlyphs(lane,690,time));
    assert.ok(glyphs.length >= 250);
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
    const canvas = {getContext:() => ctx};
    const host=events({querySelector:() => canvas,getBoundingClientRect:() => ({width:390,height:720,left:0,top:0})});
    const button=events({dataset:{},hidden:true});
    mountContextField(host,button);
    assert.equal(canvas.width,390);
    assert.equal(button.hidden,false);
    assert.equal(frames.size,1);
    assert.ok(colors.has('#2955db'));
    palette = ['#87a7fa','#7797d7','#294b93','#14223a'];
    document.emit('rtok-theme-change');
    assert.ok(colors.has('#87a7fa'));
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

test('landing ships matched CSS/module and links to official installation without promising unavailable files', async () => {
  const p = name => new URL('../'+name,import.meta.url);
  const html = await readFile(p('index.html'),'utf8');
  const css = await readFile(p('styles.css'),'utf8');
  const ids = [...html.matchAll(/\bid="([^"]+)"/g)].map(m=>m[1]);
  assert.equal(new Set(ids).size,ids.length);
  for (const m of html.matchAll(/\b(?:href="#|aria-labelledby="|data-copy=")([^"]+)"/g)) assert.ok(ids.includes(m[1]),m[1]);
  assert.match(html,/<a class="github" href="https:\/\/github\.com\/pyrlyn\/rtok">GitHub<\/a>/);
  assert.match(html,/https:\/\/pyrlyn\.dev\/rtok\//);
  assert.match(html,/href="https:\/\/pyrlyn\.dev\/">Built by Pyrlyn/);
  assert.match(html,/brew install pyrlyn\/tap\/rtok/);
  assert.match(html,/v0\.20\.1-macosArm64\.tar\.gz/);
  assert.match(html,/v0\.20\.1-linuxX64\.tar\.gz/);
  assert.match(html,/does not include Windows binaries or Linux \.deb\/\.rpm packages/);
  assert.doesNotMatch(html,/href="[^"]+releases\/[^"]+\.(?:exe|deb|rpm)/);
  assert.match(css,/data-theme=dark/);
  assert.match(css,/max-width:36rem/);
  for (const name of ['main.mjs','assets/logo.svg','assets/logo-dark.svg','assets/favicon.svg']) await readFile(p(name));
});
