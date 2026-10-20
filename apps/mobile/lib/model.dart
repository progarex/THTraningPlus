import 'dart:convert';
import 'dart:math';

import 'package:training_domain/training_domain.dart' as domain;
import 'package:uuid/uuid.dart';

typedef Json = Map<String, dynamic>;

String newId() => const Uuid().v4();

bool isUuid(String value) => RegExp(
  r'^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$',
).hasMatch(value);

const sampleWorkoutId = '33333333-3333-4333-8333-333333333333';
const sampleSectionId = '44444444-4444-4444-8444-444444444444';
String sampleMovementId(int index) =>
    '11111111-1111-4111-8111-${(index + 1).toString().padLeft(12, '0')}';
String sampleExerciseId(int index) =>
    '22222222-2222-4222-8222-${(index + 1).toString().padLeft(12, '0')}';

Json copyJson(Json value) => jsonDecode(jsonEncode(value)) as Json;

Json duplicateWorkoutDocument(Json source, {String? id}) {
  final originalName = source['name'] as String;
  final next = copyJson(source)
    ..['id'] = id ?? newId()
    ..['name'] =
        '${originalName.length > 193 ? originalName.substring(0, 193) : originalName} (copy)'
    ..['source'] = false
    ..['archived'] = false
    ..['version'] = 1
    ..['sourceWorkoutId'] = source['id']
    ..['sourceWorkoutVersion'] = source['version']
    ..['sourceWorkoutTitle'] = source['name']
    ..['sourceWorkoutReference'] =
        (source['domainMetadata'] as Json?)?['sourceReference'];
  if (next['domainMetadata'] is Json) {
    (next['domainMetadata'] as Json).addAll({
      'source': 'user',
      'parentId': source['id'],
      'ownerId': null,
      'sourceReference': null,
      'version': 1,
    });
  }
  for (final section in records(next, 'sections')) {
    section['id'] = newId();
    for (final exercise in records(section, 'exercises')) {
      exercise['id'] = newId();
    }
  }
  return next;
}

const sampleMovements = [
  'Air squat',
  'Push-up',
  'Walking lunge',
  'Plank',
  'Kettlebell swing',
  'Run',
];

// Original starter material, not a reproduction of any published collection.
Json initialData() {
  final movements = [
    for (var i = 0; i < sampleMovements.length; i++)
      {
        'id': sampleMovementId(i),
        'name': sampleMovements[i],
        'custom': false,
        'archived': false,
      },
  ];
  return {
    'schemaVersion': 2,
    'movements': movements,
    'workouts': [
      {
        'id': sampleWorkoutId,
        'version': 1,
        'name': 'Everyday foundation',
        'notes': 'Original sample • Move at a comfortable pace.',
        'source': true,
        'archived': false,
        'sections': [
          {
            'id': sampleSectionId,
            'name': 'Steady practice',
            'format': 'forTime',
            'rounds': 3,
            'durationMs': 600000,
            'restMs': 30000,
            'exercises': [
              {
                'id': sampleExerciseId(0),
                'movementId': sampleMovementId(0),
                'name': 'Air squat',
                'reps': 10,
                'loadGrams': 0,
              },
              {
                'id': sampleExerciseId(1),
                'movementId': sampleMovementId(1),
                'name': 'Push-up',
                'reps': 6,
                'loadGrams': 0,
              },
            ],
          },
        ],
      },
    ],
    'sessions': <Json>[],
    'drafts': <Json>[],
    'preferences': {
      'unit': 'kg',
      'theme': 'dark',
      'locale': 'en',
      'variant': 'rx',
    },
  };
}

List<Json> records(Json data, String key) =>
    (data[key] as List).map((e) => e as Json).toList();

List<Json> sessionExercises(Json section) {
  final exercises = records(section, 'exercises');
  if (exercises.isEmpty && section['format'] == 'free') {
    return [
      {
        'id': section['id'],
        'name': section['name'],
        'reps': null,
        'loadGrams': null,
      },
    ];
  }
  return exercises;
}

