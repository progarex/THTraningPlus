import 'dart:convert';
import 'dart:io';

import 'package:drift/drift.dart';
import 'package:drift/native.dart';
import 'package:path/path.dart' as path;
import 'package:path_provider/path_provider.dart';

import 'model.dart';

class LocalStore extends GeneratedDatabase {
  LocalStore(super.executor);

  static Future<LocalStore> open() async {
    final directory = await getApplicationDocumentsDirectory();
    return LocalStore(NativeDatabase.createInBackground(
        File(path.join(directory.path, 'training_plus.sqlite'))));
  }

  @override
  int get schemaVersion => 1;

  @override
  Iterable<TableInfo<Table, Object?>> get allTables => const [];

  @override
  List<DatabaseSchemaEntity> get allSchemaEntities => const [];

  @override
  MigrationStrategy get migration => MigrationStrategy(
        onCreate: (m) async {
          await customStatement('CREATE TABLE documents ('
              'id TEXT PRIMARY KEY NOT NULL, '
              'kind TEXT NOT NULL, payload TEXT NOT NULL)');
        },
      );

  Future<Json?> read() async {
    final rows = await customSelect('SELECT id, kind, payload FROM documents').get();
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
      } else if (data[kind] is List) {
        (data[kind] as List).add(value);
      } else {
        throw const FormatException('Unknown stored document type.');
      }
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
      });
}
