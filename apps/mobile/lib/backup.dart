import 'dart:convert';

import 'formats.dart';
import 'model.dart';
import 'migration.dart';

class BackupCodec {
  static String encode(Json data) =>
      const JsonEncoder.withIndent('  ').convert({
        'format': 'training-plus-backup',
        'version': 2,
        'exportedAt': DateTime.now().toUtc().toIso8601String(),
        'data': data,
      });

  static Json decode(String text) {
    require(
      utf8.encode(text).length <= 20 * 1024 * 1024,
      'Backup exceeds the 20 MB limit.',
    );
    final decoded = jsonDecode(text);
    require(
      decoded is Json &&
          decoded['format'] == 'training-plus-backup' &&
          [1, 2].contains(decoded['version']) &&
          decoded['data'] is Json,
      'Unsupported backup format or version.',
    );
    final data = decoded['version'] == 1
        ? migrateLocalData(decoded['data'] as Json)
        : decoded['data'] as Json;
    validateData(data, formatNames);
    for (final movement in records(data, 'movements')) {
      toDomainMovement(movement);
    }
    for (final workout in records(data, 'workouts')) {
      validateDomainWorkout(workout);
    }
    for (final session in records(data, 'sessions')) {
      validateDomainWorkout(session['snapshot'] as Json);
    }
    final originals = initialData();
    for (final original in records(originals, 'workouts')) {
      final imported = byId(
        records(data, 'workouts'),
        original['id'] as String,
      );
      require(
        imported != null && canonicalJson(imported) == canonicalJson(original),
        'The original sample workout must remain unchanged.',
      );
    }
    for (final original in records(originals, 'movements')) {
      final imported = byId(
        records(data, 'movements'),
        original['id'] as String,
      );
      require(
        imported != null && canonicalJson(imported) == canonicalJson(original),
        'Original sample movements must remain unchanged.',
      );
    }
    for (final movement in records(
      data,
      'movements',
    ).where((m) => m['custom'] != true)) {
      require(
        byId(records(originals, 'movements'), movement['id'] as String) != null,
        'Unknown original movement.',
      );
    }
    for (final workout in records(
      data,
      'workouts',
    ).where((w) => w['source'] == true)) {
      final original = byId(
        records(originals, 'workouts'),
        workout['id'] as String,
      );
      require(
        original != null && canonicalJson(original) == canonicalJson(workout),
        'Read-only sample content was changed.',
      );
    }
    return copyJson(data);
  }
}