Json? byId(Iterable<Json> values, String? id) {
  for (final value in values) {
    if (value['id'] == id) return value;
  }
  return null;
}

double number(dynamic value) => value is num ? value.toDouble() : 0;
double displayLoad(num grams, String unit) => domain.WeightMath.fromGrams(
  grams.toInt(),
  domain.WeightUnit.values.byName(unit),
);
int storedLoad(double value, String unit) =>
    domain.WeightMath.toGrams(value, domain.WeightUnit.values.byName(unit));
int? parseQuantityInput(String text, {int scale = 1}) {
  if (text.trim().isEmpty) return null;
  final value = double.tryParse(text.replaceAll(',', '.'));
  if (value == null ||
      !value.isFinite ||
      value < 0 ||
      (scale == 1 && value % 1 != 0))
    return -1;
  return (value * scale).round();
}

int? parseLoadInput(String text, String unit) {
  if (text.trim().isEmpty) return null;
  final value = double.tryParse(text.replaceAll(',', '.'));
  if (value == null || !value.isFinite || value < 0) return -1;
  return storedLoad(value, unit);
}

String inputNumber(num value) => value == value.roundToDouble()
    ? value.toInt().toString()
    : value.toStringAsFixed(6).replaceFirst(RegExp(r'0+$'), '');
String millisecondsLabel(int? value) =>
    value == null ? '?' : compact(value / 1000);

String draftInputKey(Json value, String field) => '${value['id']}:$field';

void updateSectionNumber(Json section, String key, int? value) {
  section[key] = value;
  final timing = section['canonicalTiming'] as Json?;
  if (timing == null) return;
  if (key == 'rounds') {
    timing['rounds'] = value;
  } else if (key == 'restMs') {
    timing['restMs'] = value;
  } else if (key == 'durationMs') {
    final field = ['emom', 'intervals', 'tabata'].contains(section['format'])
        ? 'workMs' : ['forTime', 'chipper'].contains(section['format'])
            ? 'timeCapMs' : 'durationMs';
    timing[field] = value;
  }
}

// Raw text is draft-only. Parse the visible inputs at commit time so an imported
// or restored draft cannot display one number while silently saving another.
Json applyDraftInputs(Json source) {
  final next = copyJson(source);
  final raw = next['rawInputs'] as Json? ?? <String, dynamic>{};
  final unit = next['inputUnit'] as String? ?? 'kg';
  int? parse(Json value, String key) {
    final input = raw[draftInputKey(value, key)] as String?;
    if (input == null) return value[key] as int?;
    final parsed = key == 'loadGrams' ? parseLoadInput(input, unit)
        : parseQuantityInput(input,
            scale: ['durationMs', 'restMs', 'distanceMm'].contains(key) ? 1000 : 1);
    require(parsed == null || parsed >= 0, 'Invalid numeric input for $key: $input');
    return parsed;
  }
  for (final section in records(next, 'sections')) {
    for (final key in ['rounds', 'durationMs', 'restMs']) {
      if (raw.containsKey(draftInputKey(section, key))) {
        updateSectionNumber(section, key, parse(section, key));
      }
    }
    for (final exercise in records(section, 'exercises')) {
      for (final key in ['reps', 'loadGrams', 'durationMs', 'distanceMm', 'calories']) {
        exercise[key] = parse(exercise, key);
      }
    }
  }
  next.remove('rawInputs');
  next.remove('inputUnit');
  return next;
}
String compact(num value) => value == value.roundToDouble()
    ? value.toInt().toString()
    : value.toStringAsFixed(1);

