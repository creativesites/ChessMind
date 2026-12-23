// ChessMind prototype v4: board and coach sounds, synthesised with WebAudio.
(function (root) {
  'use strict';
  let ctx = null, noise = null;
  const Sound = { on: true, haptics: true };

  function audio() {
    if (ctx) { if (ctx.state === 'suspended') ctx.resume(); return ctx; }
    try {
      ctx = new (root.AudioContext || root.webkitAudioContext)();
      noise = ctx.createBuffer(1, ctx.sampleRate * 0.3, ctx.sampleRate);
      const d = noise.getChannelData(0);
      for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1;
    } catch (e) { ctx = null; }
    return ctx;
  }

  function tone(freq, at, dur, gain, type = 'sine', slide = 0) {
    const o = ctx.createOscillator(), g = ctx.createGain(), t = ctx.currentTime + at;
    o.type = type; o.frequency.setValueAtTime(freq, t);
    if (slide) o.frequency.exponentialRampToValueAtTime(freq * slide, t + dur);
    g.gain.setValueAtTime(0.0001, t);
    g.gain.exponentialRampToValueAtTime(gain, t + 0.006);
    g.gain.exponentialRampToValueAtTime(0.0001, t + dur);
    o.connect(g).connect(ctx.destination);
    o.start(t); o.stop(t + dur + 0.02);
  }
  // A wooden knock: a filtered burst of noise over a short low thump.
  function knock(at, gain, pitch) {
    const t = ctx.currentTime + at;
    const s = ctx.createBufferSource(), f = ctx.createBiquadFilter(), g = ctx.createGain();
    s.buffer = noise; f.type = 'bandpass'; f.frequency.value = pitch; f.Q.value = 3.2;
    g.gain.setValueAtTime(gain, t);
    g.gain.exponentialRampToValueAtTime(0.0001, t + 0.07);
    s.connect(f).connect(g).connect(ctx.destination);
    s.start(t); s.stop(t + 0.09);
    tone(pitch / 9, at, 0.09, gain * 0.55, 'sine', 0.6);
  }

  const CUES = {
    move: () => knock(0, 0.7, 1500),
    capture: () => { knock(0, 0.9, 900); knock(0.055, 0.6, 2100); },
    castle: () => { knock(0, 0.6, 1500); knock(0.13, 0.7, 1350); },
    check: () => { knock(0, 0.7, 1500); tone(1046, 0.05, 0.3, 0.09); tone(1568, 0.11, 0.34, 0.07); },
    promote: () => { [523, 659, 784, 1046].forEach((f, i) => tone(f, i * 0.07, 0.4, 0.09, 'triangle')); },
    end: () => { [392, 494, 587, 784].forEach((f, i) => tone(f, i * 0.11, 0.9, 0.08, 'triangle')); },
    hoot: () => { tone(540, 0, 0.13, 0.07, 'sine', 0.86); tone(440, 0.15, 0.22, 0.08, 'sine', 0.88); },
    brilliant: () => { [784, 988, 1175, 1568, 2093].forEach((f, i) => tone(f, i * 0.06, 0.55, 0.07)); },
    oops: () => { tone(330, 0, 0.18, 0.08, 'triangle', 0.8); tone(247, 0.14, 0.3, 0.08, 'triangle', 0.85); }
  };

  Sound.play = (name) => { if (!Sound.on || !audio()) return; try { CUES[name](); } catch (e) { /* audio is optional */ } };
  Sound.buzz = (ms) => { if (Sound.haptics && navigator.vibrate) { try { navigator.vibrate(ms); } catch (e) { /* optional */ } } };
  Sound.unlock = () => { audio(); };
  root.Sound = Sound;
})(window);
