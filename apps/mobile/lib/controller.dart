import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'backup.dart';
import 'formats.dart';
import 'local_store.dart';
import 'model.dart';
import 'platform_store.dart';
import 'timer_guard.dart';

final storeProvider = Provider<Future<LocalStore>>((ref) {
  final store = openLocalStore();
  ref.onDispose(() => unawaited(store.then((db) => db.close())));
  return store;
});

final appProvider = StateNotifierProvider<AppController, AppState>(
  (ref) => AppController(ref.watch(storeProvider)),
);

class AppState {
  const AppState({this.data, this.error, this.recovery = false});
  final Json? data;
  final String? error;
  final bool recovery;
  bool get loading => data == null && error == null;
  Json get preferences => data!['preferences'] as Json;
  Json? get active => data == null
      ? null
      : records(data!, 'sessions')
            .where((s) => s['status'] == 'running' || s['status'] == 'paused')
            .firstOrNull;
}

class AppController extends StateNotifier<AppState> {
  AppController(this._store, {DateTime Function()? wallNow,
      int Function()? monotonicNow})
      : _wallNow = wallNow ?? DateTime.now,
        _injectedMonotonic = monotonicNow,
        super(const AppState()) {
    unawaited(_initialize());
    _checkpoint = Timer.periodic(const Duration(seconds: 15), (_) {
      if (state.data != null &&
          !state.recovery &&
          state.active?['status'] == 'running') {
        unawaited(
          checkpoint().catchError((Object error) {
            if (mounted) {
              state = AppState(
                data: state.data,
                recovery: state.recovery,
                error: 'Timer save failed: $error',
              );
            }
          }),
        );
      }
    });
    _clockWatcher = Timer.periodic(const Duration(seconds: 1), (_) {
      if (state.data == null || state.recovery ||
          state.active?['status'] != 'running') return;
      if (_clockGuard.trustedElapsedOnJump(
          wallMs: _wallNow().millisecondsSinceEpoch,
          monotonicMs: _monotonicMs) == null) return;
      unawaited(change((_) {}).catchError((Object error) {
        if (mounted) state = AppState(data: state.data, recovery: state.recovery,
            error: 'Could not save timer recovery: $error');
      }));
    });
  }
  final Future<LocalStore> _store;
  Future<void> _pending = Future.value();
  Timer? _checkpoint;
  Timer? _clockWatcher;
  final DateTime Function() _wallNow;
  final int Function()? _injectedMonotonic;
  final Stopwatch _monotonic = Stopwatch()..start();
  final RunningClockGuard _clockGuard = RunningClockGuard();
  int get _monotonicMs => _injectedMonotonic?.call() ?? _monotonic.elapsedMilliseconds;

  void _anchorClock(Json data, bool recovery, {bool force = false}) {
    final active = records(data, 'sessions')
        .where((s) => s['status'] == 'running').firstOrNull;
    if (active == null || recovery) {
      _clockGuard.clear();
      return;
    }
    if (_clockGuard.isAnchored && !force) return;
    final now = _wallNow();
    _clockGuard.anchor(wallMs: now.millisecondsSinceEpoch,
        monotonicMs: _monotonicMs, elapsedMs: elapsedMilliseconds(active, now));
  }

  Future<void> _guardClock() async {
    if (state.recovery || state.active?['status'] != 'running') {
      _clockGuard.clear();
      return;
    }
    final trusted = _clockGuard.trustedElapsedOnJump(
        wallMs: _wallNow().millisecondsSinceEpoch, monotonicMs: _monotonicMs);
    if (trusted == null) return;
    final next = copyJson(state.data!);
    final active = byId(records(next, 'sessions'), state.active!['id'] as String)!;
    active['timerRecovery'] = {
      'reason': 'wallClockJump', 'trustedElapsedMs': trusted,
    };
    active['status'] = 'paused';
    active['anchor'] = null;
    validateData(next, formatNames);
    // Keep the last saved base and an explicit monotonic estimate as choices.
    state = AppState(data: next, recovery: true);
    _clockGuard.clear();
    await (await _store).write(next);
  }

