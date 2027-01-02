/* Распознавание доски. P = {W, H, data(RGBA)} */
(function (root) {
  const M = 32, T = 16;
  function lumOf(d, i) { return 0.299 * d[i] + 0.587 * d[i + 1] + 0.114 * d[i + 2]; }

  function findBoard(P, prev) {
    const cw = 220, ch = Math.round(cw * P.H / P.W), d = new Float32Array(cw * ch), k = P.W / cw;
    for (let y = 0; y < ch; y++) for (let x = 0; x < cw; x++) {
      const px = Math.min(P.W - 1, Math.floor((x + 0.5) * k)), py = Math.min(P.H - 1, Math.floor((y + 0.5) * k));
      d[y * cw + x] = lumOf(P.data, (py * P.W + px) * 4);
    }
    const lum = function (x, y) { x = Math.round(x); y = Math.round(y); return (x < 0 || y < 0 || x >= cw || y >= ch) ? 0 : d[y * cw + x]; };
    const v = new Float32Array(64), g0 = new Float32Array(32), g1 = new Float32Array(32);
    function evalAt(x0, y0, size) {
      const cs = size / 8, a = cs * 0.1, z = cs * 0.9;
      let n0 = 0, n1 = 0;
      for (let i = 0; i < 64; i++) {
        const x = x0 + (i & 7) * cs, y = y0 + (i >> 3) * cs;
        const l = (x + a + 0.5) | 0, r = (x + z + 0.5) | 0, t = ((y + a + 0.5) | 0) * cw, u = ((y + z + 0.5) | 0) * cw;
        const p = d[t + l], q = d[t + r], m = d[u + l], n = d[u + r];
        // среднее без самого тёмного и самого светлого угла (фигура или буква не мешают)
        const val = (p + q + m + n - Math.min(p, q, m, n) - Math.max(p, q, m, n)) / 2;
        v[i] = val;
        if (((i >> 3) + (i & 7)) & 1) g1[n1++] = val; else g0[n0++] = val;
      }
      // быстрый отсев мест без шахматного рисунка
      let s0 = 0, s1 = 0;
      for (let i = 0; i < 32; i++) { s0 += g0[i]; s1 += g1[i]; }
      if (Math.abs(s0 - s1) / 32 < 10) return 0;
      g0.sort(); g1.sort();
      const em = g0[16], om = g1[16], diff = Math.abs(em - om) / 255;
      if (diff < 0.06) return 0;
      const tol = Math.min(28, diff * 255 * 0.45);
      let ok = 0;
      for (let i = 0; i < 64; i++) if (Math.abs(v[i] - (((i >> 3) + (i & 7)) & 1 ? om : em)) < tol) ok++;
      return ok / 64 < 0.72 ? 0 : Math.pow(ok / 64, 3) * (0.5 + diff);
    }
    // доска на прежнем месте — не ищем заново
    if (prev) {
      const x = prev.x * cw, y = prev.y * ch, z = prev.w * cw;
      if (x >= -1 && y >= 0 && x + z <= cw + 1 && y + z <= ch - 1 && evalAt(Math.max(0, x), y, Math.min(z, cw - 1)) > 0.4) return prev;
    }
    let best = null, bs = 0;
    const minSide = Math.min(cw, ch);
    for (let sz = 1.0; sz >= 0.42; sz -= 0.02) {
      const size = Math.round(minSide * sz), step = 3;
      for (let y0 = 0; y0 <= ch - size; y0 += step) for (let x0 = 0; x0 <= cw - size; x0 += step) {
        if (y0 + size > ch - 1) continue;
        const s = evalAt(x0, y0, size) * (0.9 + 0.1 * size / minSide);
        if (s > bs) { bs = s; best = [x0, y0, size]; }
      }
    }
    if (!best || bs < 0.28) return null;
    return refine(P, best[0] * k, best[1] * k, best[2] * k);
  }

  // Точная подгонка по линиям между клетками (в пикселях кадра)
  function refine(P, x, y, s) {
    const W = P.W, H = P.H, data = P.data;
    const L = function (px, py) { return lumOf(data, (py * W + px) * 4); };
    function edges(x0, y0, size, vertical) {
      const cs = size / 8;
      let sum = 0;
      for (let l = 1; l < 8; l++) for (let c = 0; c < 8; c++) for (let f = 0; f < 2; f++) {
        const along = (c + (f ? 0.93 : 0.07)) * cs;
        const px = Math.round(vertical ? x0 + l * cs : x0 + along), py = Math.round(vertical ? y0 + along : y0 + l * cs);
        const dx = vertical ? 1 : 0, dy = vertical ? 0 : 1;
        if (px - dx < 0 || py - dy < 0 || px + dx >= W || py + dy >= H) continue;
        sum += Math.min(60, Math.abs(L(px + dx, py + dy) - L(px - dx, py - dy)));
      }
      return sum;
    }
    let best = -1, bx = x, bsz = s, by = y;
    for (let ds = -10; ds <= 10; ds++) for (let dx = -10; dx <= 10; dx++) {
      const nx = x + dx, ns = s + ds;
      if (nx < -1 || nx + ns > W + 1) continue;
      const v = edges(nx, y, ns, true);
      if (v > best) { best = v; bx = nx; bsz = ns; }
    }
    best = -1;
    for (let dy = -12; dy <= 12; dy++) {
      const v = edges(bx, y + dy, bsz, false);
      if (v > best) { best = v; by = y + dy; }
    }
    return { x: bx / W, y: by / H, w: bsz / W, h: bsz / H };
  }

  function median(a) { a.sort(function (p, q) { return p - q; }); return a[a.length >> 1]; }

  function readCell(P, rect, sr, sc) {
    const cs = rect.w * P.W / 8, csy = rect.h * P.H / 8;
    const x0 = rect.x * P.W + sc * cs, y0 = rect.y * P.H + sr * csy;
    const px = new Array(M * M);
    for (let j = 0; j < M; j++) for (let i = 0; i < M; i++) {
      const x = Math.max(0, Math.min(P.W - 1, Math.floor(x0 + (0.03 + 0.94 * (i + 0.5) / M) * cs)));
      const y = Math.max(0, Math.min(P.H - 1, Math.floor(y0 + (0.03 + 0.94 * (j + 0.5) / M) * csy)));
      const o = (y * P.W + x) * 4;
      px[j * M + i] = [P.data[o], P.data[o + 1], P.data[o + 2]];
    }
    const ring = [[], [], []];
    for (let n = 2; n < M - 2; n++) [n, (M - 1) * M + n, n * M, n * M + M - 1].forEach(function (q) {
      if (n < 7 || n > M - 8) return;
      for (let c = 0; c < 3; c++) ring[c].push(px[q][c]);
    });
    const bg = ring.map(median);
    const fg = px.map(function (p) { return Math.max(Math.abs(p[0] - bg[0]), Math.abs(p[1] - bg[1]), Math.abs(p[2] - bg[2])) > 26; });
    // всё, что не достижимо фоном от краёв, — силуэт
    const out = new Uint8Array(M * M), st = [];
    const push = function (q) { if (!out[q] && !fg[q]) { out[q] = 1; st.push(q); } };
    for (let n = 0; n < M; n++) { push(n); push((M - 1) * M + n); push(n * M); push(n * M + M - 1); }
    const near = function (q, f) { if (q % M) f(q - 1); if (q % M < M - 1) f(q + 1); if (q >= M) f(q - M); if (q < M * (M - 1)) f(q + M); };
    while (st.length) near(st.pop(), push);
    const seen = new Uint8Array(M * M);
    let comp = [];
    for (let q = 0; q < M * M; q++) {
      if (out[q] || seen[q]) continue;
      const cur = [q]; seen[q] = 1;
      for (let h = 0; h < cur.length; h++) near(cur[h], function (n) { if (!out[n] && !seen[n]) { seen[n] = 1; cur.push(n); } });
      if (cur.length > comp.length) comp = cur;
    }
    const cell = { bg: bg, piece: null };
    // цветные наложения (стрелки, кружки) вне контура фигуры отрезаем: фигуры чёрно-белые
    const colored = function (q) { const p = px[q]; return Math.max(p[0], p[1], p[2]) - Math.min(p[0], p[1], p[2]) > 40; };
    const lo = new Array(M).fill(M), hi = new Array(M).fill(-1);
    comp.forEach(function (q) { if (!colored(q)) { const x = q % M, y = (q / M) | 0; lo[y] = Math.min(lo[y], x); hi[y] = Math.max(hi[y], x); } });
    const core = comp.filter(function (q) { const x = q % M, y = (q / M) | 0; return !colored(q) || (hi[y] - lo[y] > 5 && x >= lo[y] && x <= hi[y]); });
    // тонкие «хвосты» (обводка стрелки) по краям — тоже не фигура
    const rowN = new Array(M).fill(0);
    core.forEach(function (q) { rowN[(q / M) | 0]++; });
    if (core.length > comp.length * 0.5) comp = core.filter(function (q) { return rowN[(q / M) | 0] > 4; });
    if (comp.length < M * M * 0.09) return cell;
    let white = 0, dark = 0, minX = M, maxX = 0, minY = M, maxY = 0;
    const mask = new Uint8Array(M * M);
    comp.forEach(function (q) {
      const p = px[q], hi = Math.max(p[0], p[1], p[2]), lo = Math.min(p[0], p[1], p[2]);
      if (hi - lo < 45) { if (lo > 228) white++; else if (hi < 112) dark++; }
      mask[q] = 1;
      const x = q % M, y = (q / M) | 0;
      minX = Math.min(minX, x); maxX = Math.max(maxX, x); minY = Math.min(minY, y); maxY = Math.max(maxY, y);
    });
    if ((white + dark) / comp.length < 0.3) return cell;
    const bw = maxX - minX + 1, bh = maxY - minY + 1;
    let m = '';
    for (let j = 0; j < T; j++) for (let i = 0; i < T; i++) {
      const x = minX + Math.floor((i + 0.5) * bw / T), y = minY + Math.floor((j + 0.5) * bh / T);
      m += mask[y * M + x] ? '1' : '0';
    }
    cell.piece = { color: (white / comp.length > 0.2 && white > dark * 0.5) ? 'w' : 'b', shape: { w: bw / M, h: bh / M, m: m } };
    return cell;
  }

  function score(a, b) {
    let i = 0, u = 0;
    for (let q = 0; q < a.m.length; q++) {
      const x = a.m[q] === '1', y = b.m[q] === '1';
      if (x && y) i++;
      if (x || y) u++;
    }
    return i / u - 0.6 * (Math.abs(a.w - b.w) + Math.abs(a.h - b.h));
  }

  function classify(shape, lists) {
    let type = null, best = -9;
    lists.forEach(function (list) {
      (list || []).forEach(function (t) { const s = score(shape, t); if (s > best) { best = s; type = t.t; } });
    });
    return { type: type, score: best };
  }

  function isStartOccupancy(cells) {
    for (let r = 0; r < 8; r++) for (let c = 0; c < 8; c++) if (!!cells[r][c].piece !== (r < 2 || r > 5)) return false;
    const col = function (r) { return cells[r].every(function (x) { return x.piece.color === cells[r][0].piece.color; }); };
    return col(0) && col(1) && col(6) && col(7) && cells[0][0].piece.color !== cells[7][0].piece.color;
  }

  function learn(cells) {
    const blackBottom = cells[7][0].piece.color === 'b';
    const back = blackBottom ? 'rnbkqbnr' : 'rnbqkbnr';
    const out = [];
    for (let c = 0; c < 8; c++) [[0, back[c]], [1, 'p'], [6, 'p'], [7, back[c]]].forEach(function (a) {
      const s = cells[a[0]][c].piece.shape;
      out.push({ t: a[1], w: s.w, h: s.h, m: s.m });
    });
    return out;
  }

  function readBoard(P, rect, learned) {
    const cells = [];
    for (let r = 0; r < 8; r++) { cells.push([]); for (let c = 0; c < 8; c++) cells[r].push(readCell(P, rect, r, c)); }
    const start = isStartOccupancy(cells);
    if (start) learned = learn(cells);
    let unsure = 0;
    cells.forEach(function (row) {
      row.forEach(function (cell) {
        if (!cell.piece) return;
        const r = classify(cell.piece.shape, [learned, root.PIECE_TEMPLATES]);
        cell.piece.type = r.type; cell.piece.score = r.score;
        if (r.score < 0.6) unsure++;
      });
    });
    // подсвеченные клетки = фон не похож на обычный цвет своей клетки
    const usual = [0, 1].map(function (par) {
      return [0, 1, 2].map(function (ch) {
        const a = [];
        for (let r = 0; r < 8; r++) for (let c = 0; c < 8; c++) if ((r + c) % 2 === par) a.push(cells[r][c].bg[ch]);
        return median(a);
      });
    });
    const marks = [];
    for (let r = 0; r < 8; r++) for (let c = 0; c < 8; c++) {
      const bg = cells[r][c].bg, u = usual[(r + c) % 2];
      if (Math.max(Math.abs(bg[0] - u[0]), Math.abs(bg[1] - u[1]), Math.abs(bg[2] - u[2])) > 35) marks.push([r, c]);
    }
    return { cells: cells, marks: marks, unsure: unsure, start: start, learned: learned };
  }

  // Кто играет снизу. flip = true: вы чёрными
  function chooseFlip(cells, flip, locked) {
    const n = { w: 0, b: 0 }, sum = { w: 0, b: 0 }, bot = { w: 0, b: 0 }, top = { w: 0, b: 0 };
    for (let r = 0; r < 8; r++) for (let c = 0; c < 8; c++) {
      const p = cells[r][c].piece;
      if (!p) continue;
      n[p.color]++; sum[p.color] += r;
      if (r > 5) bot[p.color]++;
      if (r < 2) top[p.color]++;
    }
    if (bot.b >= 10 && top.w >= 10) return { flip: true, locked: true };
    if (bot.w >= 10 && top.b >= 10) return { flip: false, locked: true };
    if (locked || !n.w || !n.b) return { flip: flip, locked: locked };
    const diff = sum.b / n.b - sum.w / n.w;
    if (Math.abs(diff) < 0.6) return { flip: flip, locked: false };
    return { flip: diff > 0, locked: Math.abs(diff) > 1 };
  }

  function fenBoard(cells, flip) {
    const rows = [];
    for (let rank = 7; rank >= 0; rank--) {
      let row = '', empty = 0;
      for (let f = 0; f < 8; f++) {
        const p = cells[flip ? rank : 7 - rank][flip ? 7 - f : f].piece;
        if (!p) { empty++; continue; }
        if (empty) { row += empty; empty = 0; }
        row += p.color === 'w' ? p.type.toUpperCase() : p.type;
      }
      rows.push(row + (empty || ''));
    }
    return rows.join('/');
  }

  // Чей ход, по подсветке последнего хода: пустая клетка «откуда» + фигура «куда»
  function turnFromMarks(cells, marks, flip) {
    const sq = function (m) { return { f: flip ? 7 - m[1] : m[1], r: flip ? m[0] : 7 - m[0], p: cells[m[0]][m[1]].piece }; };
    const all = marks.map(sq), movers = {};
    all.filter(function (e) { return !e.p; }).forEach(function (e) {
      all.filter(function (t) { return t.p; }).forEach(function (t) {
        const df = t.f - e.f, dr = t.r - e.r, ax = Math.abs(df), ay = Math.abs(dr), ty = t.p.type;
        const fwd = t.p.color === 'w' ? 1 : -1, last = t.p.color === 'w' ? 7 : 0;
        let ok = false;
        if (ty === 'p') ok = (dr === fwd && ax <= 1) || (df === 0 && dr === 2 * fwd && e.r === (fwd > 0 ? 1 : 6));
        else if (ty === 'n') ok = ax * ay === 2;
        else if (ty === 'k') ok = (ax <= 1 && ay <= 1) || (ay === 0 && ax >= 2 && e.f === 4);
        else ok = (ty !== 'r' && ax === ay) || (ty !== 'b' && ax * ay === 0);
        if (!ok && ty !== 'p' && ty !== 'k' && t.r === last && dr === fwd && ax <= 1) ok = true;
        if (ok) movers[t.p.color] = true;
      });
    });
    const k = Object.keys(movers);
    return k.length === 1 ? (k[0] === 'w' ? 'b' : 'w') : null;
  }

  root.Vision = { findBoard: findBoard, readCell: readCell, readBoard: readBoard, chooseFlip: chooseFlip, fenBoard: fenBoard, turnFromMarks: turnFromMarks };
})(typeof window !== 'undefined' ? window : globalThis);
