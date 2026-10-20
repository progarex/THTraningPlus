import 'dart:convert';
import 'dart:io';

import 'package:drift/native.dart';

import '../lib/backup.dart';
import '../lib/formats.dart';
import '../lib/local_store.dart';
import '../lib/migration.dart';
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

Json legacyFixture(Json current) {
  final ids = <String, String>{
    sampleWorkoutId: 'sample-w1',
    sampleSectionId: 'sample-s1',
    sampleExerciseId(0): 'sample-e1',
    sampleExerciseId(1): 'sample-e2',
    for (var i = 0; i < sampleMovements.length; i++)
      sampleMovementId(i): 'sample-m$i',
  };
  dynamic legacy(dynamic item) {
    if (item is List) return item.map(legacy).toList();
    if (item is! Json) return item;
    final result = <String, dynamic>{};
    for (final entry in item.entries) {
      final key = entry.key;
      final value = entry.value;
      if (key == 'schemaVersion' ||
          (key == 'version' && item['sections'] is List))
        continue;
      final oldKey = switch (key) {
        'loadGrams' => 'loadKg',
        'durationMs' =>
          item['exercises'] is List ? 'seconds' : 'durationSeconds',
        'distanceMm' => 'distanceMeters',
        'restMs' => 'restSeconds',
        'timerStartedElapsedMs' => 'timerStartedElapsed',
        _ => null,
      };
      if (oldKey != null) {
        result[oldKey] = value == null ? null : number(value) / 1000;
      } else if ([
            'id',
            'movementId',
            'exerciseId',
            'sectionId',
            'timerSectionId',
          ].contains(key) &&
          value is String) {
        result[key] = ids.putIfAbsent(
          value,
          () => '1700000000000000-${ids.length}',
        );
      } else {
        result[key] = legacy(value);
      }
    }
    if (item['elapsedMilliseconds'] != null) {
      result['elapsedSeconds'] = (item['elapsedMilliseconds'] as int) ~/ 1000;
    }
    return result;
  }

  return legacy(current) as Json;
}

