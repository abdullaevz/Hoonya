// Run with: node --test app/src/test/js/links.test.mjs
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';

const source = readFileSync(new URL('../../main/assets/links.js', import.meta.url), 'utf8');
const placeLinks = new Function(`${source}; return placeLinks;`)();
const text = (value) => ({ link: false, text: value });
const link = (value, out) => ({ link: true, text: value, out });

test('finds a link by its own translation', () => {
  assert.deepEqual(
    placeLinks('Ayrıntılar için resmi siteye bakın.', [text('詳しくは'), link('公式サイト', 'Resmi site'), text('をご覧ください。')], 'tr'),
    ['Ayrıntılar için ', 'resmi siteye', ' bakın.'],
  );
});
test('handles the Turkish dotted I', () => {
  assert.deepEqual(
    placeLinks('Bu İngilizce bir kitaptır.', [text('これは'), link('英語', 'ingilizce'), text('の本です。')], 'tr'),
    ['Bu ', 'İngilizce', ' bir kitaptır.'],
  );
});
test('falls back to a similar position', () => {
  const parts = placeLinks('Kedi evde sessizce uyuyor.', [text('猫は'), link('家', 'Konut'), text('で静かに眠る。')], 'tr');
  assert.equal(parts.join(''), 'Kedi evde sessizce uyuyor.');
  assert.ok(parts[1].length > 0 && !/\s$/.test(parts[1]));
});
test('keeps several links in order, none empty', () => {
  const parts = placeLinks('Japonya ve Çin eski dostlardır.', [text(''), link('中国', 'Çin'), text('と'), link('日本', 'Japonya'), text('は古い友人だ。')], 'tr');
  assert.equal(parts.join(''), 'Japonya ve Çin eski dostlardır.');
  assert.ok(parts[1] && parts[3]);
});
test('works for languages without spaces', () => {
  assert.deepEqual(placeLinks('我喜欢漫画。', [text('I like '), link('comics', '漫画'), text('.')], 'zh'), ['我喜欢', '漫画', '。']);
});
test('gives up when there are fewer words than links', () => {
  assert.equal(placeLinks('Evet.', [text('はい'), link('一', 'x1'), text('と'), link('二', 'x2'), text('です')], 'tr'), null);
});
test('keeps every word when the sentence starts with a link', () => {
  assert.deepEqual(
    placeLinks('Eski manga burada satılır.', [link('漫画', 'manga'), text('はここで売られる。')], 'tr'),
    ['Eski manga', ' burada satılır.'],
  );
});
