library training_domain;

import 'dart:convert';

enum WorkoutFormat {
  strength,
  forTime,
  amrap,
  emom,
  intervals,
  tabata,
  chipper,
  maxEffort,
  cardio,
  notes,
  free,
}

enum Scoring {
  none,
  time,
  roundsReps,
  load,
  reps,
  distance,
  calories,
  passFail,
}

/// Every stored quantity is an integer; null means unknown, not zero.
enum Metric { loadGrams, durationMs, distanceMm, reps, calories, rounds }

enum WeightUnit { kg, lb }

enum MovementSource { original, user, imported }

enum LoadType { external, bodyweight, assisted, machine }

enum WorkoutClassification { prescribed, scaled, custom, unclassified }

enum ClassificationSource { automatic, manual }

enum RecordKind { measuredLoad, estimatedOneRepMax, reps, distance, duration }

enum RecordCalculation { measured, epley }

enum TimerStatus { idle, running, paused, finished, needsConfirmation }

enum TimerRecoveryReason { backwardWallClock, rebootOrClockReset }

T _enum<T extends Enum>(List<T> values, Object? value) => values.firstWhere(
  (e) => e.name == value,
  orElse: () => throw FormatException('Unknown enum value: $value'),
);
Map<String, dynamic> _map(Object? value) =>
    Map<String, dynamic>.from(value as Map);
List<Map<String, dynamic>> _maps(Object? value) =>
    (value as List).map(_map).toList();
int? _int(Map<String, dynamic> json, String key) {
  final value = json[key];
  if (value == null) return null;
  if (value is! int) throw FormatException('$key must be an integer');
  return value;
}

void _id(String value, String name) {
  if (value.trim().isEmpty) throw ArgumentError('$name must not be empty');
}

void _nonnegative(int? value, String name) {
  if (value != null && value < 0)
    throw ArgumentError('$name must be nonnegative');
}

void _positive(int? value, String name) {
  if (value == null || value <= 0)
    throw ArgumentError('$name must be positive');
}

void _unique(Iterable<String> values, String name) {
  final list = values.toList();
  if (list.toSet().length != list.length)
    throw ArgumentError('Duplicate $name');
}

class Movement {
  final String id;
  final Map<String, String> labels;
  final MovementSource source;
  final bool bodyweight;
  final String category;
  final String defaultUnit;
  final List<Metric> trackedMetrics;
  final LoadType loadType;
  final String? parentId;
  final String? ownerId;
  final String? sourceReference;

  Movement({
    required this.id,
    required Map<String, String> labels,
    this.source = MovementSource.user,
    bool bodyweight = false,
    this.category = 'general',
    this.defaultUnit = 'reps',
    List<Metric> trackedMetrics = const [Metric.reps],
    LoadType? loadType,
    this.parentId,
    this.ownerId,
    this.sourceReference,
  }) : labels = Map.unmodifiable(labels),
       trackedMetrics = List.unmodifiable(trackedMetrics),
       bodyweight =
           bodyweight ||
           loadType == LoadType.bodyweight ||
           loadType == LoadType.assisted,
       loadType =
           loadType ?? (bodyweight ? LoadType.bodyweight : LoadType.external) {
    _id(id, 'movement id');
    _id(category, 'category');
    if (!{
      'reps',
      'g',
      'kg',
      'lb',
      'ms',
      's',
      'min',
      'mm',
      'm',
      'km',
      'calories',
      'rounds',
    }.contains(defaultUnit)) {
      throw ArgumentError('Unsupported default unit');
    }
    _unique(trackedMetrics.map((m) => m.name), 'tracked metric');
    if (trackedMetrics.isEmpty)
      throw ArgumentError('Tracked metrics are required');
    for (final entry in {
      'parentId': parentId,
      'ownerId': ownerId,
      'sourceReference': sourceReference,
    }.entries) {
      if (entry.value != null) _id(entry.value!, entry.key);
    }
    if (parentId == id)
      throw ArgumentError('Movement cannot be its own parent');
    if (this.bodyweight && this.loadType == LoadType.machine) {
      throw ArgumentError('Machine load cannot also be bodyweight');
    }
    if (labels.isEmpty ||
        labels.entries.any(
          (e) => e.key.trim().isEmpty || e.value.trim().isEmpty,
        )) {
      throw ArgumentError('At least one nonempty localized label is required');
    }
  }

  String label(String locale) =>
      labels[locale] ??
      labels[locale.split(RegExp('[-_]')).first] ??
      labels['en'] ??
      labels.values.first;
  Map<String, dynamic> toJson() => {
    'id': id,
    'labels': labels,
    'source': source.name,
    'bodyweight': bodyweight,
    'category': category,
    'defaultUnit': defaultUnit,
    'trackedMetrics': trackedMetrics.map((m) => m.name).toList(),
    'loadType': loadType.name,
    'parentId': parentId,
    'ownerId': ownerId,
    'sourceReference': sourceReference,
  };
  factory Movement.fromJson(Map<String, dynamic> json) => Movement(
    id: json['id'] as String,
    labels: Map<String, String>.from(json['labels'] as Map),
    source: _enum(MovementSource.values, json['source']),
    bodyweight: json['bodyweight'] as bool? ?? false,
    category: json['category'] as String? ?? 'general',
    defaultUnit: json['defaultUnit'] as String? ?? 'reps',
    trackedMetrics: json['trackedMetrics'] == null
        ? const [Metric.reps]
        : (json['trackedMetrics'] as List)
              .map((v) => _enum(Metric.values, v))
              .toList(),
    loadType: json['loadType'] == null
        ? null
        : _enum(LoadType.values, json['loadType']),
    parentId: json['parentId'] as String?,
    ownerId: json['ownerId'] as String?,
    sourceReference: json['sourceReference'] as String?,
  );
}

