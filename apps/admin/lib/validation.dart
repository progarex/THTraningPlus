import 'dart:convert';

import 'package:training_domain/training_domain.dart';

Map<String, dynamic> validateWorkoutJson(
  String source, {
  bool forPublication = false,
}) {
  final decoded = jsonDecode(source);
  if (decoded is! Map<String, dynamic>) {
    throw const FormatException('Workout must be a JSON object.');
  }
  final workout = Workout.fromJson(decoded);
  if (forPublication && workout.incomplete) {
    throw const FormatException('Incomplete workouts cannot be published.');
  }
  return workout.toJson();
}

Map<String, dynamic> publicationParameters({
  required String communityId,
  required String? workoutId,
  required int expectedRevision,
  required Map<String, dynamic> definition,
  DateTime? scheduledAt,
}) {
  if (expectedRevision < 0) {
    throw ArgumentError.value(expectedRevision, 'expectedRevision');
  }
  final validated = validateWorkoutJson(
    jsonEncode(definition),
    forPublication: true,
  );
  return {
    'p_community': communityId,
    'p_title': validated['title'],
    'p_content': validated,
    'p_workout': workoutId,
    'p_expected_revision': expectedRevision,
    if (scheduledAt != null)
      'p_available_at': scheduledAt.toUtc().toIso8601String(),
  };
}

DateTime? parsePublicationTime(String value, {DateTime? now}) {
  final trimmed = value.trim();
  if (trimmed.isEmpty) return null;
  final match = RegExp(
    r'^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2})(?:\.\d{1,6})?)?(Z|[+-](\d{2}):(\d{2}))$',
  ).firstMatch(trimmed);
  if (match == null) throw const FormatException('Timezone required.');
  final year = int.parse(match[1]!);
  final month = int.parse(match[2]!);
  final day = int.parse(match[3]!);
  if (month < 1 ||
      month > 12 ||
      day < 1 ||
      day > DateTime.utc(year, month + 1, 0).day ||
      int.parse(match[4]!) > 23 ||
      int.parse(match[5]!) > 59 ||
      int.parse(match[6] ?? '0') > 59 ||
      int.parse(match[8] ?? '0') > 23 ||
      int.parse(match[9] ?? '0') > 59) {
    throw const FormatException('Invalid timestamp.');
  }
  final parsed = DateTime.tryParse(trimmed);
  if (parsed == null || !parsed.isAfter((now ?? DateTime.now()).toUtc())) {
    throw const FormatException('Publication time must be in the future.');
  }
  return parsed.toUtc();
}
