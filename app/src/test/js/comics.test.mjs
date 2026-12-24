// Run with: node --test app/src/test/js/comics.test.mjs
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

const source = readFileSync(process.env.COMICS_JS || new URL('../../main/assets/comics.js', import.meta.url), 'utf8');

/** Just enough of a browser for pictures below each other. [answer] is the app's reply to a request, by its number. */
const open = (pictures, answer, { flight = 1 } = {}) => {
  const timers = [];
  let now = 0;
  const asked = [];
  const parent = { children: pictures, parentElement: null };
  const images = pictures.map(({ width = 800, height = 1200, broken = false }, i) => ({
    tagName: 'IMG', isConnected: true, complete: true, naturalWidth: broken ? 0 : width, naturalHeight: broken ? 0 : height,
    src: `https://a.example/${i}.jpg`, currentSrc: `https://a.example/${i}.jpg`, parentElement: parent, parentNode: parent,
    after(layer) { layer.parentNode = parent; },
    getBoundingClientRect: () => ({ left: 0, top: i * 1300, width: 400, height: broken ? 20 : 400 * height / width, bottom: i * 1300 + 600 }),
  }));
  const element = () => ({
    style: {}, setAttribute() {}, append() {}, remove() {}, getContext: () => ({ drawImage() {} }), toDataURL: () => ',',
    getBoundingClientRect: () => ({ left: 0, top: 0, width: 0, height: 0 }),
  });
  const document = { images, body: null, readyState: 'complete', querySelectorAll: () => images, createElement: element, addEventListener() {} };
  const run = (time) => {
    const end = now + time;
    for (;;) {
      timers.sort((a, b) => a.at - b.at);
      if (!timers.length || timers[0].at > end) break;
      const next = timers.shift();
      now = next.at;
      next.job();
    }
    now = end;
  };
  let comics;
  const post = (message) => {
    if (message.k !== 'img') return;
    asked.push(message.url);
    const reply = answer(message.url.match(/(\d+)\.jpg/)[1] | 0, asked.length);
    timers.push({ at: now + 10, job: () => comics.receive({ k: 'img', id: message.id, ...reply }) });
  };
  const create = new Function('document', 'innerWidth', 'innerHeight', 'getComputedStyle', 'ResizeObserver', 'setTimeout', 'addEventListener', 'performance', 'createImageBitmap', 'Blob', 'atob',
    `${source}; return createComics;`)(
    document, 400, 800, () => new Proxy({}, { get: () => '0' }), class { observe() {} unobserve() {} },
    (job, time = 0) => timers.push({ at: now + time, job }), () => {}, { now: () => now }, async () => ({ width: 1, height: 1, close() {} }), class {}, () => '',
  );
  comics = create(post, () => true, () => {});
  comics.start();
  const configure = (imgKey) => comics.configure({ img: true, imgKey, flight });
  configure('a');
  return { asked, run, configure, again: () => comics.again(), count: () => comics.count(), settle: () => new Promise((done) => setImmediate(done)) };
};

test('a finished page fills the bar, also without any words', () => {
  const page = open([{}, {}, {}], () => ({}));
  page.run(1000);
  assert.deepEqual(page.count(), { done: 3, total: 3, pics: 3, trouble: '' });
});

test('a picture that fails is asked for a few times and then left unfinished', () => {
  const page = open([{}, {}], () => ({ failed: true }));
  page.run(5000);
  assert.equal(page.count().done, 0);
  assert.equal(page.count().trouble, '');
  page.run(1000000);
  assert.equal(page.asked.length, 8);
  assert.deepEqual(page.count(), { done: 0, total: 2, pics: 2, trouble: 'load' });
});

test('a picture that fails once is translated later', () => {
  const page = open([{}, {}], (i, number) => ({ failed: number === 1 }));
  page.run(1000);
  assert.equal(page.count().done, 1);
  page.run(20000);
  assert.equal(page.count().done, 2);
});

test('pictures in an unknown language wait until the language is known', () => {
  let known = false;
  const page = open([{}, {}], () => (known ? {} : { unknown: true }));
  page.run(1000);
  assert.deepEqual(page.count(), { done: 0, total: 2, pics: 2, trouble: 'lang' });
  assert.equal(page.asked.length, 2);
  known = true;
  page.configure('b');
  page.run(1000);
  assert.deepEqual(page.count(), { done: 2, total: 2, pics: 2, trouble: '' });
});

test('one translated picture is enough to give no reason', async () => {
  const page = open([{}, {}], (i) => (i ? { unknown: true } : { more: false, patches: [{ x: 0, y: 0, w: 1, h: 1, png: '' }] }));
  page.run(1000);
  await page.settle();
  await page.settle();
  const { done, total, trouble } = page.count();
  assert.deepEqual([done, total, trouble], [1, 2, '']);
});

test('pictures the browser could not load are not finished', () => {
  const page = open([{}, { broken: true }, { broken: true }], () => ({}));
  page.run(1000);
  assert.deepEqual(page.count(), { done: 1, total: 3, pics: 1, trouble: 'load' });
  assert.equal(open([{ broken: true }, { broken: true }, { broken: true }], () => ({})).count().trouble, 'load');
});

test('only pages with gaps start over when a language pack arrives', () => {
  let hasPack = false;
  const page = open([{}, {}], (i) => (i || hasPack ? {} : { got: 0.25 }));
  page.run(1000);
  assert.deepEqual(page.count(), { done: 1.25, total: 2, pics: 2, trouble: '' });
  page.run(1000000);
  assert.equal(page.asked.length, 2);
  hasPack = true;
  page.again();
  page.run(1000);
  assert.deepEqual(page.asked.map((url) => url.slice(-5)), ['0.jpg', '1.jpg', '0.jpg'].map((name) => name.padStart(5, '/').slice(-5)));
  assert.equal(page.count().done, 2);
});