class Prescription {
  final String id;
  final String movementId;
  final int? reps;
  final int? loadGrams;
  final int? durationMs;
  final int? distanceMm;
  final int? calories;

  Prescription({
    required this.id,
    required this.movementId,
    this.reps,
    this.loadGrams,
    this.durationMs,
    this.distanceMm,
    this.calories,
  }) {
    _id(id, 'prescription id');
    _id(movementId, 'movement id');
    for (final entry in quantities.entries) {
      _nonnegative(entry.value, entry.key.name);
    }
  }

  Map<Metric, int?> get quantities => {
    Metric.reps: reps,
    Metric.loadGrams: loadGrams,
    Metric.durationMs: durationMs,
    Metric.distanceMm: distanceMm,
    Metric.calories: calories,
  };
  Map<String, dynamic> toJson() => {
    'id': id,
    'movementId': movementId,
    'reps': reps,
    'loadGrams': loadGrams,
    'durationMs': durationMs,
    'distanceMm': distanceMm,
    'calories': calories,
  };
  factory Prescription.fromJson(Map<String, dynamic> json) => Prescription(
    id: json['id'] as String,
    movementId: json['movementId'] as String,
    reps: _int(json, 'reps'),
    loadGrams: _int(json, 'loadGrams'),
    durationMs: _int(json, 'durationMs'),
    distanceMm: _int(json, 'distanceMm'),
    calories: _int(json, 'calories'),
  );
}

class WorkoutSection {
  final String id;
  final String title;
  final WorkoutFormat format;
  final List<Prescription> prescriptions;
  final int? rounds;
  final int? durationMs;
  final int? workMs;
  final int? restMs;
  final int? timeCapMs;
  final String notes;

  WorkoutSection({
    required this.id,
    required this.title,
    required this.format,
    List<Prescription> prescriptions = const [],
    this.rounds,
    this.durationMs,
    this.workMs,
    this.restMs,
    this.timeCapMs,
    this.notes = '',
  }) : prescriptions = List.unmodifiable(prescriptions) {
    _id(id, 'section id');
    _unique(prescriptions.map((p) => p.id), 'prescription id');
    for (final entry in {
      'rounds': rounds,
      'durationMs': durationMs,
      'workMs': workMs,
      'restMs': restMs,
      'timeCapMs': timeCapMs,
    }.entries) {
      _nonnegative(entry.value, entry.key);
    }
    if (rounds != null) _positive(rounds, 'rounds');
    if (durationMs != null) _positive(durationMs, 'durationMs');
    if (timeCapMs != null) _positive(timeCapMs, 'timeCapMs');
    if (workMs != null) _positive(workMs, 'workMs');
    if (format != WorkoutFormat.notes &&
        format != WorkoutFormat.free &&
        prescriptions.isEmpty) {
      throw ArgumentError('${format.name} requires prescriptions');
    }
    if (format == WorkoutFormat.amrap)
      _positive(durationMs, 'AMRAP durationMs');
    if (format == WorkoutFormat.emom ||
        format == WorkoutFormat.intervals ||
        format == WorkoutFormat.tabata) {
      _positive(rounds, 'interval rounds');
      _positive(workMs, 'interval workMs');
      if (format != WorkoutFormat.emom && restMs == null) {
        throw ArgumentError(
          'Intervals require explicit restMs (zero is valid)',
        );
      }
    }
    if (format == WorkoutFormat.notes && prescriptions.isNotEmpty) {
      throw ArgumentError('Notes sections cannot prescribe workload');
    }
  }

  Map<String, dynamic> toJson() => {
    'id': id,
    'title': title,
    'format': format.name,
    'prescriptions': prescriptions.map((p) => p.toJson()).toList(),
    'rounds': rounds,
    'durationMs': durationMs,
    'workMs': workMs,
    'restMs': restMs,
    'timeCapMs': timeCapMs,
    'notes': notes,
  };
  factory WorkoutSection.fromJson(Map<String, dynamic> json) => WorkoutSection(
    id: json['id'] as String,
    title: json['title'] as String,
    format: _enum(WorkoutFormat.values, json['format']),
    prescriptions: _maps(
      json['prescriptions'],
    ).map(Prescription.fromJson).toList(),
    rounds: _int(json, 'rounds'),
    durationMs: _int(json, 'durationMs'),
    workMs: _int(json, 'workMs'),
    restMs: _int(json, 'restMs'),
    timeCapMs: _int(json, 'timeCapMs'),
    notes: json['notes'] as String? ?? '',
  );
}

/// A self-contained snapshot: later catalog/template edits never affect history.
class Workout {
  final String id;
  final String title;
  final Scoring scoring;
  final List<Movement> movements;
  final List<WorkoutSection> sections;
  final String notes;
  final bool incomplete;
  final String category;
  final String? difficulty;
  final List<String> equipment;
  final List<String> tags;
  final String source;
  final String? sourceReference;
  final int version;
  final String? benchmarkKey;
  final String? parentId;
  final String? ownerId;

