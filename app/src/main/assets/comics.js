// Finds comic pages among the pictures of a site, asks the app to translate them one part
// after another, the nearest first, and lays the finished patches over them. The patches sit inside the page and scroll with it.
const createComics = (post, isGoingDown, onProgress) => {
  const PART_RATIO = 1.5; // tall strips are handled in parts about this many times their width
  const pages = new Map(); // img -> { src, parts, layer }
  let cfg = { img: false, imgKey: '' };
  let current = null;
  let nextId = 1;
  let timer = 0;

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
    if (current && current.page === page) current = null;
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
    const parts = Array.from({ length: count }, (_, i) => ({ top: i / count, bottom: (i + 1) / count, asked: false, done: false }));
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

  // A balloon can continue in the slice below. If that one is still loading, it is worth a short wait.
  const mustWait = (page) => {
    const all = [...document.images];
    const next = all[all.indexOf(page.img) + 1];
    if (!next || next.complete) return false;
    const box = page.img.getBoundingClientRect();
    const near = next.getBoundingClientRect();
    if (Math.abs(near.top - box.bottom) > 2 || Math.abs(near.left - box.left) > 1) return false;
    if (!page.waitUntil) {
      page.waitUntil = performance.now() + 3000;
      setTimeout(schedule, 3050);
    }
    return performance.now() < page.waitUntil;
  };

  const schedule = () => {
    if (!timer) timer = setTimeout(() => { timer = 0; pump(); }, 60);
  };

  // The part to translate next, leaving out [except].
  const nearest = (except) => {
    let best = null;
    for (const [img, page] of pages) {
      if (!img.isConnected) { drop(img); continue; }
      const box = img.getBoundingClientRect();
      if (!box.height) continue;
      for (const part of page.parts) {
        if (part.asked || part === except || (part.bottom === 1 && mustWait(page))) continue;
        const top = box.top + box.height * part.top;
        const bottom = box.top + box.height * part.bottom;
        const below = top > innerHeight;
        const gap = bottom >= 0 && !below ? 0 : (below ? top - innerHeight : -bottom);
        const score = gap === 0 ? 0 : (below === isGoingDown() ? gap : gap * 3);
        if (!best || score < best.score) best = { page, part, score };
      }
    }
    return best;
  };

  const pump = () => {
    if (!cfg.img || current) return;
    const best = nearest(null);
    if (!best) return;
    placeAll();
    best.part.asked = true;
    current = { id: nextId++, page: best.page, part: best.part };
    ask();
  };

  const describe = ({ page, part }) => ({
    url: page.src, top: part.top, bottom: part.bottom,
    above: part.top === 0 ? touching(page, 'above') : null,
    below: part.bottom === 1 ? touching(page, 'below') : null,
  });

  // The app reads the part after this one while it translates this one.
  const ask = () => {
    const next = nearest(current.part);
    post({ k: 'img', id: current.id, key: cfg.imgKey, ...describe(current), next: next && describe(next) });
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
    if (!current || message.id !== current.id) return;
    const { page, part } = current;
    const key = cfg.imgKey;
    if (message.failed && !page.sentPixels) {
      page.sentPixels = true;
      if (sendPixels(page)) { ask(); return; }
    }
    if (message.more) current.share = message.share;
    else {
      part.done = true;
      current = null;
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
        page.parts.forEach((part) => { part.asked = false; part.done = false; });
      }
      current = null;
    }
    cfg = next;
    for (const page of pages.values()) if (page.layer) page.layer.style.display = cfg.img ? 'block' : 'none';
    onProgress();
    schedule();
  };

  // Every part of every comic picture that has loaded, also far below the screen.
  const count = () => {
    let done = 0;
    let total = 0;
    if (!cfg.img) return { done, total };
    for (const page of pages.values()) {
      if (!page.img.isConnected || !page.img.getBoundingClientRect().height) continue;
      for (const part of page.parts) {
        total++;
        if (part.done) done++;
        else if (current && current.part === part) done += Math.min(current.share || 0, 0.95);
      }
    }
    return { done, total };
  };

  const start = () => {
    addEventListener('load', (event) => { if (event.target.tagName === 'IMG') { consider(event.target); placeAll(); } }, true);
    addEventListener('scroll', schedule, { passive: true, capture: true });
    if (document.body) sizes.observe(document.body);
    scan(document);
  };

  return { start, scan, configure, receive, count };
};