String targetSummary(Json exercise, String unit) {
  final values = <String>[];
  if (exercise['reps'] != null) values.add('${exercise['reps']} reps');
  if (exercise['loadGrams'] != null) {
    values.add(
      '${compact(displayLoad(number(exercise['loadGrams']), unit))} $unit',
    );
  }
  if (exercise['durationMs'] != null) {
    values.add('${compact(number(exercise['durationMs']) / 1000)} s');
  }
  if (exercise['distanceMm'] != null) {
    values.add('${compact(number(exercise['distanceMm']) / 1000)} m');
  }
  if (exercise['calories'] != null) {
    values.add('${compact(number(exercise['calories']))} kcal');
  }
  return values.join(' • ');
}

String clock(int seconds) {
  seconds = max(0, seconds);
  final h = seconds ~/ 3600;
  final m = seconds ~/ 60 % 60;
  final s = seconds % 60;
  return '${h > 0 ? '${h.toString().padLeft(2, '0')}:' : ''}'
      '${m.toString().padLeft(2, '0')}:${s.toString().padLeft(2, '0')}';
}

int elapsedMilliseconds(Json session, [DateTime? at]) {
  final base = session['elapsedMilliseconds'] as int;
  if (session['status'] != 'running' || session['anchor'] == null) return base;
  return base +
      max(
        0,
        (at ?? DateTime.now())
            .difference(DateTime.parse(session['anchor'] as String))
            .inMilliseconds,
      );
}

int elapsed(Json session, [DateTime? at]) =>
    elapsedMilliseconds(session, at) ~/ 1000;

String canonicalJson(dynamic value) {
  dynamic sorted(dynamic item) {
    if (item is Json) {
      final keys = item.keys.toList()..sort();
      return {for (final key in keys) key: sorted(item[key])};
    }
    if (item is List) return item.map(sorted).toList();
    return item;
  }

  return jsonEncode(sorted(value));
}

Json sessionTotals(Json session) {
  var reps = 0;
  var volume = 0;
  var duration = 0;
  var distance = 0;
  var rounds = 0;
  var calories = 0;
  var completed = 0;
  for (final log in records(session, 'logs')) {
    if (!actualSetForLog(log).counts) continue;
    completed++;
    reps += log['reps'] as int? ?? 0;
    volume += (log['reps'] as int? ?? 0) * (log['loadGrams'] as int? ?? 0);
    duration += log['durationMs'] as int? ?? 0;
    distance += log['distanceMm'] as int? ?? 0;
    rounds += log['rounds'] as int? ?? 0;
    calories += log['calories'] as int? ?? 0;
  }
  return {
    'completed': completed,
    'reps': reps,
    'volumeGrams': volume,
    'durationMs': duration,
    'distanceMm': distance,
    'rounds': rounds,
    'calories': calories,
  };
}

domain.ActualSet actualSetForLog(
  Json log, {
  String? movementId,
  String? prescriptionId,
}) => domain.ActualSet(
  id: log['id'] as String,
  sectionId: log['sectionId'] as String,
  movementId: movementId ?? log['exerciseId'] as String,
  prescriptionId: prescriptionId,
  reps: log['reps'] as int?,
  loadGrams: log['loadGrams'] as int?,
  durationMs: log['durationMs'] as int?,
  distanceMm: log['distanceMm'] as int?,
  calories: log['calories'] as int?,
  completed: log['completed'] == true,
  successful: log['completed'] == true,
);

void require(bool condition, String message) {
  if (!condition) throw FormatException(message);
}

bool finiteNumber(dynamic value, {double min = 0, double max = 100000000}) =>
    value is num && value.isFinite && value >= min && value <= max;

bool canonicalInteger(dynamic value, {int min = 0, int max = 100000000000}) =>
    value is int && value >= min && value <= max;

void rejectLegacyQuantityFields(dynamic value) {
  if (value is List) {
    for (final item in value) {
      rejectLegacyQuantityFields(item);
    }
  } else if (value is Json) {
    for (final entry in value.entries) {
      require(
        !{
          'loadKg',
          'durationSeconds',
          'distanceMeters',
          'seconds',
          'restSeconds',
          'elapsedSeconds',
          'timerStartedElapsed',
        }.contains(entry.key),
        'Display quantities are not valid in schema 2: ${entry.key}.',
      );
      rejectLegacyQuantityFields(entry.value);
    }
  }
}