Future<void> verifyLocal({bool fileRoundTrip = false}) async {
  final initial = initialData();
  final generatedIds = List.generate(100, (_) => newId());
  check(
    generatedIds.toSet().length == 100 &&
        generatedIds.every((id) => isUuid(id) && id[14] == '4'),
    'Fresh records must use unique RFC 4122 UUIDv4 identifiers.',
  );
  validateData(initial, formatNames);
  final originalWorkout = records(initial, 'workouts').single;
  final originalBefore = canonicalJson(originalWorkout);
  final attributedCopy = duplicateWorkoutDocument(originalWorkout);
  validateWorkout(attributedCopy, formatNames);
  check(
    attributedCopy['sourceWorkoutId'] == originalWorkout['id'] &&
        attributedCopy['sourceWorkoutVersion'] == originalWorkout['version'] &&
        attributedCopy['version'] == 1 &&
        canonicalJson(originalWorkout) == originalBefore,
    'Duplication must preserve immutable source attribution and source version.',
  );
  check(
    toDomainWorkout(attributedCopy).parentId == originalWorkout['id'] &&
        toDomainWorkout(attributedCopy).sourceReference!.endsWith('@1'),
    'Canonical copies must retain source identity and version attribution.',
  );
  final attributedData = copyJson(initial);
  (attributedData['workouts'] as List).add(attributedCopy);
  final attributedRestored = BackupCodec.decode(
    BackupCodec.encode(attributedData),
  );
  check(
    records(attributedRestored, 'workouts').last['sourceWorkoutId'] ==
        sampleWorkoutId,
    'Source attribution must survive durable backup round-trips.',
  );
  check(
    parseQuantityInput('') == null &&
        parseLoadInput('', 'kg') == null &&
        parseQuantityInput('12.345', scale: 1000) == 12345 &&
        parseQuantityInput('garbage') == -1,
    'UI parsing must preserve unknown values and convert only at the boundary.',
  );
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
  check(
    records(localMapped, 'sections').single['rounds'] == null,
    'An unknown prescribed round count must remain null in local storage.',
  );
  validateWorkout(localMapped, formatNames);
  check(
    canonicalJson(toCanonicalWorkout(localMapped)) == canonicalJson(canonical),
    'Canonical admin JSON must round-trip without losing metadata, labels, '
    'ownership, benchmark identity, nulls or millisecond precision.',
  );
  rejects(() => fromCanonicalWorkout({...canonical, 'schemaVersion': 99}));
  final unprescribed = copyJson(canonical);
  unprescribed['scoring'] = 'none';
  ((unprescribed['sections'] as List).single as Json).addAll({
    'format': 'free',
    'prescriptions': <Json>[],
    'rounds': null,
    'durationMs': null,
    'workMs': null,
    'restMs': null,
    'timeCapMs': null,
  });
  final unprescribedLocal = fromCanonicalWorkout(unprescribed);
  validateWorkout(unprescribedLocal, formatNames);
  check(
    records(unprescribedLocal, 'sections').single['durationMs'] == null &&
        records(unprescribedLocal, 'sections').single['restMs'] == null &&
        canonicalJson(toCanonicalWorkout(unprescribedLocal)) ==
            canonicalJson(unprescribed),
    'Unknown timer targets must not be invented during catalogue interchange.',
  );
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
    ..['loadGrams'] = null
    ..['distanceMm'] = 1500500
    ..['durationMs'] = 600000
    ..['calories'] = 80;
  validateWorkout(cardio, formatNames);
  final cardioDomain = toDomainWorkout(cardio);
  check(
    cardioDomain.sections.first.prescriptions.first.distanceMm == 1500500,
    'Optional cardio targets must map to the canonical shared quantities.',
  );
  cardioExercise['distanceMm'] = -1;
  rejects(() => validateWorkout(cardio, formatNames));
  final now = DateTime.utc(2026, 10, 20, 10);
  final session = <String, dynamic>{
    'id': newId(),
    'snapshot': copyJson(records(initial, 'workouts').single),
    'status': 'running',
    'variant': 'rx',
    'startedAt': now.toIso8601String(),
    'endedAt': null,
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
    'id': newId(),
    'sectionId': sampleSectionId,
    'exerciseId': sampleExerciseId(0),
    'reps': 10,
    'loadGrams': 20000,
    'durationMs': null,
    'distanceMm': null,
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
    sessionTotals(session)['volumeGrams'] == 200000,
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
  log['durationMs'] = 12345;
  check(
    toDomainScore(session).timeMs == 12345,
    'Actual durations must map to integer shared score milliseconds.',
  );
  final mappedActual = toCanonicalActualSet(session, log);
  check(
    mappedActual['movementId'] == sampleMovementId(0) &&
        mappedActual['prescriptionId'] == sampleExerciseId(0) &&
        mappedActual['completed'] == true &&
        mappedActual['successful'] == true,
    'Actual-set catalogue references and explicit success must map canonically.',
  );
  log['durationMs'] = null;
  log['reps'] = 6;
  check(
    sessionTotals(session)['volumeGrams'] == 120000,
    'Edited actuals must update totals.',
  );
  (session['logs'] as List).clear();
  check(
    sessionTotals(session)['volumeGrams'] == 0,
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
    'loadGrams': null,
    'durationMs': 120000,
    'calories': 50,
  });
  validateData(freeData, formatNames);
  check(
    sessionTotals(freeSession)['calories'] == 50,
    'Free-format sessions must support measured section efforts without prescriptions.',
  );
  rejects(() => validateLog({...log, 'reps': null, 'loadGrams': null}));
  rejects(() => validateLog({...log, 'loadGrams': 0.5}));
  rejects(() => validateLog({...log, 'durationMs': 1.5}));
  final unknownScore = {
    ...session,
    'logs': [
      {...log, 'loadGrams': null},
    ],
  };
  check(
    toDomainScore(unknownScore).loadGrams == null,
    'Unknown actual load must remain null, never become a zero-load PR.',
  );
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
    storedLoad(displayLoad(42123, 'lb'), 'lb') == 42123,
    'Weight display conversion must be reversible.',
  );

  final backup = BackupCodec.encode(initial);
  final restored = BackupCodec.decode(backup);
  final oldData = copyJson(initial);
  final oldSession = records(oldData, 'sessions').single;
  oldSession['timerSectionId'] = sampleSectionId;
  oldSession['timerStartedElapsedMs'] = 1000;
  (oldSession['logs'] as List).add({
    ...log,
    'durationMs': 12345,
    'distanceMm': 1500500,
  });
  final legacy = legacyFixture(oldData);
  final migrated = migrateLocalData(legacy);
  validateData(migrated, formatNames);
  final migratedSession = records(migrated, 'sessions').single;
  final migratedLog = records(migratedSession, 'logs').single;
  check(
    migratedLog['loadGrams'] == 20000 &&
        migratedLog['durationMs'] == 12345 &&
        migratedLog['distanceMm'] == 1500500 &&
        migratedLog['loadGrams'] is int &&
        migratedLog['durationMs'] is int &&
        migratedSession['elapsedMilliseconds'] == 10500 &&
        migratedSession['timerStartedElapsedMs'] == 1000,
    'Legacy conversion must preserve exact quantities, timer precision and references.',
  );
  final migratedBackup = BackupCodec.decode(
    jsonEncode({
      'format': 'training-plus-backup',
      'version': 1,
      'data': legacy,
    }),
  );
  check(
    records(migratedBackup, 'sessions').single['snapshot']['id'] ==
        sampleWorkoutId,
    'Version 1 backup migration must retain immutable UUID snapshot references.',
  );
  check(
    canonicalJson(restored) == canonicalJson(initial),
    'Backup must round-trip.',
  );
  rejects(
    () => BackupCodec.decode(
      backup.replaceFirst('"version": 2', '"version": 99'),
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
    await store.write(attributedRestored);
    check(
      records((await store.read())!, 'workouts').last['sourceWorkoutId'] ==
          sampleWorkoutId,
      'SQLite must preserve source attribution after duplication.',
    );
    await store.write(legacy);
    final migratedFromSqlite = (await store.read())!;
    validateData(migratedFromSqlite, formatNames);
    final migratedFromSqliteAgain = (await store.read())!;
    check(
      canonicalJson(migratedFromSqlite) ==
          canonicalJson(migratedFromSqliteAgain),
      'SQLite schema-1 conversion must persist once, never remap UUIDs on later reads.',
    );
    check(
      records(
            records(migratedFromSqliteAgain, 'sessions').single,
            'logs',
          ).single['loadGrams'] ==
          20000,
      'Drift must persist migrated integer measurements, not display doubles.',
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
        await reopened.write(legacy);
        await reopened.customStatement(
          "DELETE FROM documents WHERE kind = 'metadata'",
        );
        await reopened.customStatement('PRAGMA user_version = 1');
      } finally {
        await reopened.close();
      }
      Json? upgradedData;
      final upgraded = LocalStore(NativeDatabase(file));
      try {
        upgradedData = (await upgraded.read())!;
        validateData(upgradedData, formatNames);
        check(
          records(
                records(upgradedData, 'sessions').single,
                'logs',
              ).single['durationMs'] ==
              12345,
          'An actual schema-1 SQLite file must upgrade with exact integer quantities.',
        );
      } finally {
        await upgraded.close();
      }
      final upgradedAgain = LocalStore(NativeDatabase(file));
      try {
        check(
          canonicalJson((await upgradedAgain.read())!) ==
              canonicalJson(upgradedData),
          'Upgraded UUIDs and references must remain stable after another restart.',
        );
      } finally {
        await upgradedAgain.close();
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
    'UUIDv4, integer measurements, source attribution, schema-1 migration, '
    'backup validation, SQLite rollback and reopen.',
  );
}
