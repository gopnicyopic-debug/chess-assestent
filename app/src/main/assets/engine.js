// Local Stockfish bridge. No CDN, network fetch, or remote Worker fallback.
window.ChessEngine = (function () {
  let ready = false;
  let active = null;
  let queued = null;

  function init() {
    if (!window.NativeEngine) return Promise.reject(new Error('Встроенный Stockfish недоступен'));
    return new Promise(function (resolve, reject) {
      const timer = setTimeout(function () {
        NativeEngine.stop();
        reject(new Error('Stockfish UCI timeout'));
      }, 20000);
      window.onNativeLine = function (line) {
        if (line === 'uciok') {
          clearTimeout(timer);
          ready = true;
          NativeEngine.send('setoption name Threads value 2');
          NativeEngine.send('setoption name Hash value 64');
          NativeEngine.send('setoption name MultiPV value 3');
          resolve(true);
        }
        if (active && line.indexOf('bestmove') === 0) finish(active);
      };
      if (!NativeEngine.start()) {
        clearTimeout(timer);
        reject(new Error('Не удалось запустить Stockfish'));
        return;
      }
      NativeEngine.send('uci');
    });
  }

  function finish(req) {
    if (active !== req) return;
    clearTimeout(req.timer);
    active = null;
    req.resolve(req.cancelled ? null : req.moves);
    if (queued) {
      const next = queued;
      queued = null;
      run(next);
    }
  }

  function run(req) {
    if (!ready) { req.resolve(null); return; }
    active = req;
    NativeEngine.send('position fen ' + req.fen);
    NativeEngine.send('go depth ' + req.depth);
    req.timer = setTimeout(function () {
      if (active === req) NativeEngine.send('stop');
      req.timer = setTimeout(function () { if (active === req) finish(req); }, 1500);
    }, 20000);
  }

  function analyze(fen, elo, depth) {
    return new Promise(function (resolve) {
      if (!ready) { resolve(null); return; }
      const req = { fen: fen, elo: elo, depth: Math.max(8, Math.min(30, depth || 20)), resolve: resolve, moves: [], cancelled: false };
      if (active) {
        if (queued) queued.resolve(null);
        queued = req;
        active.cancelled = true;
        NativeEngine.send('stop');
      } else run(req);
    });
  }

  function stop() {
    if (active) { active.cancelled = true; NativeEngine.send('stop'); }
    if (queued) { queued.resolve(null); queued = null; }
  }

  return { init: init, analyze: analyze, stop: stop };
})();
