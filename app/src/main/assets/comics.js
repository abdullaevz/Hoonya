// Finds comic pages among the pictures of a site, asks the app to translate them one part
// after another, the nearest first, and lays the finished patches over them. The patches sit inside the page and scroll with it.
const createComics = (post, isGoingDown, onProgress) => {
  const PART_RATIO = 1.5; // tall strips are handled in parts about this many times their width
  const pages = new Map(); // img -> { src, parts, layer }
  let cfg = { img: false, imgKey: '', flight: 1 };
  const active = new Map(); // request id -> { id, page, part, share }
  let nextId = 1;
  let timer = 0;
  const RETRY_AFTER = [6000, 25000, 60000]; // a picture that failed is asked for this often again, and less and less

  const isComic = (img) => {
    if (!img.isConnected || !img.complete || img.naturalWidth < 300) return false;
    const box = img.getBoundingClientRect();
    if (box.width < 240 || box.width < innerWidth * 0.55) return false;
    // A webtoon slice can be very flat, but then it fills the whole width.
    return box.height >= 150 || (box.height >= 20 && box.width >= innerWidth * 0.9);
  };

  const drop = (img) => {
    const page = pages.get(img);
    if (!page) return;
    if (page.layer) page.layer.remove();
    for (const request of [...active.values()]) {
      if (request.page === page) { active.delete(request.id); post({ k: 'stop', id: request.id }); }
    }
    pages.delete(img);
    sizes.unobserve(img);
    onProgress();
  };

  const consider = (img) => {
    const known = pages.get(img);
    if (known && known.src === img.currentSrc && img.isConnected) return;
    drop(img);
    if (!isComic(img)) return;
    const ratio = img.naturalHeight / img.naturalWidth;
    const count = ratio <= 2 ? 1 : Math.ceil(ratio / PART_RATIO);
    const parts = Array.from({ length: count }, (_, i) => ({ top: i / count, bottom: (i + 1) / count, asked: false, done: false, tries: 0, trouble: '', got: 0 }));
    pages.set(img, { img, src: img.currentSrc, parts, layer: null });
    sizes.observe(img);
    onProgress();
    schedule();
  };

  const scan = (root) => {
    if (root.tagName === 'IMG') consider(root);
    else if (root.querySelectorAll) root.querySelectorAll('img').forEach(consider);
  };

  // The picture itself, without its padding and borders, and without the bars object-fit leaves.
  const pictureBox = (img) => {
    const box = img.getBoundingClientRect();
    const style = getComputedStyle(img);
    const edge = (side) => parseFloat(style[`border${side}Width`]) + parseFloat(style[`padding${side}`]);
    let left = box.left + edge('Left');
    let top = box.top + edge('Top');
    let width = box.width - edge('Left') - edge('Right');
    let height = box.height - edge('Top') - edge('Bottom');
    if (style.objectFit === 'contain' || style.objectFit === 'scale-down') {
      const scale = Math.min(width / img.naturalWidth, height / img.naturalHeight);
      left += (width - img.naturalWidth * scale) / 2;
      top += (height - img.naturalHeight * scale) / 2;
      width = img.naturalWidth * scale;
      height = img.naturalHeight * scale;
    }
    return { left, top, width, height };
  };

  const place = (page) => {
    if (!page.layer) return;
    const want = pictureBox(page.img);
    const style = page.layer.style;
    const now = page.layer.getBoundingClientRect();
    const left = (parseFloat(style.left) || 0) + want.left - now.left;
    const top = (parseFloat(style.top) || 0) + want.top - now.top;
    if (Math.abs(want.left - now.left) > 0.3) style.left = `${left}px`;
    if (Math.abs(want.top - now.top) > 0.3) style.top = `${top}px`;
    if (Math.abs(want.width - now.width) > 0.3) style.width = `${want.width}px`;
    if (Math.abs(want.height - now.height) > 0.3) style.height = `${want.height}px`;
  };

  const placeAll = () => { for (const page of pages.values()) place(page); };
  // A picture can be too small at first, because the page or the window is not laid out yet.
  const sizes = new ResizeObserver(() => { document.querySelectorAll('img').forEach(consider); placeAll(); schedule(); });

  const layerOf = (page) => {
    if (!page.layer) {
      page.layer = document.createElement('div');
      page.layer.style.cssText = 'position:absolute;left:0;top:0;margin:0;padding:0;border:0;' +
        'pointer-events:none;z-index:1;max-width:none;max-height:none';
      page.layer.setAttribute('aria-hidden', 'true');
    }
    if (page.layer.parentNode !== page.img.parentNode) page.img.after(page.layer);
    page.layer.style.display = cfg.img ? 'block' : 'none';
    place(page);
    return page.layer;
  };

  // Slices of one strip touch each other and are equally wide.
  const touching = (page, side) => {
    const box = page.img.getBoundingClientRect();
    for (const other of pages.values()) {
      if (other === page) continue;
      const near = other.img.getBoundingClientRect();
      const gap = side === 'above' ? box.top - near.bottom : near.top - box.bottom;
      if (Math.abs(gap) < 2 && Math.abs(near.width - box.width) < 1 && Math.abs(near.left - box.left) < 1) return other.src;
    }
    return null;
  };

  // The picture right below that is still loading. The app can already fetch it for a cut balloon.
  const loadingBelow = (page) => {
    const all = [...document.images];
    const next = all[all.indexOf(page.img) + 1];
    if (!next || next.complete) return null;
    const box = page.img.getBoundingClientRect();
    const near = next.getBoundingClientRect();
    if (Math.abs(near.top - box.bottom) > 2 || Math.abs(near.left - box.left) > 1) return null;
    return next.currentSrc || next.src || null;
  };

  // Pages arrive in any order. While one on the screen is still loading, those after it must not
  // take its place. A picture that never arrives holds the others up for a few seconds only.
  const firstSeen = new WeakMap();
  const isLoadingBefore = (page) => {
    for (const img of document.images) {
      if (img === page.img) return false;
      if (img.complete || pages.has(img)) continue;
      const box = img.getBoundingClientRect();
      if (box.bottom < 0 || box.top > innerHeight) continue;
      const parent = img.parentElement;
      const isPage = box.width >= innerWidth * 0.55 || [...pages.keys()].some((other) => other.parentElement === parent ||
        (other.parentElement && parent && other.parentElement.parentElement === parent.parentElement));
      if (!isPage) continue;
      if (!firstSeen.has(img)) firstSeen.set(img, performance.now());
      if (performance.now() - firstSeen.get(img) < 4000) return true;
    }
    return false;
  };

  const schedule = () => {
    if (!timer) timer = setTimeout(() => { timer = 0; pump(); }, 60);
  };

  // How far a part is from the screen, 0 for on it. What the reader moves away from counts more.
  const distanceOf = (page, part) => {
    const box = page.img.getBoundingClientRect();
    if (!box.height) return Infinity;
    const top = box.top + box.height * part.top;
    const bottom = box.top + box.height * part.bottom;
    if (bottom > 0 && top < innerHeight) return 0;
    const below = top >= innerHeight;
    const gap = below ? top - innerHeight : -bottom;
    return 1 + (below === isGoingDown() ? gap : gap * 3);
  };

  // The part to translate next, leaving out [except]. Of several on the screen it is the topmost.
  const nearest = (except) => {
    let best = null;
    for (const [img, page] of pages) {
      if (!img.isConnected) { drop(img); continue; }
      for (const part of page.parts) {
        if (part.asked || part === except) continue;
        const score = distanceOf(page, part);
        if (score === Infinity) continue;
        const top = page.img.getBoundingClientRect().top + part.top;
        if (!best || score < best.score || (score === best.score && top < best.top)) best = { page, part, score, top };
      }
    }
    return best;
  };

  const stop = (request) => {
    active.delete(request.id);
    request.part.asked = false;
    post({ k: 'stop', id: request.id });
  };

  // Tells the app where its pages are now, so it reads and sends the one on the screen first.
  let lastView = '';
  const reportView = () => {
    if (cfg.flight === 1 || !active.size) return;
    const ids = {};
    for (const request of active.values()) ids[request.id] = farOf(distanceOf(request.page, request.part));
    const view = JSON.stringify(ids);
    if (view !== lastView) { lastView = view; post({ k: 'view', ids }); }
  };
  const farOf = (distance) => (distance === Infinity ? 1000000 : Math.ceil(distance / 50));

  const pump = () => {
    if (!cfg.img) return;
    reportView();
    placeAll();
    for (;;) {
      const best = nearest(null);
      if (!best) return;
      if (isLoadingBefore(best.page)) { setTimeout(schedule, 250); return; }
      // One place stays free for a page the reader jumps to. If even that is taken, the farthest gives way.
      const limit = cfg.flight > 1 && best.score > 0 ? cfg.flight - 1 : cfg.flight;
      if (active.size >= limit) {
        if (cfg.flight === 1 || best.score > 0) return;
        const far = [...active.values()].filter((request) => !request.share)
          .map((request) => ({ request, distance: distanceOf(request.page, request.part) }))
          .sort((a, b) => b.distance - a.distance)[0];
        if (!far || far.distance < innerHeight) return;
        stop(far.request);
      }
      best.part.asked = true;
      const request = { id: nextId++, page: best.page, part: best.part, share: 0 };
      active.set(request.id, request);
      ask(request);
    }
  };

  const describe = ({ page, part }) => ({
    url: page.src, top: part.top, bottom: part.bottom, ratio: page.img.naturalHeight / page.img.naturalWidth,
    above: part.top === 0 ? touching(page, 'above') : null,
    below: part.bottom === 1 ? touching(page, 'below') || loadingBelow(page) : null,
  });

  // How many parts come before this one on the web page.
  const placeOf = ({ page, part }) => {
    let count = page.parts.indexOf(part);
    for (const img of document.images) {
      if (img === page.img) break;
      const other = pages.get(img);
      if (other) count += other.parts.length;
    }
    return count;
  };

  // The app reads the part after this one while it translates this one.
  const ask = (request) => {
    // With several requests at a time the next part has already been asked for.
    const next = cfg.flight === 1 ? nearest(request.part) : null;
    post({
      k: 'img', id: request.id, key: cfg.imgKey, far: farOf(distanceOf(request.page, request.part)), place: placeOf(request), ...describe(request),
      next: next && describe(next),
    });
  };

  // Used when the app cannot load the address itself. The browser refuses this for other sites' pictures.
  const sendPixels = (page) => {
    try {
      const canvas = document.createElement('canvas');
      canvas.width = page.img.naturalWidth;
      canvas.height = page.img.naturalHeight;
      canvas.getContext('2d').drawImage(page.img, 0, 0);
      const data = canvas.toDataURL('image/jpeg', 0.92).split(',')[1];
      if (!data) return false;
      post({ k: 'px', url: page.src, data });
      return true;
    } catch { return false; }
  };

  const receive = async (message) => {
    const request = active.get(message.id);
    if (!request) return;
    const { page, part } = request;
    const key = cfg.imgKey;
    if (message.failed && !page.sentPixels) {
      page.sentPixels = true;
      if (sendPixels(page)) { ask(request); return; }
    }
    if (message.more) request.share = message.share;
    else {
      active.delete(request.id);
      if (message.failed && part.tries < RETRY_AFTER.length) {
        setTimeout(() => {
          if (pages.get(page.img) !== page || cfg.imgKey !== key) return;
          part.asked = false;
          schedule();
        }, RETRY_AFTER[part.tries++]);
      } else if (message.failed) part.trouble = 'load';
      else if (message.unknown) part.trouble = 'lang';
      // Nobody could translate some of its balloons. It can be asked for again later, see [again].
      else if (message.got < 1) { part.trouble = 'gap'; part.got = message.got; }
      else part.done = true;
      schedule();
    }
    onProgress();
    for (const patch of message.patches || []) {
      const bytes = Uint8Array.from(atob(patch.png), (char) => char.charCodeAt(0));
      const picture = await createImageBitmap(new Blob([bytes], { type: 'image/png' }));
      if (pages.get(page.img) !== page || cfg.imgKey !== key) return;
      const canvas = document.createElement('canvas');
      canvas.width = picture.width;
      canvas.height = picture.height;
      canvas.getContext('2d').drawImage(picture, 0, 0);
      picture.close();
      canvas.style.cssText = `position:absolute;left:${patch.x * 100}%;top:${patch.y * 100}%;` +
        `width:${patch.w * 100}%;height:${patch.h * 100}%;margin:0;padding:0;border:0;max-width:none;max-height:none`;
      layerOf(page).append(canvas);
    }
  };

  const configure = (next) => {
    if (next.imgKey !== cfg.imgKey) {
      for (const page of pages.values()) {
        if (page.layer) page.layer.remove();
        page.layer = null;
        page.parts.forEach((part) => { part.asked = false; part.done = false; part.tries = 0; part.trouble = ''; });
      }
      active.clear();
    }
    cfg = next;
    for (const page of pages.values()) if (page.layer) page.layer.style.display = cfg.img ? 'block' : 'none';
    onProgress();
    schedule();
  };

  // A way to translate has come back. Only pages with gaps start over, the others keep their balloons.
  const again = () => {
    for (const page of pages.values()) {
      if (!page.parts.some((part) => part.trouble === 'gap')) continue;
      for (const request of [...active.values()]) if (request.page === page) stop(request);
      if (page.layer) page.layer.remove();
      page.layer = null;
      page.parts.forEach((part) => { part.asked = false; part.done = false; part.tries = 0; part.trouble = ''; });
    }
    onProgress();
    schedule();
  };

  // Pictures the browser itself could not load, if they stand where the comic is.
  const broken = () => {
    const lost = [...document.images].filter((img) => img.complete && !img.naturalWidth && /^http/.test(img.currentSrc || img.src));
    if (!lost.length) return 0;
    const rowOf = (img) => (img.parentElement && img.parentElement.children.length > 1 ? img.parentElement : img.parentElement && img.parentElement.parentElement);
    const rows = new Set([...pages.keys()].map(rowOf));
    return lost.filter((img) => rows.has(rowOf(img)) || (!pages.size && lost.filter((other) => rowOf(other) === rowOf(img)).length >= 3)).length;
  };

  // Every part of every comic picture that has loaded, also far below the screen. [trouble] tells why
  // nothing at all was translated, once there is nothing left to try.
  const count = () => {
    let done = 0;
    let total = 0;
    if (!cfg.img) return { done, total, pics: 0, trouble: '' };
    const troubles = { load: broken(), lang: 0, gap: 0 };
    let isWaiting = false;
    let isShown = false;
    const shares = new Map([...active.values()].map((request) => [request.part, request.share]));
    for (const page of pages.values()) {
      if (!page.img.isConnected || !page.img.getBoundingClientRect().height) continue;
      if (page.layer) isShown = true;
      for (const part of page.parts) {
        total++;
        if (part.trouble) troubles[part.trouble]++;
        else if (!part.done) isWaiting = true;
        if (part.done) done++;
        else if (part.trouble === 'gap') done += part.got;
        else done += Math.min(shares.get(part) || 0, 0.95);
      }
    }
    const pics = total;
    const isStuck = !isWaiting && !isShown && document.readyState === 'complete' && troubles.load + troubles.lang > 0;
    return { done, total: total + broken(), pics, trouble: !isStuck ? '' : troubles.load >= troubles.lang ? 'load' : 'lang' };
  };

  const start = () => {
    // The load of a picture is announced to the document, never to the window.
    document.addEventListener('load', (event) => { if (event.target.tagName === 'IMG') { consider(event.target); placeAll(); } }, true);
    document.addEventListener('error', (event) => { if (event.target.tagName === 'IMG') onProgress(); }, true);
    addEventListener('load', onProgress);
    addEventListener('scroll', schedule, { passive: true, capture: true });
    if (document.body) sizes.observe(document.body);
    scan(document);
  };

  return { start, scan, configure, receive, again, count };
};
