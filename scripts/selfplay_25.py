#!/usr/bin/env python3
"""Run 25 short Stockfish 19 self-play games and verify every returned move is legal."""
import os
import sys
import chess
import chess.engine

engine_path = os.environ.get("STOCKFISH_BIN")
if not engine_path or not os.path.isfile(engine_path):
    raise SystemExit("STOCKFISH_BIN does not point to the downloaded Stockfish binary")

games = 25
completed = 0
results = {"1-0": 0, "0-1": 0, "1/2-1/2": 0}
with chess.engine.SimpleEngine.popen_uci(engine_path) as engine:
    engine.configure({"Threads": 2, "Hash": 64})
    for number in range(1, games + 1):
        board = chess.Board()
        for ply in range(100):
            if board.is_game_over(claim_draw=True):
                break
            # Alternate playing strength and color to exercise both sides and Elo settings.
            skill = 5 if board.turn == chess.WHITE else 10
            engine.configure({"Skill Level": skill})
            result = engine.play(board, chess.engine.Limit(time=0.01))
            if result.move not in board.legal_moves:
                raise RuntimeError(f"Game {number}, ply {ply}: Stockfish returned illegal move {result.move}")
            board.push(result.move)
        outcome = board.result(claim_draw=True) if board.is_game_over(claim_draw=True) else "1/2-1/2"
        results[outcome] = results.get(outcome, 0) + 1
        completed += 1
        print(f"Game {number:02d}/{games}: {outcome}, plies={board.ply()}")
if completed != games:
    raise SystemExit(f"Only {completed}/{games} games completed")
print(f"PASS: {completed} Stockfish 19 self-play games; results={results}")
