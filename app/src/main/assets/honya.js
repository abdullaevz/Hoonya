// Runs inside every page at document start. Finds text, asks the app to translate the parts near
// the screen, and writes the result back into the same text nodes, so scrolling needs no work.
(() => {
  const bridge = window.honyaBridge;
  if (!bridge || typeof bridge.postMessage !== 'function') return;

  const SKIP = 'script,style,noscript,template,textarea,input,select,code,pre,kbd,samp,svg,math,canvas,' +
    '[translate="no"],.notranslate,[contenteditable=""],[contenteditable="true"]';
  // Tags that do not end a sentence. Links keep their own words, see links.js.
  const MERGE = new Set(['A', 'B', 'I', 'EM', 'STRONG', 'SPAN', 'FONT', 'MARK', 'SMALL', 'U', 'S', 'BIG',
    'ABBR', 'CITE', 'Q', 'TIME', 'INS', 'DEL', 'RUBY', 'RB', 'WBR']);
  // A request is a few short labels or one paragraph. After a jump, the text now on screen
  // waits only for the requests already sent, so they have to stay small.
  const BATCH = 8;
  const BATCH_CHARS = 60;
  const MAX_IN_FLIGHT = 2;
  const MAX_TEXT = 5000;
  const SCRIPTS = {
    ja: /[\p{Script=Hiragana}\p{Script=Katakana}\p{Script=Han}]/u,
    zh: /\p{Script=Han}/u,
  };
  const LATIN = /\p{Script=Latin}{2}/u;

  let cfg = { on: false, key: '', src: null, detect: false, engine: '' };
  let started = false;
  let detecting = false;
  let detectTries = 0;
  let nextId = 1;
  let goingDown = true;
  let lastY = 0;
  let pumpQueued = false;
  let dirtyTimer = 0;

  const owned = new WeakMap();   // text node -> unit
  const watched = new WeakMap(); // element -> units inside it
  const units = new Set();       // units attached to the document
  const near = new Set();        // untranslated units close to the screen
  const inFlight = new Map();    // request id -> units
  const dirty = new Set();
  const apart = new WeakSet();   // text nodes whose sentence could not be put back around its links

  const post = (message) => bridge.postMessage(JSON.stringify(message));

  // Tells the app how much of the page is finished. It only counts pieces of the page, so it
  // does not depend on which engine translates them. A picture takes far longer than a line of text.
  const PICTURE_WEIGHT = 20;
  let progressTimer = 0;
  let lastProgress = '';
  let stuckSince = 0;
  const countProgress = () => {
    progressTimer = 0;
    let done = 0;
    let total = 0;
    if (cfg.on) {
      total = near.size;
      for (const unit of units) if (unit.asked) { total++; if (unit.done) done++; }
    }
    const pictures = comics.count();
    done += pictures.done * PICTURE_WEIGHT;
    total += pictures.total * PICTURE_WEIGHT;
    // The next picture may just be arriving, so a trouble has to last before the reader is told.
    if (!pictures.trouble) stuckSince = 0;
    else if (!stuckSince) stuckSince = performance.now();
    const isLasting = stuckSince && performance.now() - stuckSince >= 3000;
    if (stuckSince && !isLasting) setTimeout(progressChanged, 3100);
    const trouble = isLasting ? pictures.trouble : '';
    const now = `${done}/${total}/${pictures.pics}/${trouble}`;
    if (now === lastProgress) return;
    lastProgress = now;
    post({ k: 'prog', done, total, pics: pictures.pics, trouble });
  };
  const progressChanged = () => { if (!progressTimer) progressTimer = setTimeout(countProgress, 200); };

  const comics = createComics(post, () => goingDown, progressChanged);
  const wanted = (text) => (SCRIPTS[cfg.src] || LATIN).test(text);

  const expected = (unit, i) => (unit.shown ? unit.result[i] : unit.original[i]);

  const setRuby = (unit, hidden) => {
    for (const node of unit.nodes) {
      const ruby = node.parentElement && node.parentElement.closest('ruby');
      if (!ruby) continue;
      for (const part of ruby.querySelectorAll('rt,rp')) part.style.display = hidden ? 'none' : '';
    }
  };

  const show = (unit) => {
    if (unit.shown || unit.result === null) return;
    // The page may have changed the text while the translation was on its way.
    if (unit.nodes.some((node, i) => node.nodeValue !== unit.original[i])) return release(unit, true);
    unit.shown = true;
    unit.nodes.forEach((node, i) => {
      const value = expected(unit, i);
      if (node.nodeValue !== value) node.nodeValue = value;
    });
    setRuby(unit, true);
  };

  const hide = (unit) => {
    if (!unit.shown) return;
    const untouched = unit.nodes.map((node, i) => node.nodeValue === expected(unit, i));
    unit.shown = false;
    unit.nodes.forEach((node, i) => {
      if (untouched[i]) node.nodeValue = unit.original[i];
    });
    setRuby(unit, false);
  };

  function release(unit, rescan) {
    hide(unit);
    for (const node of unit.nodes) if (owned.get(node) === unit) owned.delete(node);
    units.delete(unit);
    near.delete(unit);
    const siblings = watched.get(unit.element);
    if (siblings) {
      siblings.delete(unit);
      if (!siblings.size) { watched.delete(unit.element); io.unobserve(unit.element); }
    }
    if (rescan && unit.element.isConnected) markDirty(unit.element);
  }

  const watch = (unit) => {
    units.add(unit);
    let set = watched.get(unit.element);
    if (!set) watched.set(unit.element, set = new Set());
    set.add(unit);
    // Observing again makes the observer report the current position once more.
    io.unobserve(unit.element);
    io.observe(unit.element);
  };

  const longest = (nodes) => nodes.reduce((best, node) =>
    (node.nodeValue.trim().length > best.nodeValue.trim().length ? node : best));

  // Neighbouring text nodes in the same link, or outside any link, form one part.
  const partsOf = (run) => {
    const parts = [];
    for (const node of run) {
      const link = node.parentElement ? node.parentElement.closest('a') : null;
      const previous = parts[parts.length - 1];
      if (previous && previous.link === link) previous.nodes.push(node);
      else parts.push({ link, nodes: [node] });
    }
    for (const part of parts) part.text = part.nodes.map((node) => node.nodeValue).join('').replace(/\s+/g, ' ');
    return parts;
  };

  // A row of links with only separators between them is a menu, not a sentence.
  const isSentence = (parts) => {
    const outside = parts.filter((part) => !part.link).map((part) => part.text).join('');
    return (outside.match(/\p{L}/gu) || []).length >= 3;
  };

  const linksOf = (unit) => (unit.parts.length > 1 ? unit.parts.filter((part) => part.link).map((part) => part.text.trim()) : []);

  // Works out what each text node will say. Returns null when the links cannot be placed.
  const spread = (unit, sentence, links) => {
    let texts = [sentence];
    if (unit.parts.length > 1) {
      let i = 0;
      texts = placeLinks(sentence, unit.parts.map((part) => (part.link
        ? { link: true, text: part.text, out: links[i++] }
        : { link: false, text: part.text })), cfg.key.split('>')[1]);
      if (!texts) return null;
    }
    texts[0] = unit.lead + texts[0];
    texts[texts.length - 1] += unit.trail;
    const values = new Map();
    unit.parts.forEach((part, i) => values.set(longest(part.nodes), texts[i]));
    return unit.nodes.map((node) => values.get(node) || '');
  };

  const addUnit = (run) => {
    while (run.length && !run[0].nodeValue.trim()) run.shift();
    while (run.length && !run[run.length - 1].nodeValue.trim()) run.pop();
    if (!run.length) return;
    const joined = run.map((node) => node.nodeValue).join('');
    const text = joined.replace(/\s+/g, ' ').trim();
    if (text.length > MAX_TEXT || !wanted(text)) return;
    const parts = partsOf(run);
    if (parts.length > 1 && (run.some((node) => apart.has(node)) || !isSentence(parts))) {
      for (const part of parts) addUnit(part.nodes);
      return;
    }
    // Japanese and Chinese put no space around a link, but the languages below need one.
    const gaps = /^(ja|zh)>(tr|en|es)$/.test(cfg.key);
    const unit = {
      nodes: run.slice(), original: run.map((node) => node.nodeValue), parts, text,
      lead: /^\s/.test(joined) || (gaps && run[0].previousSibling) ? ' ' : '',
      trail: /\s$/.test(joined) || (gaps && run[run.length - 1].nextSibling) ? ' ' : '',
      element: longest(run).parentElement, key: cfg.key, result: null, shown: false, asked: false, done: false,
    };
    if (!unit.element) return;
    for (const node of run) owned.set(node, unit);
    watch(unit);
  };

  const merges = (element) => {
    if (!MERGE.has(element.tagName)) return false;
    // Children of flex and grid boxes compute to a block display, so menu items stay separate.
    const display = getComputedStyle(element).display;
    return display === 'inline' || display === 'contents' || display.startsWith('ruby');
  };

  const collect = (root) => {
    let run = [];
    const flush = () => { if (run.length) addUnit(run); run = []; };
    const visit = (node) => {
      if (node.nodeType === Node.TEXT_NODE) {
        const unit = owned.get(node);
        if (unit) {
          const intact = unit.key === cfg.key && node.nodeValue === expected(unit, unit.nodes.indexOf(node));
          if (intact) {
            if (!units.has(unit)) watch(unit); // a list put a removed row back
            flush();
            return;
          }
          release(unit, false);
        }
        run.push(node);
        return;
      }
      if (node.nodeType !== Node.ELEMENT_NODE) return;
      if (node.tagName === 'RT' || node.tagName === 'RP') return;
      // A footnote mark such as [1] sits inside a sentence without being part of it.
      if (node.tagName === 'SUP' && /^\s*[\[［(].{1,8}[\]］)]\s*$/.test(node.textContent)) return;
      if (node.tagName === 'BR' || node.matches(SKIP)) { flush(); return; }
      const inline = merges(node);
      if (!inline) flush();
      for (let child = node.firstChild; child; child = child.nextSibling) visit(child);
      if (!inline) flush();
    };
    visit(root);
    flush();
  };

  const markDirty = (element) => {
    dirty.add(element);
    if (!dirtyTimer) dirtyTimer = setTimeout(scanDirty, 40);
  };

  function scanDirty() {
    dirtyTimer = 0;
    const roots = [...dirty];
    dirty.clear();
    if (cfg.detect) { detect(); return; }
    if (!cfg.src) return;
    const seen = new Set();
    for (let element of roots) {
      while (element && element.parentElement && merges(element)) element = element.parentElement;
      if (element && element.isConnected && !element.closest(SKIP)) seen.add(element);
    }
    for (const element of seen) {
      let parent = element.parentElement;
      while (parent && !seen.has(parent)) parent = parent.parentElement;
      if (!parent) collect(element);
    }
    if (units.size > 4000) for (const unit of units) if (!unit.element.isConnected) { units.delete(unit); near.delete(unit); }
    queuePump();
  }

  const io = new IntersectionObserver((entries) => {
    for (const entry of entries) {
      const set = watched.get(entry.target);
      if (!set) continue;
      for (const unit of set) {
        if (entry.isIntersecting && unit.result === null && !unit.asked) near.add(unit);
        else near.delete(unit);
      }
    }
    queuePump();
  }, { rootMargin: '150% 0px 300% 0px' });

  const queuePump = () => {
    if (pumpQueued) return;
    pumpQueued = true;
    setTimeout(() => { pumpQueued = false; pump(); }, 0);
  };

  // Visible text first, then whatever the reader is moving towards.
  const distance = (unit) => {
    const box = unit.element.getBoundingClientRect();
    if (box.bottom >= 0 && box.top <= innerHeight) return 0;
    const below = box.top > innerHeight;
    const gap = below ? box.top - innerHeight : -box.bottom;
    return below === goingDown ? gap : gap * 3;
  };

  function pump() {
    progressChanged();
    while (cfg.on && near.size && inFlight.size < MAX_IN_FLIGHT) {
      const batch = [];
      let chars = 0;
      for (const { unit } of [...near].map((unit) => ({ unit, d: distance(unit) })).sort((a, b) => a.d - b.d)) {
        if (batch.length === BATCH || (batch.length && chars + unit.text.length > BATCH_CHARS)) break;
        batch.push(unit);
        chars += unit.text.length;
      }
      for (const unit of batch) { near.delete(unit); unit.asked = true; }
      const id = nextId++;
      inFlight.set(id, batch);
      post({ k: 'tr', id, key: cfg.key, texts: batch.map((unit) => unit.text), links: batch.map(linksOf) });
    }
  }

  const receive = (message) => {
    const batch = inFlight.get(message.id);
    if (!batch) return;
    const unit = batch[message.i];
    if (unit) { unit.done = true; unit.failed = !message.out; }
    progressChanged();
    // A null result means it failed, and the original stays.
    if (unit && message.out && unit.key === cfg.key && owned.get(unit.nodes[0]) === unit) {
      const intact = unit.nodes.every((node, i) => node.isConnected && node.nodeValue === unit.original[i]);
      const result = intact ? spread(unit, message.out, message.links || []) : null;
      if (result) {
        unit.result = result;
        if (cfg.on) show(unit);
      } else {
        if (intact) for (const node of unit.nodes) apart.add(node);
        release(unit, true);
      }
    }
    if (message.i === batch.length - 1) {
      inFlight.delete(message.id);
      pump();
    }
  };

  const detect = () => {
    if (detecting || detectTries >= 8 || !document.body) return;
    let sample = '';
    const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    while (sample.length < 1500 && walker.nextNode()) {
      const node = walker.currentNode;
      const text = node.nodeValue.trim();
      if (text.length > 3 && node.parentElement && !node.parentElement.closest(SKIP)) sample += text + '\n';
    }
    if (sample.length < 20) return; // still loading, the next change tries again
    detecting = true;
    detectTries++;
    post({ k: 'detect', text: sample.slice(0, 1500), lang: document.documentElement.lang || '' });
  };

  const configure = (next) => {
    comics.configure(next);
    detecting = false;
    const changed = next.key !== cfg.key || next.engine !== cfg.engine;
    if (changed) {
      for (const unit of [...units]) release(unit, false);
      near.clear();
      inFlight.clear();
    }
    cfg = next;
    if (!started) return;
    if (cfg.detect) detect();
    if (changed && cfg.src && document.body) collect(document.body);
    if (cfg.on) for (const unit of [...units]) show(unit);
    else for (const unit of units) hide(unit);
    queuePump();
  };

  // A language pack has arrived, so what failed without it gets another try.
  const again = () => {
    comics.again();
    for (const unit of units) if (unit.failed && unit.result === null) { unit.asked = unit.done = unit.failed = false; near.add(unit); }
    queuePump();
  };

  const mutations = new MutationObserver((records) => {
    for (const record of records) {
      if (record.type === 'characterData') {
        const unit = owned.get(record.target);
        if (unit) {
          if (record.target.nodeValue !== expected(unit, unit.nodes.indexOf(record.target))) release(unit, true);
        } else if (record.target.parentElement) markDirty(record.target.parentElement);
        continue;
      }
      for (const node of record.addedNodes) {
        if (node.nodeType === Node.ELEMENT_NODE) { comics.scan(node); markDirty(node); }
        else if (node.nodeType === Node.TEXT_NODE && node.parentElement) markDirty(node.parentElement);
      }
    }
  });

  bridge.onmessage = (event) => {
    let message;
    try { message = JSON.parse(event.data); } catch { return; }
    if (message.k === 'cfg') configure(message);
    else if (message.k === 'tr') receive(message);
    else if (message.k === 'img') comics.receive(message);
    else if (message.k === 'again') again();
  };

  const start = () => {
    if (started) return;
    started = true;
    mutations.observe(document.documentElement, { childList: true, characterData: true, subtree: true });
    addEventListener('scroll', () => {
      const y = scrollY;
      if (y !== lastY) goingDown = y > lastY;
      lastY = y;
    }, { passive: true, capture: true });
    comics.start();
    post({ k: 'hello' });
  };

  if (document.readyState === 'loading') addEventListener('DOMContentLoaded', start, { once: true });
  else start();
  addEventListener('pageshow', (event) => { if (event.persisted) post({ k: 'hello' }); });
})();
