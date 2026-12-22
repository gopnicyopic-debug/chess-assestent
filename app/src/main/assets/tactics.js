// tactics.js — простые факты позиции для объяснения хода
window.Tactics = (function () {
  const VALUES = { p: 1, n: 3, b: 3, r: 5, q: 9, k: 100 };
  const NAME_RU = { p: 'пешка', n: 'конь', b: 'слон', r: 'ладья', q: 'ферзь', k: 'король' };

  function hangingPieces(game) {
    // Свои фигуры, атакованные соперником и не защищённые
    const out = [];
    const my = game.turn();
    const enemy = my === 'w' ? 'b' : 'w';
    const board = game.board();
    for (let r = 0; r < 8; r++) for (let c = 0; c < 8; c++) {
      const sq = board[r][c];
      if (!sq || sq.color !== my) continue;
      const name = 'abcdefgh'[c] + (8 - r);
      // атакует ли соперник эту клетку и защищена ли она
      const attackedByEnemy = isAttacked(game, name, enemy);
      const defendedByMe = isAttacked(game, name, my, true);
      if (attackedByEnemy && !defendedByMe) {
        out.push({ sq: name, piece: NAME_RU[sq.type], value: VALUES[sq.type] });
      }
    }
    return out;
  }

  function isAttacked(game, square, byColor, excludePieceItself = false) {
    // Используем chess.js: генерируем ходы для всех фигур byColor и смотрим, бьют ли они square
    const fen = game.fen();
    const board = game.board();
    // простая эвристика через moves({square})
    let moves = game.moves({ verbose: true });
    return moves.some(m => m.color === byColor && m.to === square &&
      (!excludePieceItself || m.from !== square));
  }

  function givesCheck(game, move) {
    game.move(move);
    const inCheck = game.in_check();
    game.undo();
    return inCheck;
  }

  function isForkAfter(game, move) {
    // Двойное нападение: после хода фигура атакует ≥2 ценные цели
    game.move(move);
    const sq = move.to;
    const color = move.color;
    const targets = game.moves({ verbose: true })
      .filter(m => m.from === sq && m.color === color && m.captured)
      .map(m => m.to);
    const unique = [...new Set(targets)];
    game.undo();
    return unique.length >= 2 ? unique : null;
  }

  function isPinned(game, square) {
    // Связка: фигура прикрывает более ценную по линии
    const piece = game.get(square);
    if (!piece) return false;
    const kingSq = findKing(game, piece.color);
    if (!kingSq) return false;
    const path = lineBetween(square, kingSq);
    if (!path) return false;
    return path.every(s => !game.get(s)) && isAttackedFrom(game, square, kingSq, piece.color === 'w' ? 'b' : 'w');
  }

  function findKing(game, color) {
    const b = game.board();
    for (let r = 0; r < 8; r++) for (let c = 0; c < 8; c++) {
      if (b[r][c] && b[r][c].type === 'k' && b[r][c].color === color)
        return 'abcdefgh'[c] + (8 - r);
    }
    return null;
  }

  function lineBetween(a, b) {
    const f1 = a.charCodeAt(0), r1 = +a[1];
    const f2 = b.charCodeAt(0), r2 = +b[1];
    if (f1 !== f2 && r1 !== r2 && Math.abs(f1 - f2) !== Math.abs(r1 - r2)) return null;
    const dx = Math.sign(f2 - f1), dy = Math.sign(r2 - r1);
    const out = [];
    let f = f1 + dx, r = r1 + dy;
    while (f !== f2 || r !== r2) {
      out.push(String.fromCharCode(f) + r);
      f += dx; r += dy;
    }
    return out;
  }

  function isAttackedFrom(game, square, kingSq, color) {
    // Проверяем, бьёт ли фигура цвета color на линии до kingSq
    return game.moves({ verbose: true })
      .some(m => m.color === color && m.from === kingSq && m.to === square);
  }

  // Оценка «отдаёт ли ход фигуру» (упрощённый SEE)
  function loseMaterial(game, move) {
    const before = material(game);
    game.move(move);
    const after = material(game);
    game.undo();
    // Разница с точки зрения игрока, сделавшего ход
    const diff = (move.color === 'w') ? (before.w - after.w) : (before.b - after.b);
    return diff; // >0 — потеря
  }

  function material(game) {
    const sum = { w: 0, b: 0 };
    game.board().forEach(row => row.forEach(sq => {
      if (sq) sum[sq.color] += VALUES[sq.type];
    }));
    return sum;
  }

  function describeMove(game, move, candidates) {
    const parts = [];
    const fact = [];
    if (givesCheck(game, move)) fact.push('даёт шах');
    const fork = isForkAfter(game, move);
    if (fork) fact.push('создаёт вилку на ' + fork.join(', '));
    if (loseMaterial(game, move) > 0.9) fact.push('отдаёт материал');
    if (fact.length) parts.push(fact.join('; '));
    else parts.push('не создаёт прямой тактической угрозы');
    return parts.join('. ');
  }

  return { hangingPieces, givesCheck, isForkAfter, isPinned, loseMaterial, describeMove, NAME_RU };
})();