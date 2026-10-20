import 'dart:convert';

import 'package:training_domain/training_domain.dart';

Map<String, dynamic> validateWorkoutJson(String source) {
  final decoded = jsonDecode(source);
  if (decoded is! Map<String, dynamic>) {
    throw const FormatException('Workout must be a JSON object.');
  }
  return Workout.fromJson(decoded).toJson();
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