  Workout({
    required this.id,
    required this.title,
    required this.scoring,
    required List<Movement> movements,
    required List<WorkoutSection> sections,
    this.notes = '',
    this.incomplete = false,
    this.category = 'general',
    this.difficulty,
    List<String> equipment = const [],
    List<String> tags = const [],
    this.source = 'user',
    this.sourceReference,
    this.version = 1,
    this.benchmarkKey,
    this.parentId,
    this.ownerId,
  }) : movements = List.unmodifiable(movements),
       sections = List.unmodifiable(sections),
       equipment = List.unmodifiable(equipment),
       tags = List.unmodifiable(tags) {
    _id(id, 'workout id');
    _id(title, 'workout title');
    _id(category, 'category');
    _id(source, 'source');
    _positive(version, 'version');
    for (final entry in {
      'difficulty': difficulty,
      'sourceReference': sourceReference,
      'benchmarkKey': benchmarkKey,
      'parentId': parentId,
      'ownerId': ownerId,
    }.entries) {
      if (entry.value != null) _id(entry.value!, entry.key);
    }
    for (final value in [...equipment, ...tags]) {
      _id(value, 'equipment/tag');
    }
    _unique(equipment, 'equipment');
    _unique(tags, 'tag');
    if (parentId == id) throw ArgumentError('Workout cannot be its own parent');
    _unique(movements.map((m) => m.id), 'movement id');
    _unique(sections.map((s) => s.id), 'section id');
    final ids = movements.map((m) => m.id).toSet();
    for (final section in sections) {
      if (section.prescriptions.any((p) => !ids.contains(p.movementId))) {
        throw ArgumentError('Prescription references an unknown movement');
      }
    }
    if (sections.isEmpty) throw ArgumentError('Workout requires a section');
    if (sections.every((s) => s.format == WorkoutFormat.notes) &&
        scoring != Scoring.none) {
      throw ArgumentError('Notes-only workouts cannot have a score');
    }
    if (!sections.any((s) => _supportsScoring(s.format, scoring))) {
      throw ArgumentError('Scoring is incompatible with workout formats');
    }
  }

  bool _supportsScoring(WorkoutFormat format, Scoring scoring) {
    if (scoring == Scoring.none || format == WorkoutFormat.free) return true;
    return (switch (format) {
      WorkoutFormat.strength => {Scoring.load, Scoring.reps, Scoring.passFail},
      WorkoutFormat.forTime ||
      WorkoutFormat.chipper => {Scoring.time, Scoring.passFail},
      WorkoutFormat.amrap => {
        Scoring.roundsReps,
        Scoring.reps,
        Scoring.distance,
        Scoring.calories,
      },
      WorkoutFormat.emom => {Scoring.reps, Scoring.load, Scoring.passFail},
      WorkoutFormat.intervals || WorkoutFormat.tabata => {
        Scoring.time,
        Scoring.reps,
        Scoring.distance,
        Scoring.calories,
        Scoring.passFail,
      },
      WorkoutFormat.maxEffort => {
        Scoring.load,
        Scoring.reps,
        Scoring.distance,
        Scoring.calories,
        Scoring.time,
      },
      WorkoutFormat.cardio => {
        Scoring.time,
        Scoring.distance,
        Scoring.calories,
      },
      WorkoutFormat.notes => <Scoring>{},
      WorkoutFormat.free => Scoring.values.toSet(),
    }).contains(scoring);
  }

  /// Exact canonical JSON, not a hash: no collisions and stable across devices.
  /// Cosmetic titles/labels/notes and template IDs do not define comparability.
  String get benchmarkFingerprint => jsonEncode({
    'version': 1,
    'benchmarkKey': benchmarkKey,
    'scoring': scoring.name,
    'sections': sections
        .map(
          (s) => {
            'format': s.format.name,
            'rounds': s.rounds,
            'durationMs': s.durationMs,
            'workMs': s.workMs,
            'restMs': s.restMs,
            'timeCapMs': s.timeCapMs,
            'prescriptions': s.prescriptions
                .map(
                  (p) => {
                    'movementId': p.movementId,
                    'bodyweight': movements
                        .firstWhere((m) => m.id == p.movementId)
                        .bodyweight,
                    'loadType': movements
                        .firstWhere((m) => m.id == p.movementId)
                        .loadType
                        .name,
                    ...p.quantities.map((k, v) => MapEntry(k.name, v)),
                  },
                )
                .toList(),
          },
        )
        .toList(),
  });

  Map<String, dynamic> toJson() => {
    'schemaVersion': 1,
    'id': id,
    'title': title,
    'scoring': scoring.name,
    'movements': movements.map((m) => m.toJson()).toList(),
    'sections': sections.map((s) => s.toJson()).toList(),
    'notes': notes,
    'incomplete': incomplete,
    'category': category,
    'difficulty': difficulty,
    'equipment': equipment,
    'tags': tags,
    'source': source,
    'sourceReference': sourceReference,
    'version': version,
    'benchmarkKey': benchmarkKey,
    'parentId': parentId,
    'ownerId': ownerId,
  };
  factory Workout.fromJson(Map<String, dynamic> json) {
    if (json['schemaVersion'] != 1) {
      throw FormatException('Unsupported workout schema version');
    }
    return Workout(
      id: json['id'] as String,
      title: json['title'] as String,
      scoring: _enum(Scoring.values, json['scoring']),
      movements: _maps(json['movements']).map(Movement.fromJson).toList(),
      sections: _maps(json['sections']).map(WorkoutSection.fromJson).toList(),
      notes: json['notes'] as String? ?? '',
      incomplete: json['incomplete'] as bool? ?? false,
      category: json['category'] as String? ?? 'general',
      difficulty: json['difficulty'] as String?,
      equipment: List<String>.from(json['equipment'] as List? ?? const []),
      tags: List<String>.from(json['tags'] as List? ?? const []),
      source: json['source'] as String? ?? 'user',
      sourceReference: json['sourceReference'] as String?,
      version: _int(json, 'version') ?? 1,
      benchmarkKey: json['benchmarkKey'] as String?,
      parentId: json['parentId'] as String?,
      ownerId: json['ownerId'] as String?,
    );
  }
}

class AthletePreferences {
  final String locale;
  final WeightUnit weightUnit;
  final int plateIncrementGrams;
  final int? bodyweightGrams;

