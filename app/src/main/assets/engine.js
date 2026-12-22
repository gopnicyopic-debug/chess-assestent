// engine.js — обёртка Stockfish WASM (MultiPV=3, ELO 100..3200)
window.ChessEngine = (function () {
  const URL = 'https://cdn.jsdelivr.net/npm/stockfish@16.0.0/src/stockfish-nnue-16-single.js';
  let worker = null;
  let ready = false;
  let pending = null;

  async function init() {
    const base = URL.slice(0, URL.lastIndexOf('/') + 1);
    const txt = await (await fetch(URL)).text();
    const pre = `var Module={locateFile:function(f){return '${base}'+f;}};\n`;
    worker = new Worker(URL.createObjectURL(new Blob([pre + txt], { type: 'application/javascript' })));
    worker.onmessage = (e) => {
      const d = typeof e.data === 'string' ? e.data : Array.isArray(e.data) ? e.data.join('\n') : '';
      d.split('\n').forEach(onLine);
    };
    worker.postMessage('uci');
    worker.postMessage('setoption name MultiPV value 3');
    worker.postMessage('isready');
    await new Promise((res) => {
      const t = setInterval(() => { if (ready) { clearInterval(t); res(); } }, 50);
    });
  }

  function onLine(line) {
    if (line.includes('uciok') || line.includes('readyok')) { ready = true; return; }
    if (!pending) return;
    if (line.startsWith('info') && line.includes(' multipv ')) {
      const mMulti = line.match(/ multipv (\d+)/);
      const mScore = line.match(/score (cp|mate) (-?\d+)/);
      const mPv = line.match(/ pv (.+)$/);
      if (mMulti && mScore && mPv) {
        const idx = parseInt(mMulti[1], 10);
        const type = mScore[1];
        let val = parseInt(mScore[2], 10);
        const pv = mPv[1].trim().split(/\s+/);
        pending.candidates[idx] = {
          move: pv[0],
          pv,
          eval: type === 'cp' ? val / 100 : (val > 0 ? 99 : -99),
          type,
        };
      }
    }
    if (line.startsWith('bestmove') && pending) {
      const cb = pending; pending = null; cb.resolve(cb.candidates);
    }
  }

  function setElo(elo) {
    elo = parseInt(elo, 10);
    if (elo >= 1320) {
      worker.postMessage('setoption name UCI_LimitStrength value true');
      worker.postMessage(`setoption name UCI_Elo value ${Math.min(elo, 3190)}`);
      worker.postMessage('setoption name Skill Level value 20');
    } else {
      worker.postMessage('setoption name UCI_LimitStrength value false');
      worker.postMessage(`setoption name Skill Level value ${Math.max(1, Math.round(elo / 66))}`);
    }
  }

  function analyze(fen, elo, depth = 15) {
    return new Promise((res) => {
      if (!ready) { res(null); return; }
      setElo(elo);
      pending = { resolve: res, candidates: {} };
      worker.postMessage('position fen ' + fen);
      const d = elo < 1320 ? Math.max(1, Math.round(elo / 200)) : depth;
      worker.postMessage(`go depth ${d}`);
      setTimeout(() => { if (pending) { pending = null; res(null); } }, 6000);
    });
  }

  return { init, analyze };
})();