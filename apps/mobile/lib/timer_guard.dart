import 'dart:math';

class RunningClockGuard {
  static const toleranceMs = 2000;
  int? _wallMs;
  int? _monotonicMs;
  int? _elapsedMs;
  bool get isAnchored => _wallMs != null;

  void anchor({required int wallMs, required int monotonicMs,
      required int elapsedMs}) {
    _wallMs = wallMs;
    _monotonicMs = monotonicMs;
    _elapsedMs = elapsedMs;
  }

  void clear() {
    _wallMs = _monotonicMs = _elapsedMs = null;
  }

  // Null means the clocks agree. Never derive a jump estimate from wall time.
  int? trustedElapsedOnJump({required int wallMs, required int monotonicMs}) {
    if (_wallMs == null) return null;
    final wallDelta = wallMs - _wallMs!;
    final monotonicDelta = monotonicMs - _monotonicMs!;
    if (monotonicDelta >= 0 &&
        (wallDelta - monotonicDelta).abs() <= toleranceMs) return null;
    return _elapsedMs! + max(0, monotonicDelta);
  }
}