  AthletePreferences({
    this.locale = 'en',
    this.weightUnit = WeightUnit.kg,
    this.plateIncrementGrams = 2500,
    this.bodyweightGrams,
  }) {
    _id(locale, 'locale');
    _positive(plateIncrementGrams, 'plateIncrementGrams');
    if (bodyweightGrams != null) _positive(bodyweightGrams, 'bodyweightGrams');
  }
  Map<String, dynamic> toJson() => {
    'locale': locale,
    'weightUnit': weightUnit.name,
    'plateIncrementGrams': plateIncrementGrams,
    'bodyweightGrams': bodyweightGrams,
  };
  factory AthletePreferences.fromJson(Map<String, dynamic> json) =>
      AthletePreferences(
        locale: json['locale'] as String,
        weightUnit: _enum(WeightUnit.values, json['weightUnit']),
        plateIncrementGrams: _int(json, 'plateIncrementGrams')!,
        bodyweightGrams: _int(json, 'bodyweightGrams'),
      );
}

class WeightMath {
  static const gramsPerPound = 453.59237;
  static int toGrams(num value, WeightUnit unit) {
    if (!value.isFinite || value < 0) throw ArgumentError('Invalid weight');
    return (value * (unit == WeightUnit.kg ? 1000 : gramsPerPound)).round();
  }

  static double fromGrams(int grams, WeightUnit unit) {
    _nonnegative(grams, 'grams');
    return grams / (unit == WeightUnit.kg ? 1000 : gramsPerPound);
  }

  /// Increment is the total bar load step (two 1.25 kg plates => 2500 g).
  static int roundToIncrement(int grams, int incrementGrams) {
    _nonnegative(grams, 'grams');
    _positive(incrementGrams, 'incrementGrams');
    return (grams / incrementGrams).round() * incrementGrams;
  }

  static int percentageLoad(int maxGrams, num percent, int incrementGrams) {
    _nonnegative(maxGrams, 'maxGrams');
    if (!percent.isFinite || percent < 0)
      throw ArgumentError('Invalid percent');
    return roundToIncrement((maxGrams * percent / 100).round(), incrementGrams);
  }
}

class ActualSet {
  final String id;
  final String sectionId;
  final String? prescriptionId;
  final String movementId;
  final int? reps;
  final int? loadGrams;
  final int? durationMs;
  final int? distanceMm;
  final int? calories;
  final bool completed;
  final bool successful;
  final bool omitted;

  ActualSet({
    required this.id,
    required this.sectionId,
    required this.movementId,
    this.prescriptionId,
    this.reps,
    this.loadGrams,
    this.durationMs,
    this.distanceMm,
    this.calories,
    this.completed = false,
    this.successful = false,
    this.omitted = false,
  }) {
    _id(id, 'set id');
    _id(sectionId, 'section id');
    _id(movementId, 'movement id');
    if (prescriptionId != null) _id(prescriptionId!, 'prescription id');
    for (final entry in quantities.entries) {
      _nonnegative(entry.value, entry.key.name);
    }
    if (omitted && (completed || successful)) {
      throw ArgumentError('Omitted sets cannot be completed or successful');
    }
    if (successful && !completed) {
      throw ArgumentError('Successful sets must be completed');
    }
  }
  bool get counts => completed && successful && !omitted;
  Map<Metric, int?> get quantities => {
    Metric.reps: reps,
    Metric.loadGrams: loadGrams,
    Metric.durationMs: durationMs,
    Metric.distanceMm: distanceMm,
    Metric.calories: calories,
  };
  Map<String, dynamic> toJson() => {
    'id': id,
    'sectionId': sectionId,
    'prescriptionId': prescriptionId,
    'movementId': movementId,
    'reps': reps,
    'loadGrams': loadGrams,
    'durationMs': durationMs,
    'distanceMm': distanceMm,
    'calories': calories,
    'completed': completed,
    'successful': successful,
    'omitted': omitted,
  };
  factory ActualSet.fromJson(Map<String, dynamic> json) => ActualSet(
    id: json['id'] as String,
    sectionId: json['sectionId'] as String,
    prescriptionId: json['prescriptionId'] as String?,
    movementId: json['movementId'] as String,
    reps: _int(json, 'reps'),
    loadGrams: _int(json, 'loadGrams'),
    durationMs: _int(json, 'durationMs'),
    distanceMm: _int(json, 'distanceMm'),
    calories: _int(json, 'calories'),
    completed: json['completed'] as bool,
    successful: json['successful'] as bool,
    omitted: json['omitted'] as bool,
  );
}

class ResultScore {
  final int? timeMs;
  final int? rounds;
  final int? reps;
  final int? loadGrams;
  final int? distanceMm;
  final int? calories;
  final bool? passed;
  ResultScore({
    this.timeMs,
    this.rounds,
    this.reps,
    this.loadGrams,
    this.distanceMm,
    this.calories,
    this.passed,
  }) {
    for (final entry in toJson().entries) {
      if (entry.value is int) _nonnegative(entry.value as int, entry.key);
    }
  }
  bool supports(Scoring scoring) => switch (scoring) {
    Scoring.none => true,
    Scoring.time => timeMs != null && timeMs! > 0,
    Scoring.roundsReps => rounds != null && reps != null,
    Scoring.load => loadGrams != null,
    Scoring.reps => reps != null,
    Scoring.distance => distanceMm != null,
    Scoring.calories => calories != null,
    Scoring.passFail => passed != null,
  };
  Map<String, dynamic> toJson() => {
    'timeMs': timeMs,
    'rounds': rounds,
    'reps': reps,
    'loadGrams': loadGrams,
    'distanceMm': distanceMm,
    'calories': calories,
    'passed': passed,
  };
  factory ResultScore.fromJson(Map<String, dynamic> json) => ResultScore(
    timeMs: _int(json, 'timeMs'),
    rounds: _int(json, 'rounds'),
    reps: _int(json, 'reps'),
    loadGrams: _int(json, 'loadGrams'),
    distanceMm: _int(json, 'distanceMm'),
    calories: _int(json, 'calories'),
    passed: json['passed'] as bool?,
  );
}

