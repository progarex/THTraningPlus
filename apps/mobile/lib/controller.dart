import 'dart:async';
import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'formats.dart';
import 'local_store.dart';
import 'model.dart';

final storeProvider = Provider<Future<LocalStore>>((ref) {
  final store = LocalStore.open();
  ref.onDispose(() => unawaited(store.then((db) => db.close())));
  return store;
});

final appProvider = StateNotifierProvider<AppController, AppState>(
    (ref) => AppController(ref.watch(storeProvider)));

class AppState {
  const AppState({this.data, this.error, this.recovery = false});
  final Json? data;
  final String? error;
  final bool recovery;
  bool get loading => data == null && error == null;
  Json get preferences => data!['preferences'] as Json;
  Json? get active => data == null
      ? null
      : records(data!, 'sessions').where((s) =>
          s['status'] == 'running' || s['status'] == 'paused').firstOrNull;
}

class AppController extends StateNotifier<AppState> {
  AppController(this._store) : super(const AppState()) {
    unawaited(_initialize());
    _checkpoint = Timer.periodic(const Duration(seconds: 15), (_) {
      if (state.data != null && !state.recovery &&
          state.active?['status'] == 'running') {
        unawaited(checkpoint().catchError((Object error) {
          if (mounted) {
            state = AppState(data: state.data, error: 'Timer save failed: $error');
          }
        }));
      }
    });
  }
  final Future<LocalStore> _store;
  Future<void> _pending = Future.value();
  Timer? _checkpoint;

  Future<void> _initialize() async {
    try {
      final db = await _store;
      final saved = await db.read();
      final data = saved ?? initialData();
      validateData(data, formatNames);
      for (final workout in records(data, 'workouts')) {
        validateDomainWorkout(workout);
      }
      for (final session in records(data, 'sessions')) {
        validateDomainWorkout(session['snapshot'] as Json);
      }
      if (saved == null) await db.write(data);
      if (mounted) {
        final hasRunning = records(data, 'sessions').any((s) => s['status'] == 'running');
        state = AppState(data: data, recovery: hasRunning);
      }
    } catch (e) {
      if (mounted) state = AppState(error: 'Could not open local data: $e');
    }
  }