void validateWorkout(Json workout, Set<String> formats) {
  rejectLegacyQuantityFields(workout);
  require(
    workout['id'] is String && isUuid(workout['id'] as String),
    'Workout ID must be a UUID.',
  );
  require(
    workout['version'] is int && (workout['version'] as int) > 0,
    'Workout version must be positive.',
  );
  require(
    workout['sourceWorkoutId'] == null ||
        (workout['sourceWorkoutId'] is String &&
            isUuid(workout['sourceWorkoutId'] as String)),
    'Invalid source workout ID.',
  );
  require(
    workout['sourceWorkoutVersion'] == null ||
        canonicalInteger(workout['sourceWorkoutVersion'], min: 1),
    'Invalid source workout version.',
  );
  require(
    (workout['sourceWorkoutId'] == null) ==
        (workout['sourceWorkoutVersion'] == null),
    'Incomplete source attribution.',
  );
  require(
    workout['name'] is String &&
        (workout['name'] as String).trim().isNotEmpty &&
        (workout['name'] as String).length <= 200,
    'Workout name is required (max 200).',
  );
  require(
    workout['notes'] is String && (workout['notes'] as String).length <= 10000,
    'Invalid workout notes.',
  );
  require(
    workout['sections'] is List &&
        (workout['sections'] as List).isNotEmpty &&
        (workout['sections'] as List).length <= 100,
    'Add 1–100 sections.',
  );
  final ids = <String>{};
  for (final section in records(workout, 'sections')) {
    require(
      section['id'] is String &&
          isUuid(section['id'] as String) &&
          ids.add(section['id'] as String),
      'Duplicate or invalid section ID.',
    );
    require(
      section['name'] is String &&
          (section['name'] as String).trim().isNotEmpty &&
          (section['name'] as String).length <= 200,
      'Section name is required.',
    );
    require(formats.contains(section['format']), 'Unknown section format.');
    require(
      section['rounds'] == null ||
          canonicalInteger(section['rounds'], min: 1, max: 10000),
      'Rounds must be an integer from 1–10000.',
    );
    require(
      section['durationMs'] == null ||
          canonicalInteger(section['durationMs'], min: 1, max: 86400000),
      'Duration must be 1–86400000 integer milliseconds.',
    );
    require(
      section['restMs'] == null ||
          canonicalInteger(section['restMs'], max: 86400000),
      'Rest must be 0–86400000 integer milliseconds.',
    );
    require(
      section['exercises'] is List &&
          (['notes', 'free'].contains(section['format']) ||
              (section['exercises'] as List).isNotEmpty) &&
          (section['exercises'] as List).length <= 200,
      'Each section needs 1–200 movements.',
    );
    require(
      section['notes'] == null ||
          (section['notes'] is String &&
              (section['notes'] as String).length <= 10000),
      'Invalid section notes.',
    );
    for (final exercise in records(section, 'exercises')) {
      require(
        exercise['id'] is String &&
            isUuid(exercise['id'] as String) &&
            ids.add(exercise['id'] as String),
        'Duplicate or invalid exercise ID.',
      );
      require(
        exercise['movementId'] is String &&
            isUuid(exercise['movementId'] as String) &&
            exercise['name'] is String &&
            (exercise['name'] as String).trim().isNotEmpty,
        'Invalid movement.',
      );
      require(
        exercise['reps'] == null ||
            canonicalInteger(exercise['reps'], max: 100000),
        'Target reps must be 0–100000 whole reps.',
      );
      require(
        exercise['loadGrams'] == null ||
            canonicalInteger(exercise['loadGrams'], max: 10000000),
        'Invalid target load.',
      );
      for (final key in ['durationMs', 'distanceMm', 'calories']) {
        require(
          exercise[key] == null || canonicalInteger(exercise[key]),
          'Invalid target: $key.',
        );
      }
      require(
        exercise['calories'] == null || canonicalInteger(exercise['calories']),
        'Target calories must be a whole number.',
      );
    }
    require(
      workout['scoring'] == null || workout['scoring'] is String,
      'Invalid workout scoring.',
    );
  }
}

