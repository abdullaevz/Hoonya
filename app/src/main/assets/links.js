// A sentence is translated whole, links included. This finds where each link belongs in the result.
// `parts` are the pieces of the original sentence in page order: { link, text, out }, where `out`
// is the translation of the link text alone. Returns one string per part, or null when there is
// not enough text to give every link at least one word.
const placeLinks = (sentence, parts, target) => {
  const spaced = target !== 'ja' && target !== 'zh';
  // Turkish needs its own lowercase rules, and they also keep the text length unchanged.
  const lower = (text) => text.toLocaleLowerCase(target === 'tr' ? 'tr' : 'en');
  const inText = lower(sentence);
  const isLetter = (char) => char !== undefined && /[\p{L}\p{N}]/u.test(char);
  const wordEnd = (at) => {
    while (spaced && at < sentence.length && isLetter(sentence[at])) at++;
    return at;
  };
  const findWord = (word, from) => {
    if (!word) return -1;
    let at = inText.indexOf(word, from);
    while (spaced && at > 0 && isLetter(sentence[at - 1])) at = inText.indexOf(word, at + 1);
    return at;
  };

  const total = parts.reduce((sum, part) => sum + part.text.length, 0) || 1;
  let before = 0;
  const links = [];
  for (const part of parts) {
    if (part.link) links.push({ part, share: before / total, start: -1, end: -1 });
    before += part.text.length;
  }

  // First the links whose own translation appears in the sentence, whole or with another ending.
  let cursor = 0;
  for (const link of links) {
    const own = lower(link.part.out || '').replace(/^[^\p{L}\p{N}]+|[^\p{L}\p{N}]+$/gu, '');
    let start = findWord(own, cursor);
    let length = own.length;
    if (start < 0 && spaced && own.length >= 5) {
      length = Math.max(4, Math.ceil(own.length * 0.7));
      start = findWord(own.slice(0, length), cursor);
    }
    if (start < 0) continue;
    link.start = start;
    link.end = cursor = wordEnd(start + length);
  }

  // The rest go to the words standing at about the same place as in the original.
  const words = [...sentence.matchAll(spaced ? /[\p{L}\p{N}][^\s]*/gu : /[\p{L}\p{N}]/gu)].map((match) => {
    const text = match[0].replace(/[^\p{L}\p{N}]+$/u, '');
    return { start: match.index, end: match.index + text.length };
  });
  for (let i = 0; i < links.length; i++) {
    const link = links[i];
    if (link.start >= 0) continue;
    const from = i ? links[i - 1].end : 0;
    let next = i + 1;
    while (next < links.length && links[next].start < 0) next++;
    const to = next < links.length ? links[next].start : sentence.length;
    const free = words.filter((word) => word.start >= from && word.end <= to);
    const last = free.length - (next - i); // leaves one word for each link still waiting
    if (last < 0) return null;
    const wantedAt = link.share * sentence.length;
    let first = 0;
    for (let w = 1; w <= last; w++) {
      if (Math.abs(free[w].start - wantedAt) < Math.abs(free[first].start - wantedAt)) first = w;
    }
    const own = link.part.out || link.part.text;
    const count = Math.max(1, spaced ? own.trim().split(/\s+/).length : own.length);
    link.start = free[first].start;
    link.end = free[Math.min(last, first + count - 1)].end;
  }

  const result = [];
  let at = 0;
  let nextLink = 0;
  parts.forEach((part, i) => {
    if (part.link) {
      const { end } = links[nextLink++];
      // Words with no text part to go to, at either edge or between touching links, join the link.
      const stop = i === parts.length - 1 ? sentence.length : end;
      result.push(sentence.slice(at, stop));
      at = stop;
    } else {
      const end = nextLink < links.length ? links[nextLink].start : sentence.length;
      result.push(sentence.slice(at, end));
      at = end;
    }
  });
  return result;
};