  Future<void> _initialize() async {
    try {
      final db = await _store;
      final saved = await db.read();
      final data = saved ?? initialData();
      validateData(data, formatNames);
      for (final movement in records(data, 'movements')) {
        toDomainMovement(movement);
      }
      for (final workout in records(data, 'workouts')) {
        validateDomainWorkout(workout);
      }
      for (final session in records(data, 'sessions')) {
        validateDomainWorkout(session['snapshot'] as Json);
      }
      if (saved == null) await db.write(data);
      if (mounted) {
        final hasRunning = records(
          data,
          'sessions',
        ).any((s) => s['status'] == 'running' || s['timerRecovery'] != null);
        state = AppState(data: data, recovery: hasRunning);
      }
    } catch (e) {
      if (mounted) state = AppState(error: 'Could not open local data: $e');
    }
  }

  Future<void> change(void Function(Json) update, {bool? recovery}) {
    final operation = _pending.then((_) async {
      if (state.data == null) throw StateError('Local data is not loaded.');
      await _guardClock();
      final next = copyJson(state.data!);
      update(next);
      validateData(next, formatNames);
      final nextRecovery = recovery ?? state.recovery;
      _anchorClock(next, nextRecovery);
      await (await _store).write(next);
      if (mounted) {
        state = AppState(data: next, recovery: nextRecovery);
        await _guardClock();
        if (mounted) _anchorClock(state.data!, state.recovery, force: true);
      }
    });
    _pending = operation.catchError((Object _) {});
    return operation;
  }

  Future<void> preferences(Json values) => change((data) {
    (data['preferences'] as Json).addAll(values);
  });

  Future<String> addMovement(String name) async {
    final id = newId();
    await change((data) {
      final normalized = name.trim();
      require(
        normalized.isNotEmpty && normalized.length <= 200,
        'Movement name must contain 1–200 characters.',
      );
      require(
        !records(data, 'movements').any(
          (m) =>
              (m['name'] as String).toLowerCase() == normalized.toLowerCase(),
        ),
        'A movement with that name already exists.',
      );
      (data['movements'] as List).add({
        'id': id,
        'name': normalized,
        'custom': true,
        'archived': false,
      });
    });
    return id;
  }

  Future<void> renameMovement(String id, String name) => change((data) {
    final movement = byId(records(data, 'movements'), id)!;
    require(movement['custom'] == true, 'Sample movements are read-only.');
    require(
      name.trim().isNotEmpty && name.trim().length <= 200,
      'Movement name must contain 1–200 characters.',
    );
    require(
      !records(data, 'movements').any(
        (m) =>
            m['id'] != id &&
            (m['name'] as String).toLowerCase() == name.trim().toLowerCase(),
      ),
      'A movement with that name already exists.',
    );
    movement['name'] = name.trim();
  });

  Future<void> archiveMovement(String id) => change((data) {
    final movement = byId(records(data, 'movements'), id)!;
    require(movement['custom'] == true, 'Sample movements are read-only.');
    movement['archived'] = movement['archived'] != true;
  });

  Future<void> saveDraft(Json draft) {
    final snapshot = copyJson(draft);
    return change((data) {
      final list = data['drafts'] as List;
      list.removeWhere((d) => (d as Json)['id'] == snapshot['id']);
      list.add(snapshot);
    });
  }

  Future<void> discardDraft(String id) => change((data) {
    (data['drafts'] as List).removeWhere((d) => (d as Json)['id'] == id);
  });