void validateLog(Json log) {
  rejectLegacyQuantityFields(log);
  require(
    log['id'] is String &&
        isUuid(log['id'] as String) &&
        log['exerciseId'] is String &&
        isUuid(log['exerciseId'] as String) &&
        log['sectionId'] is String &&
        isUuid(log['sectionId'] as String) &&
        log['completed'] is bool,
    'Invalid result record.',
  );
  var hasPositive = false;
  for (final key in [
    'reps',
    'loadGrams',
    'durationMs',
    'distanceMm',
    'rounds',
    'calories',
  ]) {
    final value = log[key];
    require(
      value == null || canonicalInteger(value),
      'Invalid numeric result: $key.',
    );
    if (value != null && number(value) > 0) hasPositive = true;
  }
  for (final key in ['reps', 'rounds', 'calories']) {
    require(
      log[key] == null || number(log[key]) % 1 == 0,
      '$key must be a whole number.',
    );
  }
  require(
    log['completed'] != true || hasPositive,
    'Enter at least one positive actual result before completing a record.',
  );
  final shared = actualSetForLog(log);
  require(
    !shared.counts ||
        shared.quantities.values.any((v) => v != null && v > 0) ||
        number(log['rounds']) > 0,
    'Actual values are below the shared measurement precision.',
  );
}