  Future<void> change(void Function(Json) update, {bool? recovery}) {
    final operation = _pending.then((_) async {
      if (state.data == null) throw StateError('Local data is not loaded.');
      final next = copyJson(state.data!);
      update(next);
      validateData(next, formatNames);
      await (await _store).write(next);
      if (mounted) {
        state = AppState(data: next, recovery: recovery ?? state.recovery);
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
      require(normalized.isNotEmpty && normalized.length <= 200,
          'Movement name must contain 1–200 characters.');
      require(!records(data, 'movements').any((m) =>
          (m['name'] as String).toLowerCase() == normalized.toLowerCase()),
          'A movement with that name already exists.');
      (data['movements'] as List).add({
        'id': id, 'name': normalized, 'custom': true, 'archived': false,
      });
    });
    return id;
  }

  Future<void> renameMovement(String id, String name) => change((data) {
        final movement = byId(records(data, 'movements'), id)!;
        require(movement['custom'] == true, 'Sample movements are read-only.');
        require(name.trim().isNotEmpty && name.trim().length <= 200,
            'Movement name must contain 1–200 characters.');
        require(!records(data, 'movements').any((m) => m['id'] != id &&
            (m['name'] as String).toLowerCase() == name.trim().toLowerCase()),
            'A movement with that name already exists.');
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
    final snapshot = copyJson(workout);
    validateWorkout(snapshot, formatNames);
    validateDomainWorkout(snapshot);
    return change((data) {
      final existing = byId(records(data, 'workouts'), snapshot['id'] as String);
      require(existing == null || existing['source'] != true,
          'Original samples are read-only. Duplicate first.');
      snapshot['source'] = false;
      final list = data['workouts'] as List;
      list.removeWhere((w) => (w as Json)['id'] == snapshot['id']);
      list.add(snapshot);
      (data['drafts'] as List).removeWhere((d) => (d as Json)['id'] == snapshot['id']);
    });
  }

  Future<String> duplicateWorkout(String id) async {
    final duplicateId = newId();
    await change((data) {
      final source = byId(records(data, 'workouts'), id)!;
      final next = copyJson(source)
        ..['id'] = duplicateId
        ..['name'] = '${source['name']} (copy)'
        ..['source'] = false
        ..['archived'] = false;
      for (final section in records(next, 'sections')) {
        section['id'] = newId();
        for (final exercise in records(section, 'exercises')) {
          exercise['id'] = newId();
        }
      }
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
      require(!records(data, 'sessions').any((s) =>
          s['status'] == 'running' || s['status'] == 'paused'),
          'Finish or abandon the active session first.');
      final snapshot = copyJson(byId(records(data, 'workouts'), workoutId)!);
      require(snapshot['archived'] != true, 'Restore the workout before starting.');
      final now = DateTime.now().toUtc().toIso8601String();
      (data['sessions'] as List).add({
        'id': id,
        'snapshot': snapshot,
        'variant': (data['preferences'] as Json)['variant'],
        'startedAt': now,
        'endedAt': null,
        'elapsedSeconds': 0,
        'anchor': now,
        'status': 'running',
        'timerSectionId': null,
        'timerStartedElapsed': 0,
        'logs': <Json>[],
      });
    });
    return id;
  }

  Future<void> checkpoint() => change((data) {
        final active = records(data, 'sessions')
            .where((s) => s['status'] == 'running').firstOrNull;
        if (active == null || state.recovery) return;
        active['elapsedSeconds'] = elapsed(active);
        active['anchor'] = DateTime.now().toUtc().toIso8601String();
      });

  Future<void> recover(bool includeGap) => change((data) {
        final active = records(data, 'sessions')
            .where((s) => s['status'] == 'running').firstOrNull;
        if (active == null) return;
        if (includeGap) active['elapsedSeconds'] = elapsed(active);
        active['anchor'] = null;
        active['status'] = 'paused';
      }, recovery: false);

  Future<void> sessionStatus(String id, String status) => change((data) {
        require(!state.recovery, 'Resolve the recovered timer first.');
        final session = byId(records(data, 'sessions'), id)!;
        require(['running', 'paused'].contains(session['status']),
            'This session has already ended.');
        require(['running', 'paused', 'finished', 'abandoned'].contains(status),
            'Invalid session transition.');
        if (status == 'finished') {
          require(records(session, 'logs').any((l) => l['completed'] == true) ||
              records(session['snapshot'] as Json, 'sections')
                  .every((s) => s['format'] == 'notes'),
              'Complete at least one actual result before finishing.');
        }
        session['elapsedSeconds'] = elapsed(session);
        session['status'] = status;
        session['anchor'] = status == 'running'
            ? DateTime.now().toUtc().toIso8601String() : null;
        if (status == 'finished' || status == 'abandoned') {
          session['endedAt'] = DateTime.now().toUtc().toIso8601String();
        }
      });

  Future<void> startSectionTimer(String sessionId, String sectionId) => change((data) {
        require(!state.recovery, 'Resolve the recovered timer first.');
        final session = byId(records(data, 'sessions'), sessionId)!;
        require(session['status'] == 'running', 'Resume the session first.');
        require(byId(records(session['snapshot'] as Json, 'sections'), sectionId) != null,
            'Unknown section.');
        session['timerSectionId'] = sectionId;
        session['timerStartedElapsed'] = elapsed(session);
      });

  Future<void> saveLog(String sessionId, Json log) {
    final snapshot = copyJson(log);
    validateLog(snapshot);
    return change((data) {
      require(!state.recovery, 'Resolve the recovered timer first.');
      final session = byId(records(data, 'sessions'), sessionId)!;
      final list = session['logs'] as List;
      list.removeWhere((l) => (l as Json)['id'] == snapshot['id']);
      list.add(snapshot);
    });
  }

  Future<void> deleteLog(String sessionId, String id) => change((data) {
        final session = byId(records(data, 'sessions'), sessionId)!;
        (session['logs'] as List).removeWhere((l) => (l as Json)['id'] == id);
      });

  String exportBackup() => const JsonEncoder.withIndent('  ').convert({
        'format': 'training-plus-backup',
        'version': 1,
        'exportedAt': DateTime.now().toUtc().toIso8601String(),
        'data': state.data,
      });

  Json parseBackup(String text) {
    require(utf8.encode(text).length <= 20 * 1024 * 1024,
        'Backup exceeds the 20 MB limit.');
    final decoded = jsonDecode(text);
    require(decoded is Json && decoded['format'] == 'training-plus-backup' &&
        decoded['version'] == 1 && decoded['data'] is Json,
        'Unsupported backup format or version.');
    final data = decoded['data'] as Json;
    validateData(data, formatNames);
    for (final workout in records(data, 'workouts')) {
      validateDomainWorkout(workout);
    }
    for (final session in records(data, 'sessions')) {
      validateDomainWorkout(session['snapshot'] as Json);
    }
    // Built-in source IDs cannot be rewritten through a backup.
    final originals = initialData();
    for (final workout in records(data, 'workouts').where((w) => w['source'] == true)) {
      final original = byId(records(originals, 'workouts'), workout['id'] as String);
      require(original != null && jsonEncode(original) == jsonEncode(workout),
          'Read-only sample content was changed.');
    }
    return copyJson(data);
  }

  Future<void> importBackup(Json imported) {
    // Revalidate at the transactional boundary, not just in the preview.
    final checked = parseBackup(jsonEncode({
      'format': 'training-plus-backup', 'version': 1, 'data': imported,
    }));
    final recovery = records(checked, 'sessions').any((s) => s['status'] == 'running');
    return change((data) {
      data.clear();
      data.addAll(checked);
    }, recovery: recovery);
  }

  @override
  void dispose() {
    _checkpoint?.cancel();
    super.dispose();
  }
}
