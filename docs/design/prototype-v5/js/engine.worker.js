/* global Chess, Engine */
importScripts('chess.js', 'engine.js');
self.onmessage = (e) => {
  const { id, fen, history, opts } = e.data;
  const pos = Chess.Position.fromFen(fen);
  pos.history = history || [];
  self.postMessage({ id, result: Engine.analyse(pos, opts) });
};