  Future<void> saveWorkout(Json workout) {
    final snapshot = applyDraftInputs(workout);
    validateWorkout(snapshot, formatNames);
    validateDomainWorkout(snapshot);
    return change((data) {
      final existing = byId(
        records(data, 'workouts'),
        snapshot['id'] as String,
      );
      require(
        existing == null || existing['source'] != true,
        'Original samples are read-only. Duplicate first.',
      );
      snapshot['source'] = false;
      snapshot['version'] = existing == null
          ? snapshot['version']
          : (existing['version'] as int) + 1;
      if (snapshot['domainMetadata'] is Json) {
        (snapshot['domainMetadata'] as Json)['version'] = snapshot['version'];
      }
      final list = data['workouts'] as List;
      list.removeWhere((w) => (w as Json)['id'] == snapshot['id']);
      list.add(snapshot);
      (data['drafts'] as List).removeWhere(
        (d) => (d as Json)['id'] == snapshot['id'],
      );
    });
  }

  Future<String> duplicateWorkout(String id) async {
    final duplicateId = newId();
    await change((data) {
      final source = byId(records(data, 'workouts'), id)!;
      final next = duplicateWorkoutDocument(source, id: duplicateId);
      (data['workouts'] as List).add(next);
    });
    return duplicateId;
  }

  Future<void> archiveWorkout(String id) => change((data) {
    final workout = byId(records(data, 'workouts'), id)!;
    require(workout['source'] != true, 'Original samples are read-only.');
    workout['archived'] = workout['archived'] != true;
  });

  Future<void> deleteWorkout(String id) => change((data) {
    final workout = byId(records(data, 'workouts'), id)!;
    require(workout['source'] != true, 'Original samples are read-only.');
    (data['workouts'] as List).removeWhere((w) => (w as Json)['id'] == id);
    (data['drafts'] as List).removeWhere((w) => (w as Json)['id'] == id);
  });

  Future<String> start(String workoutId) async {
    final id = newId();
    await change((data) {
      require(
        !records(
          data,
          'sessions',
        ).any((s) => s['status'] == 'running' || s['status'] == 'paused'),
        'Finish or abandon the active session first.',
      );
      final snapshot = copyJson(byId(records(data, 'workouts'), workoutId)!);
      require(
        snapshot['archived'] != true,
        'Restore the workout before starting.',
      );
      final now = _wallNow().toUtc().toIso8601String();
      (data['sessions'] as List).add({
        'id': id,
        'snapshot': snapshot,
        'variant': (data['preferences'] as Json)['variant'],
        'startedAt': now,
        'endedAt': null,
        'elapsedMilliseconds': 0,
        'anchor': now,
        'status': 'running',
        'timerSectionId': null,
        'timerStartedElapsedMs': 0,
        'logs': <Json>[],
      });
    });
    return id;
  }

  Future<void> checkpoint() {
    if (state.data == null ||
        state.active?['status'] != 'running' ||
        state.recovery) {
      return Future.value();
    }
    return change((data) {
      final active = records(
        data,
        'sessions',
      ).where((s) => s['status'] == 'running').firstOrNull;
      if (active == null || state.recovery) return;
      final now = _wallNow();
      active['elapsedMilliseconds'] = elapsedMilliseconds(active, now);
      active['anchor'] = now.toUtc().toIso8601String();
    });
  }

  Future<void> recover(bool includeGap) => change((data) {
    final active = records(
      data,
      'sessions',
    ).where((s) => s['status'] == 'running' || s['timerRecovery'] != null).firstOrNull;
    if (active == null) return;
    if (includeGap) {
      active['elapsedMilliseconds'] = active['timerRecovery'] is Json
          ? (active['timerRecovery'] as Json)['trustedElapsedMs'] as int
          : elapsedMilliseconds(active, _wallNow());
    }
    active['anchor'] = null;
    active['status'] = 'paused';
    active.remove('timerRecovery');
  }, recovery: false);

