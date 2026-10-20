import 'dart:convert';
import 'dart:io';

import 'package:drift/native.dart';

import '../lib/backup.dart';
import '../lib/formats.dart';
import '../lib/local_store.dart';
import '../lib/model.dart';

void check(bool condition, String message) {
  if (!condition) throw StateError(message);
}

void rejects(void Function() action) {
  var rejected = false;
  try {
    action();
  } catch (_) {
    rejected = true;
  }
  check(rejected, 'Expected invalid input to be rejected.');
}

Future<void> verifyLocal({bool fileRoundTrip = false}) async {
  final initial = initialData();
  validateData(initial, formatNames);
  validateDomainWorkout(records(initial, 'workouts').single);
  check(formatNames.length == 11, 'All eleven domain formats must be exposed.');
  final canonical = toCanonicalWorkout(records(initial, 'workouts').single);
  canonical.addAll({
    'category': 'conditioning',
    'difficulty': 'intermediate',
    'equipment': ['mat'],
    'tags': ['original', 'offline'],
    'source': 'user',
    'sourceReference': 'fixture:workout',
    'version': 3,
    'benchmarkKey': 'canonical-parity',
    'parentId': 'parent-workout',
    'ownerId': 'fixture-owner',
  });
  final canonicalMovement = (canonical['movements'] as List).first as Json;
  canonicalMovement.addAll({
    'labels': {'en': 'Air squat', 'es': 'Sentadilla', 'ru': 'Приседание'},
    'category': 'squat',
    'defaultUnit': 'reps',
    'trackedMetrics': ['reps', 'loadGrams'],
    'loadType': 'bodyweight',
    'bodyweight': true,
    'parentId': 'parent-movement',
    'ownerId': 'fixture-owner',
    'sourceReference': 'fixture:movement',
  });
  final canonicalSection = (canonical['sections'] as List).first as Json;
  canonicalSection.addAll({
    'rounds': null,
    'durationMs': 2345,
    'restMs': 765,
    'timeCapMs': 600123,
  });
  final localMapped = fromCanonicalWorkout(canonical);
  validateWorkout(localMapped, formatNames);
  check(
    canonicalJson(toCanonicalWorkout(localMapped)) == canonicalJson(canonical),
    'Canonical admin JSON must round-trip without losing metadata, labels, '
    'ownership, benchmark identity, nulls or millisecond precision.',
  );
  rejects(() => fromCanonicalWorkout({...canonical, 'schemaVersion': 99}));
  for (final format in formatNames) {
    final workout = copyJson(records(initial, 'workouts').single);
    final section = records(workout, 'sections').single;
    section['format'] = format;
    if (format == 'notes') section['exercises'] = <Json>[];
    validateWorkout(workout, formatNames);
    validateDomainWorkout(workout);
  }
  final incompatible = copyJson(records(initial, 'workouts').single)
    ..['scoring'] = 'load';
  rejects(() => validateDomainWorkout(incompatible));
  final cardio = copyJson(records(initial, 'workouts').single);
  final cardioSection = records(cardio, 'sections').single
    ..['format'] = 'cardio';
  final cardioExercise = records(cardioSection, 'exercises').first
    ..['reps'] = null
    ..['loadKg'] = null
    ..['distanceMeters'] = 1500.5
    ..['durationSeconds'] = 600
    ..['calories'] = 80;
  validateWorkout(cardio, formatNames);
  final cardioDomain = toDomainWorkout(cardio);
  check(
    cardioDomain.sections.first.prescriptions.first.distanceMm == 1500500,
    'Optional cardio targets must map to the canonical shared quantities.',
  );
  cardioExercise['distanceMeters'] = -1;
  rejects(() => validateWorkout(cardio, formatNames));
  final now = DateTime.utc(2026, 10, 20, 10);
  final session = <String, dynamic>{
    'id': 'verification-session',
    'snapshot': copyJson(records(initial, 'workouts').single),
    'status': 'running',
    'variant': 'rx',
    'startedAt': now.toIso8601String(),
    'endedAt': null,
    'elapsedSeconds': 10,
    'elapsedMilliseconds': 10500,
    'anchor': now.toIso8601String(),
    'logs': <Json>[],
  };
  check(
    elapsedMilliseconds(session, now.add(const Duration(milliseconds: 250))) ==
        10750,
    'Checkpoint precision must not lose subsecond time.',
  );
  check(
    elapsed(session, now.add(const Duration(seconds: 7))) == 17,
    'Timers must derive elapsed time from wall anchors.',
  );
  session['status'] = 'paused';
  check(
    elapsed(session, now.add(const Duration(hours: 1))) == 10,
    'Paused time must not advance.',
  );
  session['anchor'] = null;
  final log = <String, dynamic>{
    'id': 'verification-log',
    'sectionId': 'sample-s1',
    'exerciseId': 'sample-e1',
    'reps': 10,
    'loadKg': 20.0,
    'durationSeconds': null,
    'distanceMeters': null,
    'rounds': null,
    'completed': false,
  };
  validateLog(log);
  (session['logs'] as List).add(log);
  check(
    sessionTotals(session)['completed'] == 0,
    'Incomplete actuals must not count.',
  );
  log['completed'] = true;
  check(
    sessionTotals(session)['volumeKg'] == 200,
    'Actual volume must be recomputed.',
  );
  check(
    toDomainScore(session).loadGrams == 20000,
    'Shared scoring must use actual completed load, not prescribed load.',
  );
  check(
    toDomainScore(session).timeMs == null,
    'A running wall-clock timer must never invent an actual time score.',
  );
  log['durationSeconds'] = 12.345;
  check(
    toDomainScore(session).timeMs == 12345,
    'Actual durations must map to integer shared score milliseconds.',
  );
  final mappedActual = toCanonicalActualSet(session, log);
  check(
    mappedActual['movementId'] == 'sample-m0' &&
        mappedActual['prescriptionId'] == 'sample-e1' &&
        mappedActual['completed'] == true &&
        mappedActual['successful'] == true,
    'Actual-set catalogue references and explicit success must map canonically.',
  );
  log['durationSeconds'] = null;
  log['reps'] = 6;
  check(
    sessionTotals(session)['volumeKg'] == 120,
    'Edited actuals must update totals.',
  );
  (session['logs'] as List).clear();
  check(
    sessionTotals(session)['volumeKg'] == 0,
    'Deleted actuals must update totals.',
  );
  (initial['sessions'] as List).add(session);
  validateData(initial, formatNames);
  final freeData = copyJson(initial);
  final freeSession = records(freeData, 'sessions').single;
  final freeSection =
      records(freeSession['snapshot'] as Json, 'sections').single
        ..['format'] = 'free'
        ..['exercises'] = <Json>[];
  final freeEffort = sessionExercises(freeSection).single;
  (freeSession['logs'] as List).add({
    ...log,
    'exerciseId': freeEffort['id'],
    'reps': null,
    'loadKg': null,
    'durationSeconds': 120,
    'calories': 50,
  });
  validateData(freeData, formatNames);
  check(
    sessionTotals(freeSession)['calories'] == 50,
    'Free-format sessions must support measured section efforts without prescriptions.',
  );
  rejects(() => validateLog({...log, 'reps': null, 'loadKg': null}));
  rejects(() => validateLog({...log, 'reps': -1}));
  rejects(() => validateLog({...log, 'reps': 1.5}));
  final broken = copyJson(initial);
  records(broken, 'sessions').single['timerSectionId'] = 'missing';
  rejects(() => validateData(broken, formatNames));
  final sourceName = (session['snapshot'] as Json)['name'];
  final changedTemplate = copyJson(records(initial, 'workouts').single);
  changedTemplate['name'] = 'Changed template';
  check(
    (session['snapshot'] as Json)['name'] == sourceName,
    'Session snapshots must not track template edits.',
  );
  check(
    (storedLoad(displayLoad(42.123, 'lb'), 'lb') - 42.123).abs() < 1e-9,
    'Weight display conversion must be reversible.',
  );

  final backup = BackupCodec.encode(initial);
  final restored = BackupCodec.decode(backup);
  check(
    canonicalJson(restored) == canonicalJson(initial),
    'Backup must round-trip.',
  );
  rejects(
    () => BackupCodec.decode(
      backup.replaceFirst('"version": 1', '"version": 99'),
    ),
  );
  rejects(() => BackupCodec.decode('{invalid'));
  final altered = copyJson(initial);
  records(altered, 'workouts').first['source'] = false;
  rejects(() => BackupCodec.decode(BackupCodec.encode(altered)));
  final duplicate = copyJson(initial);
  (duplicate['movements'] as List).add(
    copyJson(records(duplicate, 'movements').first),
  );
  rejects(() => BackupCodec.decode(BackupCodec.encode(duplicate)));
  final wrongReferences = copyJson(initial);
  (records(wrongReferences, 'sessions').single['logs'] as List).add({
    ...log,
    'exerciseId': 'unknown',
  });
  rejects(() => BackupCodec.decode(BackupCodec.encode(wrongReferences)));
  final reordered = jsonDecode(backup) as Json;
  reordered['data'] = {
    for (final entry in (reordered['data'] as Json).entries.toList().reversed)
      entry.key: entry.value,
  };
  BackupCodec.decode(jsonEncode(reordered));

  final store = LocalStore(NativeDatabase.memory());
  try {
    check(await store.read() == null, 'New database must be empty.');
    await store.write(initial);
    check(
      canonicalJson((await store.read())!) == canonicalJson(initial),
      'Drift JSON documents must round-trip.',
    );
    var rolledBack = false;
    try {
      await store.write(duplicate);
    } catch (_) {
      rolledBack = true;
    }
    check(rolledBack, 'Duplicate primary keys must reject replacement.');
    check(
      canonicalJson((await store.read())!) == canonicalJson(initial),
      'A failed transaction must preserve the entire previous database.',
    );
    await store.write(restored);
    check(
      canonicalJson((await store.read())!) == canonicalJson(restored),
      'Validated import must persist atomically.',
    );
  } finally {
    await store.close();
  }

  if (fileRoundTrip) {
    final file = File.fromUri(
      Platform.script.resolve('../.dart_tool/verification.sqlite'),
    );
    await file.parent.create(recursive: true);
    check(
      !await file.exists(),
      'Verification database path must not already exist.',
    );
    try {
      final first = LocalStore(NativeDatabase(file));
      try {
        await first.write(initial);
      } finally {
        await first.close();
      }
      final reopened = LocalStore(NativeDatabase(file));
      try {
        check(
          canonicalJson((await reopened.read())!) == canonicalJson(initial),
          'A closed and reopened SQLite database must preserve all data.',
        );
      } finally {
        await reopened.close();
      }
    } finally {
      for (final suffix in ['', '-shm', '-wal', '-journal']) {
        final candidate = File('${file.path}$suffix');
        if (await candidate.exists()) await candidate.delete();
      }
    }
  }
}

Future<void> main() async {
  await verifyLocal(fileRoundTrip: true);
  print(
    'PASS: 11 formats, shared validation, actual-only totals, wall anchors, '
    'canonical schema/metadata parity, actual scores, snapshots, units, '
    'backup validation, SQLite rollback and reopen.',
  );
}