void validateData(Json data, Set<String> formats) {
  require(data['schemaVersion'] == 2, 'Unsupported local quantity schema.');
  rejectLegacyQuantityFields(data);
  for (final key in ['movements', 'workouts', 'sessions', 'drafts']) {
    require(
      data[key] is List && (data[key] as List).length <= 100000,
      'Invalid $key collection.',
    );
    final ids = <String>{};
    for (final record in records(data, key)) {
      require(
        record['id'] is String &&
            isUuid(record['id'] as String) &&
            ids.add(record['id'] as String),
        'Duplicate or missing $key ID.',
      );
    }
  }
  for (final m in records(data, 'movements')) {
    require(
      m['name'] is String &&
          (m['name'] as String).trim().isNotEmpty &&
          (m['name'] as String).length <= 200 &&
          m['custom'] is bool &&
          m['archived'] is bool,
      'Invalid movement.',
    );
  }
  for (final w in records(data, 'workouts')) {
    validateWorkout(w, formats);
    require(
      w['source'] is bool && w['archived'] is bool,
      'Invalid workout flags.',
    );
  }
  // Drafts intentionally allow incomplete sections, but are bounded and typed.
  for (final d in records(data, 'drafts')) {
    require(
      byId(records(data, 'workouts'), d['id'] as String)?['source'] != true,
      'Read-only samples cannot have editable drafts.',
    );
    require(
      d['name'] is String &&
          d['notes'] is String &&
          d['sections'] is List &&
          (d['sections'] as List).length <= 100 &&
          d['source'] == false &&
          canonicalInteger(d['version'], min: 1) &&
          d['archived'] is bool &&
          (d['name'] as String).length <= 200 &&
          (d['notes'] as String).length <= 10000,
      'Invalid draft.',
    );
    require(
      d['scoring'] == null ||
          domain.Scoring.values.any((s) => s.name == d['scoring']),
      'Invalid draft scoring.',
    );
    final draftIds = <String>{};
    for (final s in records(d, 'sections')) {
      require(
        s['id'] is String &&
            isUuid(s['id'] as String) &&
            draftIds.add(s['id'] as String) &&
            s['name'] is String &&
            (s['name'] as String).length <= 200 &&
            formats.contains(s['format']) &&
            (s['rounds'] == null || canonicalInteger(s['rounds'])) &&
            (s['durationMs'] == null || canonicalInteger(s['durationMs'])) &&
            (s['restMs'] == null || canonicalInteger(s['restMs'])) &&
            (s['notes'] == null ||
                (s['notes'] is String &&
                    (s['notes'] as String).length <= 10000)) &&
            s['exercises'] is List &&
            (s['exercises'] as List).length <= 200,
        'Invalid draft section.',
      );
      for (final e in records(s, 'exercises')) {
        require(
          e['id'] is String &&
              isUuid(e['id'] as String) &&
              draftIds.add(e['id'] as String) &&
              e['movementId'] is String &&
              isUuid(e['movementId'] as String) &&
              e['name'] is String &&
              (e['reps'] == null || canonicalInteger(e['reps'])) &&
              (e['loadGrams'] == null || canonicalInteger(e['loadGrams'])),
          'Invalid draft movement.',
        );
        for (final key in ['durationMs', 'distanceMm', 'calories']) {
          require(
            e[key] == null || canonicalInteger(e[key]),
            'Invalid draft target: $key.',
          );
        }
      }
    }
  }
  var active = 0;
  for (final s in records(data, 'sessions')) {
    require(
      s['passed'] == null || s['passed'] is bool,
      'Invalid manual outcome.',
    );
    require(
      ['running', 'paused', 'finished', 'abandoned'].contains(s['status']),
      'Invalid session status.',
    );
    if (s['status'] == 'running' || s['status'] == 'paused') active++;
    require(s['snapshot'] is Json, 'Session snapshot is missing.');
    validateWorkout(s['snapshot'] as Json, formats);
    require(
      s['startedAt'] is String &&
          DateTime.tryParse(s['startedAt'] as String) != null &&
          ['rx', 'scaled'].contains(s['variant']) &&
          s['logs'] is List,
      'Invalid session.',
    );
    require(
      canonicalInteger(s['elapsedMilliseconds']),
      'Invalid elapsed milliseconds.',
    );
    require(
      s['anchor'] == null ||
          (s['anchor'] is String &&
              DateTime.tryParse(s['anchor'] as String) != null),
      'Invalid timer anchor.',
    );
    require(
      s['status'] != 'running' || s['anchor'] != null,
      'Running session must have a timer anchor.',
    );
    require(
      s['endedAt'] == null ||
          (s['endedAt'] is String &&
              DateTime.tryParse(s['endedAt'] as String) != null),
      'Invalid session end date.',
    );
    final exercises = <String, String>{};
    for (final section in records(s['snapshot'] as Json, 'sections')) {
      for (final exercise in sessionExercises(section)) {
        exercises[exercise['id'] as String] = section['id'] as String;
      }
      require(
        s['timerSectionId'] == null ||
            (s['timerSectionId'] is String &&
                byId(
                      records(s['snapshot'] as Json, 'sections'),
                      s['timerSectionId'] as String,
                    ) !=
                    null &&
                (byId(
                      records(s['snapshot'] as Json, 'sections'),
                      s['timerSectionId'] as String,
                    )?['durationMs']
                    is int) &&
                canonicalInteger(s['timerStartedElapsedMs'])),
        'Invalid section timer.',
      );
    }
    final logIds = <String>{};
    for (final log in records(s, 'logs')) {
      validateLog(log);
      require(
        logIds.add(log['id'] as String) &&
            exercises[log['exerciseId']] == log['sectionId'],
        'Result does not belong to this session snapshot.',
      );
    }
  }
  require(active <= 1, 'Only one active session is allowed.');
  final p = data['preferences'];
  require(
    p is Json &&
        ['kg', 'lb'].contains(p['unit']) &&
        ['system', 'dark', 'light'].contains(p['theme']) &&
        ['en', 'es'].contains(p['locale']) &&
        ['rx', 'scaled'].contains(p['variant']),
    'Invalid preferences.',
  );
}