  Future<void> sessionStatus(String id, String status) => change((data) {
    require(!state.recovery, 'Resolve the recovered timer first.');
    final session = byId(records(data, 'sessions'), id)!;
    require(
      ['running', 'paused'].contains(session['status']),
      'This session has already ended.',
    );
    require(
      ['running', 'paused', 'finished', 'abandoned'].contains(status),
      'Invalid session transition.',
    );
    if (status == 'finished') {
      require(
        records(session, 'logs').any((l) => l['completed'] == true) ||
            records(
              session['snapshot'] as Json,
              'sections',
            ).every((s) => s['format'] == 'notes'),
        'Complete at least one actual result before finishing.',
      );
    }
    final now = _wallNow();
    session['elapsedMilliseconds'] = elapsedMilliseconds(session, now);
    session['status'] = status;
    session['anchor'] = status == 'running'
        ? now.toUtc().toIso8601String()
        : null;
    if (status == 'finished' || status == 'abandoned') {
      session['endedAt'] = _wallNow().toUtc().toIso8601String();
    }
  });

  Future<void> startSectionTimer(String sessionId, String sectionId) => change((
    data,
  ) {
    require(!state.recovery, 'Resolve the recovered timer first.');
    final session = byId(records(data, 'sessions'), sessionId)!;
    require(session['status'] == 'running', 'Resume the session first.');
    require(
      byId(records(session['snapshot'] as Json, 'sections'), sectionId) != null,
      'Unknown section.',
    );
    final section = byId(
      records(session['snapshot'] as Json, 'sections'),
      sectionId,
    )!;
    require(
      section['durationMs'] is int && (section['durationMs'] as int) > 0,
      'Enter an explicit work duration or cap before starting a section timer.',
    );
    final now = _wallNow();
    session['elapsedMilliseconds'] = elapsedMilliseconds(session, now);
    session['anchor'] = now.toUtc().toIso8601String();
    session['timerSectionId'] = sectionId;
    session['timerStartedElapsedMs'] = session['elapsedMilliseconds'];
  });

  Future<void> saveLog(String sessionId, Json log) {
    final snapshot = copyJson(log);
    validateLog(snapshot);
    return change((data) {
      require(!state.recovery, 'Resolve the recovered timer first.');
      final session = byId(records(data, 'sessions'), sessionId)!;
      toCanonicalActualSet(session, snapshot);
      if (session['status'] == 'running') {
        final now = _wallNow();
        session['elapsedMilliseconds'] = elapsedMilliseconds(session, now);
        session['anchor'] = now.toUtc().toIso8601String();
      }
      final list = session['logs'] as List;
      list.removeWhere((l) => (l as Json)['id'] == snapshot['id']);
      list.add(snapshot);
    });
  }

  Future<void> deleteLog(String sessionId, String id) => change((data) {
    final session = byId(records(data, 'sessions'), sessionId)!;
    (session['logs'] as List).removeWhere((l) => (l as Json)['id'] == id);
  });

  Future<void> setSessionOutcome(String sessionId, bool? passed) =>
      change((data) {
        require(!state.recovery, 'Resolve the recovered timer first.');
        final session = byId(records(data, 'sessions'), sessionId)!;
        require(
          (session['snapshot'] as Json)['scoring'] == 'passFail',
          'This workout does not use pass/fail scoring.',
        );
        session['passed'] = passed;
      });

  String exportBackup() => BackupCodec.encode(state.data!);

  Json parseBackup(String text) => BackupCodec.decode(text);

  Future<void> importBackup(Json imported) {
    // Revalidate at the transactional boundary, not just in the preview.
    final checked = BackupCodec.decode(BackupCodec.encode(imported));
    final recovery = records(
      checked,
      'sessions',
    ).any((s) => s['status'] == 'running');
    return change((data) {
      data.clear();
      data.addAll(checked);
    }, recovery: recovery);
  }

  @override
  void dispose() {
    _checkpoint?.cancel();
    _clockWatcher?.cancel();
    _monotonic.stop();
    super.dispose();
  }
}
