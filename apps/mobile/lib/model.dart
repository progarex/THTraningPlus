import 'dart:convert';
import 'dart:math';

typedef Json = Map<String, dynamic>;

String newId() =>
    '${DateTime.now().microsecondsSinceEpoch}-${Random.secure().nextInt(1 << 32)}';

Json copyJson(Json value) => jsonDecode(jsonEncode(value)) as Json;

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
        'id': 'sample-m$i',
        'name': sampleMovements[i],
        'custom': false,
        'archived': false,
      },
  ];
  return {
    'movements': movements,
    'workouts': [
      {
        'id': 'sample-w1',
        'name': 'Everyday foundation',
        'notes': 'Original sample • Move at a comfortable pace.',
        'source': true,
        'archived': false,
        'sections': [
          {
            'id': 'sample-s1',
            'name': 'Steady practice',
            'format': 'forTime',
            'rounds': 3,
            'seconds': 600,
            'restSeconds': 30,
            'exercises': [
              {
                'id': 'sample-e1',
                'movementId': 'sample-m0',
                'name': 'Air squat',
                'reps': 10,
                'loadKg': 0.0,
              },
              {
                'id': 'sample-e2',
                'movementId': 'sample-m1',
                'name': 'Push-up',
                'reps': 6,
                'loadKg': 0.0,
              },
            ],
          },
        ],
      },
    ],
    'sessions': <Json>[],
    'drafts': <Json>[],
    'preferences': {'unit': 'kg', 'theme': 'dark', 'locale': 'en', 'variant': 'rx'},
  };
}

List<Json> records(Json data, String key) =>
    (data[key] as List).map((e) => e as Json).toList();

Json? byId(Iterable<Json> values, String? id) {
  for (final value in values) {
    if (value['id'] == id) return value;
  }
  return null;
}

double number(dynamic value) => value is num ? value.toDouble() : 0;
double displayLoad(double kg, String unit) => unit == 'lb' ? kg * 2.2046226218 : kg;
double storedLoad(double value, String unit) =>
    unit == 'lb' ? value / 2.2046226218 : value;
String compact(num value) => value == value.roundToDouble()
    ? value.toInt().toString()
    : value.toStringAsFixed(1);
String clock(int seconds) {
  seconds = max(0, seconds);
  final h = seconds ~/ 3600;
  final m = seconds ~/ 60 % 60;
  final s = seconds % 60;
  return '${h > 0 ? '${h.toString().padLeft(2, '0')}:' : ''}'
      '${m.toString().padLeft(2, '0')}:${s.toString().padLeft(2, '0')}';
}

int elapsed(Json session, [DateTime? at]) {
  final base = (session['elapsedSeconds'] as num).toInt();
  if (session['status'] != 'running' || session['anchor'] == null) return base;
  return base +
      max(0, (at ?? DateTime.now())
          .difference(DateTime.parse(session['anchor'] as String))
          .inSeconds);
}

Json sessionTotals(Json session) {
  var reps = 0.0;
  var volume = 0.0;
  var duration = 0.0;
  var distance = 0.0;
  var rounds = 0.0;
  var completed = 0;
  for (final log in records(session, 'logs')) {
    if (log['completed'] != true) continue;
    completed++;
    reps += number(log['reps']);
    volume += number(log['reps']) * number(log['loadKg']);
    duration += number(log['durationSeconds']);
    distance += number(log['distanceMeters']);
    rounds += number(log['rounds']);
  }
  return {
    'completed': completed,
    'reps': reps,
    'volumeKg': volume,
    'durationSeconds': duration,
    'distanceMeters': distance,
    'rounds': rounds,
  };
}

void require(bool condition, String message) {
  if (!condition) throw FormatException(message);
}

bool finiteNumber(dynamic value, {double min = 0, double max = 100000000}) =>
    value is num && value.isFinite && value >= min && value <= max;

void validateWorkout(Json workout, Set<String> formats) {
  require(workout['name'] is String &&
      (workout['name'] as String).trim().isNotEmpty &&
      (workout['name'] as String).length <= 200, 'Workout name is required (max 200).');
  require(workout['notes'] is String && (workout['notes'] as String).length <= 10000,
      'Invalid workout notes.');
  require(workout['sections'] is List &&
      (workout['sections'] as List).isNotEmpty &&
      (workout['sections'] as List).length <= 100, 'Add 1–100 sections.');
  final ids = <String>{};
  for (final section in records(workout, 'sections')) {
    require(section['id'] is String && ids.add(section['id'] as String),
        'Duplicate or invalid section ID.');
    require(section['name'] is String &&
        (section['name'] as String).trim().isNotEmpty &&
        (section['name'] as String).length <= 200, 'Section name is required.');
    require(formats.contains(section['format']), 'Unknown section format.');
    require(finiteNumber(section['rounds'], min: 1, max: 10000) &&
        number(section['rounds']) % 1 == 0, 'Rounds must be an integer from 1–10000.');
    require(finiteNumber(section['seconds'], min: 1, max: 86400) &&
        number(section['seconds']) % 1 == 0, 'Duration must be 1–86400 whole seconds.');
    require(finiteNumber(section['restSeconds'], max: 86400) &&
        number(section['restSeconds']) % 1 == 0, 'Rest must be 0–86400 whole seconds.');
    require(section['exercises'] is List &&
        (['notes', 'free'].contains(section['format']) ||
            (section['exercises'] as List).isNotEmpty) &&
        (section['exercises'] as List).length <= 200, 'Each section needs 1–200 movements.');
    require(section['notes'] == null || (section['notes'] is String &&
        (section['notes'] as String).length <= 10000), 'Invalid section notes.');
    for (final exercise in records(section, 'exercises')) {
      require(exercise['id'] is String && ids.add(exercise['id'] as String),
          'Duplicate or invalid exercise ID.');
      require(exercise['movementId'] is String &&
          exercise['name'] is String &&
          (exercise['name'] as String).trim().isNotEmpty,
          'Invalid movement.');
      require(finiteNumber(exercise['reps'], min: 1, max: 100000) &&
          number(exercise['reps']) % 1 == 0, 'Target reps must be 1–100000 whole reps.');
      require(finiteNumber(exercise['loadKg'], max: 10000), 'Invalid target load.');
    }
    require(workout['scoring'] == null || workout['scoring'] is String,
        'Invalid workout scoring.');
  }
}