class ClassificationDecision {
  final WorkoutClassification value;
  final ClassificationSource source;
  final String reason;
  ClassificationDecision({
    required this.value,
    required this.source,
    required this.reason,
  }) {
    _id(reason, 'classification reason');
  }
  Map<String, dynamic> toJson() => {
    'value': value.name,
    'source': source.name,
    'reason': reason,
  };
  factory ClassificationDecision.fromJson(Map<String, dynamic> json) =>
      ClassificationDecision(
        value: _enum(WorkoutClassification.values, json['value']),
        source: _enum(ClassificationSource.values, json['source']),
        reason: json['reason'] as String,
      );
}

class WorkoutResult {
  final String id;
  final Workout workout;
  final List<ActualSet> sets;
  final ResultScore score;
  final bool finished;
  final int recordedAtMs;
  final ClassificationDecision? classificationOverride;
  final String frozenFingerprint;

  WorkoutResult({
    required this.id,
    required this.workout,
    required List<ActualSet> sets,
    required this.score,
    required this.finished,
    required this.recordedAtMs,
    this.classificationOverride,
  }) : sets = List.unmodifiable(sets),
       frozenFingerprint = workout.benchmarkFingerprint {
    _id(id, 'result id');
    _nonnegative(recordedAtMs, 'recordedAtMs');
    _unique(sets.map((s) => s.id), 'set id');
    if (classificationOverride != null &&
        classificationOverride!.source != ClassificationSource.manual) {
      throw ArgumentError('Override source must be manual');
    }
    if (finished && !score.supports(workout.scoring)) {
      throw ArgumentError('Finished result requires its scoring quantities');
    }
    final movementIds = workout.movements.map((m) => m.id).toSet();
    for (final set in sets) {
      if (!movementIds.contains(set.movementId)) {
        throw ArgumentError('Set references an unknown snapshot movement');
      }
      final sections = workout.sections.where((s) => s.id == set.sectionId);
      if (sections.isEmpty)
        throw ArgumentError('Set references unknown section');
      if (set.prescriptionId != null &&
          !sections.single.prescriptions.any(
            (p) => p.id == set.prescriptionId,
          )) {
        throw ArgumentError('Set references unknown prescription');
      }
    }
  }

  Iterable<ActualSet> get successfulSets => sets.where((s) => s.counts);
  ClassificationDecision get classification =>
      classificationOverride ?? classifyResult(this);
  Map<String, dynamic> toJson() => {
    'schemaVersion': 1,
    'id': id,
    'workout': workout.toJson(),
    'sets': sets.map((s) => s.toJson()).toList(),
    'score': score.toJson(),
    'finished': finished,
    'recordedAtMs': recordedAtMs,
    'classificationOverride': classificationOverride?.toJson(),
    'frozenFingerprint': frozenFingerprint,
  };
  factory WorkoutResult.fromJson(Map<String, dynamic> json) {
    if (json['schemaVersion'] != 1)
      throw FormatException('Unsupported result schema');
    final result = WorkoutResult(
      id: json['id'] as String,
      workout: Workout.fromJson(_map(json['workout'])),
      sets: _maps(json['sets']).map(ActualSet.fromJson).toList(),
      score: ResultScore.fromJson(_map(json['score'])),
      finished: json['finished'] as bool,
      recordedAtMs: _int(json, 'recordedAtMs')!,
      classificationOverride: json['classificationOverride'] == null
          ? null
          : ClassificationDecision.fromJson(
              _map(json['classificationOverride']),
            ),
    );
    if (json['frozenFingerprint'] != result.frozenFingerprint) {
      throw FormatException('Snapshot fingerprint mismatch');
    }
    return result;
  }
}

