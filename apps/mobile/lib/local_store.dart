import 'dart:convert';

import 'package:drift/drift.dart';

import 'model.dart';
import 'formats.dart';
import 'migration.dart';

class LocalStore extends GeneratedDatabase {
  LocalStore(super.executor);

  @override
  int get schemaVersion => 2;

  @override
  Iterable<TableInfo<Table, Object?>> get allTables => const [];

  @override
  List<DatabaseSchemaEntity> get allSchemaEntities => const [];

  @override
  MigrationStrategy get migration => MigrationStrategy(
    onCreate: (m) async {
      await customStatement(
        'CREATE TABLE documents ('
        'id TEXT PRIMARY KEY NOT NULL, '
        'kind TEXT NOT NULL, payload TEXT NOT NULL)',
      );
    },
    onUpgrade: (m, from, to) async {},
  );

  Future<Json?> read() async {
    final rows = await customSelect(
      'SELECT id, kind, payload FROM documents',
    ).get();
    if (rows.isEmpty) return null;
    final data = <String, dynamic>{
      'movements': <Json>[],
      'workouts': <Json>[],
      'sessions': <Json>[],
      'drafts': <Json>[],
    };
    for (final row in rows) {
      final kind = row.read<String>('kind');
      final value = jsonDecode(row.read<String>('payload'));
      if (kind == 'preferences') {
        data[kind] = value;
      } else if (kind == 'metadata') {
        data['schemaVersion'] = (value as Json)['schemaVersion'];
      } else if (data[kind] is List) {
        (data[kind] as List).add(value);
      } else {
        throw const FormatException('Unknown stored document type.');
      }
    }
    if (data['schemaVersion'] != 2) {
      final migrated = migrateLocalData(data);
      validateData(migrated, formatNames);
      for (final movement in records(migrated, 'movements')) {
        toDomainMovement(movement);
      }
      for (final workout in records(migrated, 'workouts')) {
        validateDomainWorkout(workout);
      }
      for (final session in records(migrated, 'sessions')) {
        validateDomainWorkout(session['snapshot'] as Json);
      }
      await write(migrated);
      return migrated;
    }
    return data;
  }

  // A full replacement is atomic: failed import/save cannot partially erase data.
  Future<void> write(Json data) => transaction(() async {
    await customStatement('DELETE FROM documents');
    for (final kind in ['movements', 'workouts', 'sessions', 'drafts']) {
      for (final value in records(data, kind)) {
        await customStatement(
          'INSERT INTO documents (id, kind, payload) VALUES (?, ?, ?)',
          ['$kind:${value['id']}', kind, jsonEncode(value)],
        );
      }
    }
    await customStatement(
      'INSERT INTO documents (id, kind, payload) VALUES (?, ?, ?)',
      ['preferences', 'preferences', jsonEncode(data['preferences'])],
    );
    await customStatement(
      'INSERT INTO documents (id, kind, payload) VALUES (?, ?, ?)',
      [
        'metadata',
        'metadata',
        jsonEncode({'schemaVersion': data['schemaVersion']}),
      ],
    );
  });
}
