import 'package:drift/native.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:training_mobile/controller.dart';
import 'package:training_mobile/local_store.dart';
import 'package:training_mobile/model.dart';

Future<void> ready(AppController controller) async {
  for (var attempt = 0; attempt < 1000 && controller.state.loading; attempt++) {
    await Future<void>.delayed(const Duration(milliseconds: 1));
  }
  expect(controller.state.loading, isFalse);
  expect(controller.state.error, isNull);
}

void main() {
  test(
    'invalid backup leaves persisted state intact; valid backup replaces it',
    () async {
      final store = LocalStore(NativeDatabase.memory());
      final controller = AppController(Future.value(store));
      addTearDown(() async {
        controller.dispose();
        await store.close();
      });
      await ready(controller);
      final before = canonicalJson((await store.read())!);
      final invalid = copyJson(controller.state.data!);
      records(invalid, 'workouts').first['name'] = '';
      expect(() => controller.importBackup(invalid), throwsFormatException);
      expect(canonicalJson((await store.read())!), before);
      expect(canonicalJson(controller.state.data!), before);
      final valid = copyJson(controller.state.data!);
      final customId = newId();
      (valid['preferences'] as Json)['unit'] = 'lb';
      (valid['movements'] as List).add({
        'id': customId,
        'name': 'Custom step',
        'custom': true,
        'archived': false,
      });
      await controller.importBackup(valid);
      expect(canonicalJson((await store.read())!), canonicalJson(valid));
      expect(controller.state.preferences['unit'], 'lb');
      expect(
        byId(records(controller.state.data!, 'movements'), customId),
        isNotNull,
      );
    },
  );

  test(
    'actuals, snapshots and read-only sources survive the session workflow',
    () async {
      final store = LocalStore(NativeDatabase.memory());
      final controller = AppController(Future.value(store));
      addTearDown(() async {
        controller.dispose();
        await store.close();
      });
      await ready(controller);
      await expectLater(
        controller.deleteWorkout(sampleWorkoutId),
        throwsFormatException,
      );
      final copyId = await controller.duplicateWorkout(sampleWorkoutId);
      final copy = byId(records(controller.state.data!, 'workouts'), copyId)!;
      expect(copy['sourceWorkoutId'], sampleWorkoutId);
      expect(copy['sourceWorkoutVersion'], 1);
      expect(copy['version'], 1);
      final sessionId = await controller.start(copyId);
      await expectLater(controller.start(copyId), throwsFormatException);
      await expectLater(
        controller.sessionStatus(sessionId, 'finished'),
        throwsFormatException,
      );
      final session = byId(
        records(controller.state.data!, 'sessions'),
        sessionId,
      )!;
      final snapshot = session['snapshot'] as Json;
      final section = records(snapshot, 'sections').first;
      final exercise = records(section, 'exercises').first;
      final log = <String, dynamic>{
        'id': newId(),
        'sectionId': section['id'],
        'exerciseId': exercise['id'],
        'reps': 8,
        'loadGrams': 25000,
        'durationMs': null,
        'distanceMm': null,
        'rounds': null,
        'completed': false,
      };
      await controller.saveLog(sessionId, log);
      expect(
        sessionTotals(
          byId(records(controller.state.data!, 'sessions'), sessionId)!,
        )['completed'],
        0,
      );
      await expectLater(
        controller.sessionStatus(sessionId, 'finished'),
        throwsFormatException,
      );
      log['completed'] = true;
      await controller.saveLog(sessionId, log);
      await controller.sessionStatus(sessionId, 'paused');
      await controller.sessionStatus(sessionId, 'running');
      await controller.sessionStatus(sessionId, 'finished');
      final changed = copyJson(
        byId(records(controller.state.data!, 'workouts'), copyId)!,
      )..['name'] = 'Later template edit';
      await controller.saveWorkout(changed);
      final historical = byId(
        records(controller.state.data!, 'sessions'),
        sessionId,
      )!;
      expect(
        (historical['snapshot'] as Json)['name'],
        isNot('Later template edit'),
      );
      expect(sessionTotals(historical)['volumeGrams'], 200000);
      log['reps'] = 4;
      await controller.saveLog(sessionId, log);
      expect(
        sessionTotals(
          byId(records(controller.state.data!, 'sessions'), sessionId)!,
        )['volumeGrams'],
        100000,
      );
      await controller.deleteLog(sessionId, log['id'] as String);
      expect(
        sessionTotals(
          byId(records(controller.state.data!, 'sessions'), sessionId)!,
        )['volumeGrams'],
        0,
      );
      await controller.deleteWorkout(copyId);
      expect(
        byId(records(controller.state.data!, 'sessions'), sessionId),
        isNotNull,
      );
    },
  );

  test(
    'cold-start running timers require a choice and recover paused',
    () async {
      final store = LocalStore(NativeDatabase.memory());
      final first = AppController(Future.value(store));
      await ready(first);
      final id = await first.start(sampleWorkoutId);
      first.dispose();
      final reopened = AppController(Future.value(store));
      addTearDown(() async {
        reopened.dispose();
        await store.close();
      });
      await ready(reopened);
      expect(reopened.state.recovery, isTrue);
      await expectLater(
        reopened.sessionStatus(id, 'finished'),
        throwsFormatException,
      );
      await reopened.recover(false);
      expect(reopened.state.recovery, isFalse);
      expect(reopened.state.active!['status'], 'paused');
      await reopened.sessionStatus(id, 'running');
      await reopened.sessionStatus(id, 'abandoned');
      expect(reopened.state.active, isNull);
    },
  );
}