ClassificationDecision classifyResult(WorkoutResult result) {
  ClassificationDecision decision(WorkoutClassification value, String reason) =>
      ClassificationDecision(
        value: value,
        source: ClassificationSource.automatic,
        reason: reason,
      );
  if (!result.finished || result.workout.incomplete) {
    return decision(
      WorkoutClassification.unclassified,
      'Unfinished result or incomplete prescription',
    );
  }
  if (result.workout.sections.every(
    (s) => s.format == WorkoutFormat.free || s.format == WorkoutFormat.notes,
  )) {
    return decision(WorkoutClassification.custom, 'Unprescribed session');
  }
  final used = <String>{};
  for (final section in result.workout.sections) {
    for (final prescription in section.prescriptions) {
      if (prescription.quantities.values.every((v) => v == null)) {
        return decision(
          WorkoutClassification.unclassified,
          'Prescription has no defined quantities',
        );
      }
      final matching = result.successfulSets
          .where(
            (s) =>
                s.sectionId == section.id &&
                s.prescriptionId == prescription.id &&
                s.movementId == prescription.movementId,
          )
          .toList();
      if (matching.isEmpty) {
        return decision(
          WorkoutClassification.scaled,
          'Missing completed workload',
        );
      }
      if (!matching.any(
        (s) => [
          s.reps,
          s.durationMs,
          s.distanceMm,
          s.calories,
        ].any((v) => v != null && v > 0),
      )) {
        return decision(
          WorkoutClassification.scaled,
          'No completed measurable work',
        );
      }
      used.addAll(matching.map((s) => s.id));
      final variableRounds =
          section.format == WorkoutFormat.amrap ||
          section.format == WorkoutFormat.maxEffort;
      final structuredSets =
          section.format == WorkoutFormat.strength ||
          section.format == WorkoutFormat.emom ||
          section.format == WorkoutFormat.intervals ||
          section.format == WorkoutFormat.tabata;
      if (structuredSets && matching.length != (section.rounds ?? 1)) {
        return decision(
          WorkoutClassification.scaled,
          'Actual set count differs',
        );
      }
      // AMRAP/max-effort output varies, but every logged bout must keep the
      // prescribed load. Fixed workloads must match totals, including zero.
      for (final entry in prescription.quantities.entries) {
        if (entry.value == null) continue;
        final values = matching.map((s) => s.quantities[entry.key]).toList();
        if (values.any((v) => v == null)) {
          return decision(
            WorkoutClassification.scaled,
            'Unknown actual quantity',
          );
        }
        if (entry.key == Metric.loadGrams) {
          if (values.any((v) => v != entry.value)) {
            return decision(
              WorkoutClassification.scaled,
              'Actual load differs',
            );
          }
        } else if (structuredSets && values.any((v) => v != entry.value)) {
          return decision(
            WorkoutClassification.scaled,
            'Actual set quantity differs',
          );
        } else if (!variableRounds &&
            values.fold<int>(0, (a, b) => a + b!) !=
                entry.value! * (section.rounds ?? 1)) {
          return decision(
            WorkoutClassification.scaled,
            'Actual workload differs',
          );
        }
      }
    }
  }
  if (result.successfulSets.any((s) => !used.contains(s.id)) ||
      result.sets.any((s) => s.omitted || (s.completed && !s.successful))) {
    return decision(
      WorkoutClassification.scaled,
      'Changed or omitted workload',
    );
  }
  return decision(WorkoutClassification.prescribed, 'Actual workload matches');
}

class TrainingRecord {
  final String movementId;
  final RecordKind kind;
  final int value;
  final String resultId;
  final String setId;
  final int recordedAtMs;
  final RecordCalculation calculation;
  TrainingRecord({
    required this.movementId,
    required this.kind,
    required this.value,
    required this.resultId,
    required this.setId,
    required this.recordedAtMs,
    this.calculation = RecordCalculation.measured,
  }) {
    _id(movementId, 'movement id');
    _id(resultId, 'result id');
    _id(setId, 'set id');
    _positive(value, 'record value');
    _nonnegative(recordedAtMs, 'recordedAtMs');
    if (calculation == RecordCalculation.epley &&
        kind != RecordKind.estimatedOneRepMax) {
      throw ArgumentError('Only one-rep-max records may use Epley');
    }
  }
  Map<String, dynamic> toJson() => {
    'movementId': movementId,
    'kind': kind.name,
    'value': value,
    'resultId': resultId,
    'setId': setId,
    'recordedAtMs': recordedAtMs,
    'calculation': calculation.name,
  };
  factory TrainingRecord.fromJson(Map<String, dynamic> json) => TrainingRecord(
    movementId: json['movementId'] as String,
    kind: _enum(RecordKind.values, json['kind']),
    value: _int(json, 'value')!,
    resultId: json['resultId'] as String,
    setId: json['setId'] as String,
    recordedAtMs: _int(json, 'recordedAtMs')!,
    calculation: _enum(RecordCalculation.values, json['calculation']),
  );
}

/// Estimates use Epley for 2..10 reps; a single rep is measured, never inflated.
/// Bodyweight movements may produce rep/distance/time records, not load records.
List<TrainingRecord> recordsForResults(Iterable<WorkoutResult> results) {
  final best = <String, TrainingRecord>{};
  for (final result in results.where((r) => r.finished)) {
    for (final set in result.successfulSets) {
      final movement = result.workout.movements.firstWhere(
        (m) => m.id == set.movementId,
      );
      void add(
        RecordKind kind,
        int? value, [
        RecordCalculation calculation = RecordCalculation.measured,
      ]) {
        if (value == null || value <= 0) return;
        final key = '${movement.id}:${kind.name}';
        final previous = best[key];
        if (previous == null || value > previous.value) {
          best[key] = TrainingRecord(
            movementId: movement.id,
            kind: kind,
            value: value,
            resultId: result.id,
            setId: set.id,
            recordedAtMs: result.recordedAtMs,
            calculation: calculation,
          );
        }
      }

      if (!movement.bodyweight && set.reps != null && set.reps! > 0) {
        add(RecordKind.measuredLoad, set.loadGrams);
        if (set.loadGrams != null && set.reps! <= 10) {
          add(
            RecordKind.estimatedOneRepMax,
            set.reps == 1
                ? set.loadGrams
                : (set.loadGrams! * (1 + set.reps! / 30)).round(),
            set.reps == 1
                ? RecordCalculation.measured
                : RecordCalculation.epley,
          );
        }
      }
      add(RecordKind.reps, set.reps);
      add(RecordKind.distance, set.distanceMm);
      add(RecordKind.duration, set.durationMs);
    }
  }
  return List.unmodifiable(best.values);
}

