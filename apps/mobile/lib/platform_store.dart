import 'dart:io';

import 'package:drift/native.dart';
import 'package:path/path.dart' as path;
import 'package:path_provider/path_provider.dart';

import 'local_store.dart';

Future<LocalStore> openLocalStore() async {
  final directory = await getApplicationDocumentsDirectory();
  return LocalStore(
    NativeDatabase.createInBackground(
      File(path.join(directory.path, 'training_plus.sqlite')),
    ),
  );
}
