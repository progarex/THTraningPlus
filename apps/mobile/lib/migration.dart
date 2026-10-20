import 'model.dart';

// Version 1 used display quantities and non-UUID local IDs. Convert a complete
// document graph before a single transactional replacement; never mix units.
Json migrateLocalData(Json original) {
  if (original['schemaVersion'] == 2) return copyJson(original);
  require(
    original['schemaVersion'] == null || original['schemaVersion'] == 1,
    'Unsupported local data schema.',
  );
  final ids = <String, String>{
    'sample-w1': sampleWorkoutId,
    'sample-s1': sampleSectionId,
    'sample-e1': sampleExerciseId(0),
    'sample-e2': sampleExerciseId(1),
    for (var i = 0; i < sampleMovements.length; i++)
      'sample-m$i': sampleMovementId(i),
  };
  String remap(String value) {
    if (value.startsWith('section:')) return remap(value.substring(8));
    if (isUuid(value)) return value;
    return ids.putIfAbsent(value, newId);
  }

  dynamic convert(dynamic value) {
    if (value is List) return value.map(convert).toList();
    if (value is! Json) return value;
    final next = <String, dynamic>{};
    for (final entry in value.entries) {
      final key = entry.key;
      final item = entry.value;
      const scaled = {
        'loadKg': 'loadGrams',
        'durationSeconds': 'durationMs',
        'distanceMeters': 'distanceMm',
        'seconds': 'durationMs',
        'restSeconds': 'restMs',
        'timerStartedElapsed': 'timerStartedElapsedMs',
      };
      if (scaled.containsKey(key)) {
        require(
          item == null || (item is num && item.isFinite && item >= 0),
          'Invalid legacy quantity: $key.',
        );
        next[scaled[key]!] = item == null
            ? null
            : (number(item) * 1000).round();
      } else if (key == 'elapsedSeconds') {
        if (!value.containsKey('elapsedMilliseconds')) {
          require(
            item is num && item.isFinite && item >= 0,
            'Invalid legacy elapsed time.',
          );
          next['elapsedMilliseconds'] = (number(item) * 1000).round();
        }
      } else if ([
            'id',
            'movementId',
            'exerciseId',
            'sectionId',
            'timerSectionId',
            'sourceWorkoutId',
            'parentId',
          ].contains(key) &&
          item is String) {
        next[key] = remap(item);
      } else if (['reps', 'rounds', 'calories'].contains(key) && item is num) {
        require(
          item.isFinite && item >= 0 && item % 1 == 0,
          'Legacy $key must be a non-negative integer.',
        );
        next[key] = item.toInt();
      } else {
        next[key] = convert(item);
      }
    }
    if (next['sections'] is List && next['name'] is String) {
      next['version'] ??= 1;
    }
    return next;
  }

  final migrated = convert(copyJson(original)) as Json;
  migrated['schemaVersion'] = 2;
  return migrated;
}