/// Positive means [candidate] is better; null means not safely comparable.
int? compareBenchmarks(WorkoutResult candidate, WorkoutResult baseline) {
  if (!candidate.finished ||
      !baseline.finished ||
      candidate.workout.incomplete ||
      baseline.workout.incomplete ||
      candidate.frozenFingerprint != baseline.frozenFingerprint ||
      candidate.workout.scoring == Scoring.none ||
      candidate.classification.value != baseline.classification.value ||
      candidate.classification.value == WorkoutClassification.unclassified) {
    return null;
  }
  // Manual labels cannot make differing scaled workloads comparable.
  final actualA = _actualFingerprint(candidate);
  final actualB = _actualFingerprint(baseline);
  if (actualA == null || actualB == null || actualA != actualB) return null;
  final a = candidate.score;
  final b = baseline.score;
  return switch (candidate.workout.scoring) {
    Scoring.none => null,
    Scoring.time => b.timeMs!.compareTo(a.timeMs!),
    Scoring.roundsReps =>
      a.rounds != b.rounds
          ? a.rounds!.compareTo(b.rounds!)
          : a.reps!.compareTo(b.reps!),
    Scoring.load => a.loadGrams!.compareTo(b.loadGrams!),
    Scoring.reps => a.reps!.compareTo(b.reps!),
    Scoring.distance => a.distanceMm!.compareTo(b.distanceMm!),
    Scoring.calories => a.calories!.compareTo(b.calories!),
    Scoring.passFail => (a.passed! ? 1 : 0).compareTo(b.passed! ? 1 : 0),
  };
}

String? _actualFingerprint(WorkoutResult result) {
  if (result.successfulSets.isEmpty) return null;
  final groups = <String, Map<String, int?>>{};
  for (final set in result.successfulSets) {
    final sectionIndex = result.workout.sections.indexWhere(
      (s) => s.id == set.sectionId,
    );
    final section = result.workout.sections[sectionIndex];
    final prescriptionIndex = section.prescriptions.indexWhere(
      (p) => p.id == set.prescriptionId,
    );
    final outputVaries =
        section.format == WorkoutFormat.amrap ||
        section.format == WorkoutFormat.maxEffort ||
        section.format == WorkoutFormat.cardio ||
        section.format == WorkoutFormat.intervals ||
        section.format == WorkoutFormat.tabata ||
        section.format == WorkoutFormat.free;
    final scoredMetric = switch (result.workout.scoring) {
      Scoring.roundsReps || Scoring.reps => Metric.reps,
      Scoring.load => Metric.loadGrams,
      Scoring.distance => Metric.distanceMm,
      Scoring.calories => Metric.calories,
      Scoring.time => Metric.durationMs,
      _ => null,
    };
    final quantities = Map<Metric, int?>.of(set.quantities);
    if (prescriptionIndex >= 0) {
      final prescribed = section.prescriptions[prescriptionIndex];
      if (prescribed.quantities.entries.any(
        (e) => e.value != null && quantities[e.key] == null,
      ))
        return null;
    }
    // Elapsed time is output for timed scores, never a workload constraint.
    quantities.removeWhere(
      (metric, _) =>
          metric == scoredMetric &&
          (outputVaries || metric == Metric.durationMs),
    );
    if (quantities.values.every((v) => v == null)) return null;
    final load = quantities.remove(Metric.loadGrams);
    final structuredSets =
        section.format == WorkoutFormat.strength ||
        section.format == WorkoutFormat.emom ||
        section.format == WorkoutFormat.intervals ||
        section.format == WorkoutFormat.tabata;
    final key = jsonEncode([
      sectionIndex,
      prescriptionIndex,
      set.movementId,
      load,
      if (structuredSets) quantities.map((k, v) => MapEntry(k.name, v)),
    ]);
    final aggregate = groups.putIfAbsent(key, () => {});
    if (structuredSets)
      aggregate['setCount'] = (aggregate['setCount'] ?? 0) + 1;
    for (final entry in quantities.entries) {
      final name = entry.key.name;
      if (!aggregate.containsKey(name)) {
        aggregate[name] = entry.value;
      } else {
        final previous = aggregate[name];
        aggregate[name] = previous == null || entry.value == null
            ? null
            : previous + entry.value!;
      }
    }
  }
  final rows = groups.entries.map((e) => jsonEncode([e.key, e.value])).toList()
    ..sort();
  return jsonEncode(rows);
}

/// Device uptime and wall time must be sampled together by the platform layer.
/// A boot ID should be supplied where available; neither clock is assumed safe
/// across process restarts. Unknown/discontinuous anchors require confirmation.
class ClockSample {
  final int wallMs;
  final int uptimeMs;
  final String bootId;
  ClockSample({
    required this.wallMs,
    required this.uptimeMs,
    required this.bootId,
  }) {
    _nonnegative(wallMs, 'wallMs');
    _nonnegative(uptimeMs, 'uptimeMs');
    _id(bootId, 'bootId');
  }
  Map<String, dynamic> toJson() => {
    'wallMs': wallMs,
    'uptimeMs': uptimeMs,
    'bootId': bootId,
  };
  factory ClockSample.fromJson(Map<String, dynamic> json) => ClockSample(
    wallMs: _int(json, 'wallMs')!,
    uptimeMs: _int(json, 'uptimeMs')!,
    bootId: json['bootId'] as String,
  );
}

class PersistentTimer {
  final TimerStatus status;
  final int elapsedMs;
  final int? targetMs;
  final ClockSample? anchor;
  final TimerRecoveryReason? recoveryReason;

  PersistentTimer({
    this.status = TimerStatus.idle,
    this.elapsedMs = 0,
    this.targetMs,
    this.anchor,
    this.recoveryReason,
  }) {
    _nonnegative(elapsedMs, 'elapsedMs');
    if (targetMs != null) _positive(targetMs, 'targetMs');
    if ((status == TimerStatus.running ||
            status == TimerStatus.needsConfirmation) &&
        anchor == null) {
      throw ArgumentError('Running/recovering timer requires an anchor');
    }
    if ((status == TimerStatus.needsConfirmation) != (recoveryReason != null)) {
      throw ArgumentError('Recovery status requires a reason and vice versa');
    }
    if (targetMs != null && elapsedMs > targetMs!) {
      throw ArgumentError('Countdown elapsed time cannot exceed target');
    }
    if (status == TimerStatus.running && elapsedMs == targetMs) {
      throw ArgumentError('Completed countdown cannot be running');
    }
  }

