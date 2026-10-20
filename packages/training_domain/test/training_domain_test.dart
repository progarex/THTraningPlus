import 'dart:convert';
import 'dart:io';

import 'package:test/test.dart';
import 'package:training_domain/training_domain.dart';

Movement movement({bool bodyweight = false}) => Movement(
  id: 'squat',
  labels: {'en': 'Squat', 'ru': 'Присед'},
  source: MovementSource.original,
  bodyweight: bodyweight,
);

Workout workout({
  int? reps = 5,
  int? load = 50000,
  int rounds = 1,
  bool bodyweight = false,
  WorkoutFormat format = WorkoutFormat.strength,
  Scoring scoring = Scoring.load,
}) => Workout(
  id: 'workout',
  title: 'Practice',
  scoring: scoring,
  movements: [movement(bodyweight: bodyweight)],
  sections: [
    WorkoutSection(
      id: 'main',
      title: 'Main',
      format: format,
      rounds: rounds,
      durationMs: format == WorkoutFormat.amrap ? 600000 : null,
      prescriptions: [
        Prescription(id: 'p', movementId: 'squat', reps: reps, loadGrams: load),
      ],
    ),
  ],
);

ActualSet actual({
  String id = 'set',
  int? reps = 5,
  int? load = 50000,
  bool completed = true,
  bool successful = true,
  bool omitted = false,
}) => ActualSet(
  id: id,
  sectionId: 'main',
  prescriptionId: 'p',
  movementId: 'squat',
  reps: reps,
  loadGrams: load,
  completed: completed,
  successful: successful,
  omitted: omitted,
);

WorkoutResult result({
  Workout? snapshot,
  List<ActualSet>? sets,
  bool finished = true,
  ResultScore? score,
  ClassificationDecision? override,
}) => WorkoutResult(
  id: 'result',
  workout: snapshot ?? workout(),
  sets: sets ?? [actual()],
  score: score ?? ResultScore(loadGrams: 50000),
  finished: finished,
  recordedAtMs: 1000,
  classificationOverride: override,
);

ClockSample clock(int wall, int uptime, [String boot = 'boot-1']) =>
    ClockSample(wallMs: wall, uptimeMs: uptime, bootId: boot);