void validateLog(Json log) {
  require(log['id'] is String && log['exerciseId'] is String &&
      log['sectionId'] is String && log['completed'] is bool, 'Invalid result record.');
  var hasPositive = false;
  for (final key in ['reps', 'loadKg', 'durationSeconds', 'distanceMeters', 'rounds']) {
    final value = log[key];
    require(value == null || finiteNumber(value), 'Invalid numeric result: $key.');
    if (value != null && number(value) > 0) hasPositive = true;
  }
  for (final key in ['reps', 'rounds']) {
    require(log[key] == null || number(log[key]) % 1 == 0,
        '$key must be a whole number.');
  }
  require(log['completed'] != true || hasPositive,
      'Enter at least one positive actual result before completing a record.');
}

void validateData(Json data, Set<String> formats) {
  for (final key in ['movements', 'workouts', 'sessions', 'drafts']) {
    require(data[key] is List && (data[key] as List).length <= 100000,
        'Invalid $key collection.');
    final ids = <String>{};
    for (final record in records(data, key)) {
      require(record['id'] is String &&
          (record['id'] as String).isNotEmpty &&
          ids.add(record['id'] as String), 'Duplicate or missing $key ID.');
    }
  }
  for (final m in records(data, 'movements')) {
    require(m['name'] is String && (m['name'] as String).trim().isNotEmpty &&
        (m['name'] as String).length <= 200 &&
        m['custom'] is bool && m['archived'] is bool, 'Invalid movement.');
  }
  for (final w in records(data, 'workouts')) {
    validateWorkout(w, formats);
    require(w['source'] is bool && w['archived'] is bool, 'Invalid workout flags.');
  }
  // Drafts intentionally allow incomplete sections, but are bounded and typed.
  for (final d in records(data, 'drafts')) {
    require(d['name'] is String && d['notes'] is String &&
        d['sections'] is List && (d['sections'] as List).length <= 100 &&
        d['source'] == false && d['archived'] is bool &&
        (d['name'] as String).length <= 200 &&
        (d['notes'] as String).length <= 10000, 'Invalid draft.');
    for (final s in records(d, 'sections')) {
      require(s['id'] is String && s['name'] is String &&
          formats.contains(s['format']) && s['rounds'] is num &&
          s['seconds'] is num && s['restSeconds'] is num &&
          s['exercises'] is List, 'Invalid draft section.');
      for (final e in records(s, 'exercises')) {
        require(e['id'] is String && e['movementId'] is String &&
            e['name'] is String && finiteNumber(e['reps']) &&
            finiteNumber(e['loadKg']), 'Invalid draft movement.');
      }
    }
  }
  var active = 0;
  for (final s in records(data, 'sessions')) {
    require(['running', 'paused', 'finished', 'abandoned'].contains(s['status']),
        'Invalid session status.');
    if (s['status'] == 'running' || s['status'] == 'paused') active++;
    require(s['snapshot'] is Json, 'Session snapshot is missing.');
    validateWorkout(s['snapshot'] as Json, formats);
    require(s['startedAt'] is String &&
        DateTime.tryParse(s['startedAt'] as String) != null &&
        finiteNumber(s['elapsedSeconds']) &&
        number(s['elapsedSeconds']) % 1 == 0 &&
        ['rx', 'scaled'].contains(s['variant']) && s['logs'] is List,
        'Invalid session.');
    require(s['anchor'] == null ||
        (s['anchor'] is String && DateTime.tryParse(s['anchor'] as String) != null),
        'Invalid timer anchor.');
    require(s['status'] != 'running' || s['anchor'] != null,
        'Running session must have a timer anchor.');
    require(s['endedAt'] == null ||
        (s['endedAt'] is String && DateTime.tryParse(s['endedAt'] as String) != null),
        'Invalid session end date.');
    final exercises = <String, String>{};
    for (final section in records(s['snapshot'] as Json, 'sections')) {
      for (final exercise in records(section, 'exercises')) {
        exercises[exercise['id'] as String] = section['id'] as String;
      }
    }
    final logIds = <String>{};
    for (final log in records(s, 'logs')) {
      validateLog(log);
      require(logIds.add(log['id'] as String) &&
          exercises[log['exerciseId']] == log['sectionId'],
          'Result does not belong to this session snapshot.');
    }
  }
  require(active <= 1, 'Only one active session is allowed.');
  final p = data['preferences'];
  require(p is Json && ['kg', 'lb'].contains(p['unit']) &&
      ['system', 'dark', 'light'].contains(p['theme']) &&
      ['en', 'es'].contains(p['locale']) &&
      ['rx', 'scaled'].contains(p['variant']), 'Invalid preferences.');
}