  PersistentTimer start(ClockSample now) {
    if (status != TimerStatus.idle && status != TimerStatus.paused) {
      throw StateError('Only idle/paused timers can start');
    }
    return PersistentTimer(
      status: TimerStatus.running,
      elapsedMs: elapsedMs,
      targetMs: targetMs,
      anchor: now,
    );
  }

  PersistentTimer sample(ClockSample now) {
    if (status != TimerStatus.running) return this;
    final previous = anchor!;
    final reason = now.wallMs < previous.wallMs
        ? TimerRecoveryReason.backwardWallClock
        : now.bootId != previous.bootId || now.uptimeMs < previous.uptimeMs
        ? TimerRecoveryReason.rebootOrClockReset
        : null;
    if (reason != null) {
      return PersistentTimer(
        status: TimerStatus.needsConfirmation,
        elapsedMs: elapsedMs,
        targetMs: targetMs,
        anchor: previous,
        recoveryReason: reason,
      );
    }
    final elapsed = elapsedMs + now.uptimeMs - previous.uptimeMs;
    final done = targetMs != null && elapsed >= targetMs!;
    return PersistentTimer(
      status: done ? TimerStatus.finished : TimerStatus.running,
      elapsedMs: done ? targetMs! : elapsed,
      targetMs: targetMs,
      anchor: now,
    );
  }

  PersistentTimer pause(ClockSample now) {
    if (status != TimerStatus.running) throw StateError('Timer is not running');
    final updated = sample(now);
    if (updated.status != TimerStatus.running) return updated;
    return PersistentTimer(
      status: TimerStatus.paused,
      elapsedMs: updated.elapsedMs,
      targetMs: targetMs,
    );
  }

  PersistentTimer finish(ClockSample now) {
    if (status != TimerStatus.running && status != TimerStatus.paused) {
      throw StateError('Only running/paused timers can finish');
    }
    final updated = sample(now);
    if (updated.status == TimerStatus.needsConfirmation) return updated;
    return PersistentTimer(
      status: TimerStatus.finished,
      elapsedMs: updated.elapsedMs,
      targetMs: targetMs,
    );
  }

  PersistentTimer reset() => PersistentTimer(targetMs: targetMs);

  /// User supplies the accepted elapsed time; recovery never silently adds wall
  /// time after a reboot or trusts a backward-adjusted wall clock.
  PersistentTimer confirmRecovery({
    required int acceptedElapsedMs,
    required ClockSample now,
    bool resume = false,
  }) {
    if (status != TimerStatus.needsConfirmation) {
      throw StateError('No timer recovery pending');
    }
    _nonnegative(acceptedElapsedMs, 'acceptedElapsedMs');
    final done = targetMs != null && acceptedElapsedMs >= targetMs!;
    return PersistentTimer(
      status: done
          ? TimerStatus.finished
          : resume
          ? TimerStatus.running
          : TimerStatus.paused,
      elapsedMs: done ? targetMs! : acceptedElapsedMs,
      targetMs: targetMs,
      anchor: resume && !done ? now : null,
    );
  }

  Map<String, dynamic> toJson() => {
    'schemaVersion': 1,
    'status': status.name,
    'elapsedMs': elapsedMs,
    'targetMs': targetMs,
    'anchor': anchor?.toJson(),
    'recoveryReason': recoveryReason?.name,
  };
  factory PersistentTimer.fromJson(Map<String, dynamic> json) {
    if (json['schemaVersion'] != 1)
      throw FormatException('Unsupported timer schema');
    return PersistentTimer(
      status: _enum(TimerStatus.values, json['status']),
      elapsedMs: _int(json, 'elapsedMs')!,
      targetMs: _int(json, 'targetMs'),
      anchor: json['anchor'] == null
          ? null
          : ClockSample.fromJson(_map(json['anchor'])),
      recoveryReason: json['recoveryReason'] == null
          ? null
          : _enum(TimerRecoveryReason.values, json['recoveryReason']),
    );
  }
}

class SeedFixture {
  final String seedId;
  final int seedVersion;
  final List<Movement> movements;
  final List<Workout> workouts;
  final bool incomplete;
  SeedFixture._(
    this.seedId,
    this.seedVersion,
    this.movements,
    this.workouts,
    this.incomplete,
  );
  factory SeedFixture.fromJson(Map<String, dynamic> json) {
    if (json['schemaVersion'] != 1 || json['incomplete'] != true) {
      throw FormatException(
        'Sample seed must explicitly declare incompleteness',
      );
    }
    final seedId = json['seedId'] as String;
    final seedVersion = _int(json, 'seedVersion');
    _id(seedId, 'seed id');
    _positive(seedVersion, 'seed version');
    final movements = _maps(json['movements']).map(Movement.fromJson).toList();
    final workouts = _maps(json['workouts']).map(Workout.fromJson).toList();
    _unique(movements.map((m) => m.id), 'seed movement id');
    _unique(workouts.map((w) => w.id), 'seed workout id');
    if (workouts.any((w) => !w.incomplete)) {
      throw FormatException('Every sample workout must declare incompleteness');
    }
    return SeedFixture._(
      seedId,
      seedVersion!,
      List.unmodifiable(movements),
      List.unmodifiable(workouts),
      true,
    );
  }
  Map<String, dynamic> toJson() => {
    'schemaVersion': 1,
    'incomplete': incomplete,
    'seedId': seedId,
    'seedVersion': seedVersion,
    'movements': movements.map((m) => m.toJson()).toList(),
    'workouts': workouts.map((w) => w.toJson()).toList(),
  };
}