void main() {
  group('snapshots and validation', () {
    test('all enum names and canonical units survive a JSON round trip', () {
      expect(WorkoutFormat.values.map((v) => v.name), [
        'strength',
        'forTime',
        'amrap',
        'emom',
        'intervals',
        'tabata',
        'chipper',
        'maxEffort',
        'cardio',
        'notes',
        'free',
      ]);
      final original = result();
      final restored = WorkoutResult.fromJson(
        jsonDecode(jsonEncode(original.toJson())) as Map<String, dynamic>,
      );
      expect(restored.toJson(), original.toJson());
      expect(restored.frozenFingerprint, original.frozenFingerprint);
      expect(restored.workout.movements.single.label('ru-RU'), 'Присед');
      expect(restored.workout.movements.single.label('fr'), 'Squat');
    });

    test('input collections are copied and nested snapshots are immutable', () {
      final labels = {'en': 'Original'};
      final moves = [Movement(id: 'm', labels: labels)];
      final prescriptions = [Prescription(id: 'p', movementId: 'm', reps: 1)];
      final sections = [
        WorkoutSection(
          id: 's',
          title: '',
          format: WorkoutFormat.strength,
          prescriptions: prescriptions,
        ),
      ];
      final frozen = Workout(
        id: 'w',
        title: 'Original',
        scoring: Scoring.reps,
        movements: moves,
        sections: sections,
      );
      labels['en'] = 'Changed';
      moves.clear();
      prescriptions.clear();
      sections.clear();
      expect(frozen.movements.single.label('en'), 'Original');
      expect(frozen.sections.single.prescriptions.single.reps, 1);
      expect(() => frozen.sections.clear(), throwsUnsupportedError);
      expect(
        () => frozen.movements.single.labels['en'] = 'x',
        throwsUnsupportedError,
      );
    });

    test('null remains unknown and explicit zero remains zero', () {
      final p = Prescription(id: 'p', movementId: 'm', loadGrams: 0);
      final restored = Prescription.fromJson(p.toJson());
      expect(restored.loadGrams, 0);
      expect(restored.reps, isNull);
      expect(
        () => Prescription(id: 'p', movementId: 'm', reps: -1),
        throwsArgumentError,
      );
      expect(
        () =>
            Prescription.fromJson({'id': 'p', 'movementId': 'm', 'reps': 1.5}),
        throwsFormatException,
      );
    });

    test(
      'movement and workout metadata round-trip with immutable collections',
      () {
        final metrics = [Metric.reps, Metric.loadGrams];
        final m = Movement(
          id: 'weighted',
          labels: {'en': 'Weighted movement'},
          category: 'strength',
          defaultUnit: 'kg',
          trackedMetrics: metrics,
          loadType: LoadType.external,
          parentId: 'base',
          ownerId: 'athlete',
          sourceReference: 'local:base',
        );
        metrics.clear();
        expect(m.trackedMetrics, hasLength(2));
        expect(Movement.fromJson(m.toJson()).toJson(), m.toJson());
        expect(
          Movement(
            id: 'assisted',
            labels: {'en': 'Assisted'},
            loadType: LoadType.assisted,
          ).bodyweight,
          isTrue,
        );
        final json = workout().toJson()
          ..['category'] = 'strength'
          ..['difficulty'] = 'intermediate'
          ..['equipment'] = ['barbell']
          ..['tags'] = ['practice']
          ..['source'] = 'original'
          ..['version'] = 2
          ..['benchmarkKey'] = 'practice-v2'
          ..['ownerId'] = 'athlete';
        final w = Workout.fromJson(json);
        expect(w.toJson(), json);
        expect(() => w.tags.add('mutable'), throwsUnsupportedError);
        expect(
          () => Movement(id: 'm', labels: {'en': 'M'}, defaultUnit: 'unknown'),
          throwsArgumentError,
        );
        expect(
          () => Movement(id: 'm', labels: {'en': 'M'}, parentId: 'm'),
          throwsArgumentError,
        );
      },
    );

    test('format-specific required fields and scoring are checked', () {
      final p = Prescription(id: 'p', movementId: 'm', reps: 1);
      expect(
        () => WorkoutSection(
          id: 's',
          title: '',
          format: WorkoutFormat.amrap,
          prescriptions: [p],
        ),
        throwsArgumentError,
      );
      expect(
        () => WorkoutSection(
          id: 's',
          title: '',
          format: WorkoutFormat.emom,
          rounds: 0,
          workMs: 60000,
          prescriptions: [p],
        ),
        throwsArgumentError,
      );
      expect(
        () => WorkoutSection(
          id: 's',
          title: '',
          format: WorkoutFormat.intervals,
          rounds: 4,
          workMs: 30000,
          prescriptions: [p],
        ),
        throwsArgumentError,
      );
      expect(
        WorkoutSection(
          id: 's',
          title: '',
          format: WorkoutFormat.intervals,
          rounds: 4,
          workMs: 30000,
          restMs: 0,
          prescriptions: [p],
        ).restMs,
        0,
      );
      expect(() => workout(scoring: Scoring.time), throwsArgumentError);
      expect(
        () => WorkoutSection(
          id: 's',
          title: '',
          format: WorkoutFormat.notes,
          prescriptions: [p],
        ),
        throwsArgumentError,
      );
    });

    test('each supported format has a valid serializable fixture', () {
      for (final format in WorkoutFormat.values) {
        final interval = {
          WorkoutFormat.emom,
          WorkoutFormat.intervals,
          WorkoutFormat.tabata,
        }.contains(format);
        final section = WorkoutSection(
          id: format.name,
          title: format.name,
          format: format,
          rounds: interval ? 8 : null,
          workMs: interval ? 20000 : null,
          restMs: interval && format != WorkoutFormat.emom ? 10000 : null,
          durationMs: format == WorkoutFormat.amrap ? 600000 : null,
          prescriptions: format == WorkoutFormat.notes
              ? []
              : [Prescription(id: 'p', movementId: 'squat', reps: 5)],
        );
        final fixture = Workout(
          id: format.name,
          title: format.name,
          scoring: Scoring.none,
          movements: [movement()],
          sections: [section],
        );
        expect(Workout.fromJson(fixture.toJson()).toJson(), fixture.toJson());
      }
    });

    test('invalid references, duplicate IDs and broken success flags fail', () {
      expect(
        () => Workout(
          id: 'w',
          title: 'x',
          scoring: Scoring.none,
          movements: [],
          sections: [
            WorkoutSection(
              id: 's',
              title: '',
              format: WorkoutFormat.strength,
              prescriptions: [
                Prescription(id: 'p', movementId: 'unknown', reps: 5),
              ],
            ),
          ],
        ),
        throwsArgumentError,
      );
      expect(() => result(sets: [actual(), actual()]), throwsArgumentError);
      expect(() => actual(completed: false), throwsArgumentError);
      expect(() => actual(omitted: true), throwsArgumentError);
      expect(() => result(score: ResultScore()), throwsArgumentError);
      final json = result().toJson()..['frozenFingerprint'] = 'tampered';
      expect(() => WorkoutResult.fromJson(json), throwsFormatException);
      expect(
        () => Workout.fromJson(workout().toJson()..['schemaVersion'] = 99),
        throwsFormatException,
      );
    });
  });

  group('weight arithmetic', () {
    test('kg/lb use grams and round trips tolerate one gram', () {
      expect(WeightMath.toGrams(100, WeightUnit.kg), 100000);
      expect(WeightMath.toGrams(1, WeightUnit.lb), 454);
      expect(WeightMath.fromGrams(453592, WeightUnit.lb), closeTo(1000, .001));
      expect(
        WeightMath.toGrams(
          WeightMath.fromGrams(50000, WeightUnit.lb),
          WeightUnit.lb,
        ),
        50000,
      );
      expect(WeightMath.roundToIncrement(51250, 2500), 52500);
      expect(WeightMath.percentageLoad(100000, 72, 2500), 72500);
      expect(
        () => WeightMath.toGrams(double.nan, WeightUnit.kg),
        throwsArgumentError,
      );
      expect(() => WeightMath.roundToIncrement(100, 0), throwsArgumentError);
    });
    test('preferences preserve explicit units', () {
      final preferences = AthletePreferences(
        locale: 'ru',
        weightUnit: WeightUnit.lb,
        plateIncrementGrams: 2268,
        bodyweightGrams: 80000,
      );
      expect(
        AthletePreferences.fromJson(preferences.toJson()).toJson(),
        preferences.toJson(),
      );
    });
  });

  group('actual workload and classification', () {
    test(
      'fixed prescribed totals count only completed successful non-omitted sets',
      () {
        expect(result().classification.value, WorkoutClassification.prescribed);
        expect(
          result(
            snapshot: workout(rounds: 2),
            sets: [
              actual(id: '1'),
              actual(id: '2'),
            ],
          ).classification.value,
          WorkoutClassification.prescribed,
        );
        expect(
          result(
            snapshot: workout(rounds: 2),
            sets: [actual(reps: 10)],
          ).classification.value,
          WorkoutClassification.scaled,
        );
        expect(
          result(sets: [actual(load: 40000)]).classification.value,
          WorkoutClassification.scaled,
        );
        expect(
          result(sets: [actual(reps: null)]).classification.value,
          WorkoutClassification.scaled,
        );
        expect(
          result(
            sets: [actual(completed: false, successful: false)],
          ).successfulSets,
          isEmpty,
        );
        expect(
          result(
            sets: [actual(completed: false, successful: false)],
          ).classification.value,
          WorkoutClassification.scaled,
        );
        expect(
          result(
            sets: [actual(completed: false, successful: false, omitted: true)],
          ).classification.value,
          WorkoutClassification.scaled,
        );
      },
    );
    test('unfinished/incomplete cannot automatically claim prescribed', () {
      expect(
        result(finished: false).classification.value,
        WorkoutClassification.unclassified,
      );
      final json = workout().toJson()..['incomplete'] = true;
      expect(
        result(snapshot: Workout.fromJson(json)).classification.value,
        WorkoutClassification.unclassified,
      );
    });
    test('manual classification persists its source and required reason', () {
      final override = ClassificationDecision(
        value: WorkoutClassification.scaled,
        source: ClassificationSource.manual,
        reason: 'Changed range of motion',
      );
      final r = result(override: override);
      expect(r.classification.source, ClassificationSource.manual);
      expect(
        WorkoutResult.fromJson(r.toJson()).classification.reason,
        override.reason,
      );
      expect(
        () => ClassificationDecision(
          value: WorkoutClassification.prescribed,
          source: ClassificationSource.manual,
          reason: '',
        ),
        throwsArgumentError,
      );
    });
  });

  group('records', () {
    test('measured vs Epley and the ten-rep boundary are explicit', () {
      final records = recordsForResults([result()]);
      expect(
        records.firstWhere((r) => r.kind == RecordKind.measuredLoad).value,
        50000,
      );
      final estimated = records.firstWhere(
        (r) => r.kind == RecordKind.estimatedOneRepMax,
      );
      expect(estimated.value, 58333);
      expect(estimated.calculation, RecordCalculation.epley);
      expect(
        TrainingRecord.fromJson(estimated.toJson()).toJson(),
        estimated.toJson(),
      );
      expect(
        recordsForResults([
          result(sets: [actual(reps: 10)]),
        ]).any((r) => r.kind == RecordKind.estimatedOneRepMax),
        isTrue,
      );
      expect(
        recordsForResults([
          result(sets: [actual(reps: 11)]),
        ]).any((r) => r.kind == RecordKind.estimatedOneRepMax),
        isFalse,
      );
      final one = recordsForResults([
        result(sets: [actual(reps: 1)]),
      ]).firstWhere((r) => r.kind == RecordKind.estimatedOneRepMax);
      expect(one.value, 50000);
      expect(one.calculation, RecordCalculation.measured);
    });
    test(
      'unfinished, unsuccessful, omitted and zero-rep loads do not create records',
      () {
        expect(recordsForResults([result(finished: false)]), isEmpty);
        expect(
          recordsForResults([
            result(sets: [actual(successful: false)]),
          ]),
          isEmpty,
        );
        expect(
          recordsForResults([
            result(
              sets: [
                actual(completed: false, successful: false, omitted: true),
              ],
            ),
          ]),
          isEmpty,
        );
        expect(
          recordsForResults([
            result(sets: [actual(reps: 0)]),
          ]),
          isEmpty,
        );
        final bw = recordsForResults([
          result(
            snapshot: workout(bodyweight: true, load: 0),
            sets: [actual(load: 0)],
          ),
        ]);
        expect(bw.map((r) => r.kind), [RecordKind.reps]);
        expect(
          recordsForResults([
            result(
              snapshot: workout(bodyweight: true, load: 0),
              sets: [actual(load: 0, successful: false)],
            ),
          ]),
          isEmpty,
        );
      },
    );
  });

  group('benchmark comparisons', () {
    Workout timed({int reps = 5}) => workout(
      format: WorkoutFormat.forTime,
      scoring: Scoring.time,
      reps: reps,
    );
    WorkoutResult timedResult(
      int time, {
      Workout? snapshot,
      List<ActualSet>? sets,
      ClassificationDecision? override,
    }) => result(
      snapshot: snapshot ?? timed(),
      score: ResultScore(timeMs: time),
      sets: sets,
      override: override,
    );

    test('same frozen workload compares lower time as better', () {
      expect(compareBenchmarks(timedResult(10000), timedResult(12000)), 1);
      expect(compareBenchmarks(timedResult(12000), timedResult(10000)), -1);
      expect(compareBenchmarks(timedResult(10000), timedResult(10000)), 0);
      expect(
        compareBenchmarks(
          timedResult(10000, snapshot: timed(reps: 6)),
          timedResult(12000),
        ),
        isNull,
      );
      final otherKey = timed().toJson()..['benchmarkKey'] = 'another-benchmark';
      expect(
        compareBenchmarks(
          timedResult(10000, snapshot: Workout.fromJson(otherKey)),
          timedResult(12000),
        ),
        isNull,
      );
    });
    test('manual labels never make differing actual workloads comparable', () {
      final override = ClassificationDecision(
        value: WorkoutClassification.prescribed,
        source: ClassificationSource.manual,
        reason: 'Athlete override',
      );
      expect(
        compareBenchmarks(
          timedResult(10000, override: override, sets: [actual(reps: 2)]),
          timedResult(12000, override: override),
        ),
        isNull,
      );
      // Duplicate identical sets must not collapse into one workload.
      expect(
        compareBenchmarks(
          timedResult(
            10000,
            override: override,
            sets: [
              actual(id: 'a'),
              actual(id: 'b'),
            ],
          ),
          timedResult(12000, override: override),
        ),
        isNull,
      );
      expect(
        compareBenchmarks(
          timedResult(10000, override: override, sets: [actual(reps: null)]),
          timedResult(12000, override: override),
        ),
        isNull,
      );
    });
    test(
      'AMRAP scored output can differ while prescribed load stays compatible',
      () {
        final snapshot = workout(
          format: WorkoutFormat.amrap,
          scoring: Scoring.roundsReps,
        );
        final a = result(
          snapshot: snapshot,
          sets: [actual(reps: 25)],
          score: ResultScore(rounds: 5, reps: 0),
        );
        final b = result(
          snapshot: snapshot,
          sets: [actual(reps: 20)],
          score: ResultScore(rounds: 4, reps: 0),
        );
        expect(compareBenchmarks(a, b), 1);
        expect(
          compareBenchmarks(
            a,
            result(
              snapshot: snapshot,
              sets: [actual(reps: 20, load: 40000)],
              score: ResultScore(rounds: 4, reps: 0),
            ),
          ),
          isNull,
        );
      },
    );
  });

  group('persisted timer anchors', () {
    test('uptime, not forward wall-clock jumps, advances elapsed time', () {
      final running = PersistentTimer(targetMs: 10000).start(clock(1000, 100));
      final restored = PersistentTimer.fromJson(
        jsonDecode(jsonEncode(running.toJson())) as Map<String, dynamic>,
      );
      expect(restored.sample(clock(900000, 1100)).elapsedMs, 1000);
      final paused = restored.pause(clock(2000, 1100));
      expect(paused.status, TimerStatus.paused);
      expect(
        paused.start(clock(5000, 4100)).sample(clock(6000, 5100)).elapsedMs,
        2000,
      );
      expect(restored.sample(clock(20000, 20100)).status, TimerStatus.finished);
      expect(restored.sample(clock(20000, 20100)).elapsedMs, 10000);
    });
    test('backward wall time requires explicit persisted confirmation', () {
      final running = PersistentTimer().start(clock(10000, 1000));
      final recovery = running.sample(clock(9999, 1100));
      expect(recovery.status, TimerStatus.needsConfirmation);
      expect(recovery.recoveryReason, TimerRecoveryReason.backwardWallClock);
      expect(recovery.elapsedMs, 0);
      expect(
        recovery.sample(clock(20000, 2000)).status,
        TimerStatus.needsConfirmation,
      );
      expect(() => recovery.start(clock(20000, 2000)), throwsStateError);
      final restored = PersistentTimer.fromJson(recovery.toJson());
      final accepted = restored.confirmRecovery(
        acceptedElapsedMs: 500,
        now: clock(20000, 2000),
        resume: true,
      );
      expect(accepted.sample(clock(20100, 2100)).elapsedMs, 600);
    });
    test(
      'boot changes and uptime reset require confirmation even if wall advances',
      () {
        final running = PersistentTimer().start(clock(10000, 1000));
        expect(
          running.sample(clock(20000, 100, 'boot-2')).recoveryReason,
          TimerRecoveryReason.rebootOrClockReset,
        );
        expect(
          running.sample(clock(20000, 999)).status,
          TimerStatus.needsConfirmation,
        );
        expect(
          () => running.confirmRecovery(
            acceptedElapsedMs: 0,
            now: clock(20000, 2000),
          ),
          throwsStateError,
        );
      },
    );
    test('finish and reset preserve countdown configuration', () {
      final stopped = PersistentTimer(
        targetMs: 10000,
      ).start(clock(10000, 1000)).finish(clock(11000, 2000));
      expect(stopped.status, TimerStatus.finished);
      expect(stopped.elapsedMs, 1000);
      expect(stopped.reset().status, TimerStatus.idle);
      expect(stopped.reset().elapsedMs, 0);
      expect(stopped.reset().targetMs, 10000);
      expect(
        () => PersistentTimer(
          status: TimerStatus.needsConfirmation,
          recoveryReason: TimerRecoveryReason.rebootOrClockReset,
        ),
        throwsArgumentError,
      );
    });
  });

  test(
    'original packaged seed has exactly four movements and three incomplete workouts',
    () {
      final json =
          jsonDecode(File('assets/seed.json').readAsStringSync())
              as Map<String, dynamic>;
      final seed = SeedFixture.fromJson(json);
      expect(seed.seedId, 'original-samples');
      expect(seed.seedVersion, 1);
      expect(seed.movements, hasLength(4));
      expect(seed.workouts, hasLength(3));
      expect(seed.incomplete, isTrue);
      expect(seed.workouts.every((w) => w.incomplete), isTrue);
      expect(
        seed.movements.every((m) => m.source == MovementSource.original),
        isTrue,
      );
      expect(SeedFixture.fromJson(seed.toJson()).toJson(), seed.toJson());
    },
  );
}
