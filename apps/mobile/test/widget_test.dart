import 'package:drift/native.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:training_mobile/app.dart';
import 'package:training_mobile/controller.dart';
import 'package:training_mobile/local_store.dart';
import 'package:training_mobile/model.dart';
import 'package:training_mobile/session.dart';
import 'package:training_mobile/share_card.dart';

void main() {
  testWidgets('share cards render at exact requested pixel dimensions', (
    tester,
  ) async {
    await tester.binding.setSurfaceSize(const Size(1080, 1920));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    final boundaryKey = GlobalKey();
    final session = <String, dynamic>{
      'snapshot': records(initialData(), 'workouts').single,
      'status': 'finished',
      'variant': 'rx',
      'elapsedMilliseconds': 120000,
      'anchor': null,
      'logs': <Json>[],
    };
    for (final height in [360, 450, 640]) {
      await tester.pumpWidget(
        MaterialApp(
          home: Center(
            child: RepaintBoundary(
              key: boundaryKey,
              child: SizedBox(
                width: 360,
                height: height.toDouble(),
                child: ResultImage(session: session, unit: 'kg'),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      final boundary =
          boundaryKey.currentContext!.findRenderObject()!
              as RenderRepaintBoundary;
      final image = await boundary.toImage(pixelRatio: 3);
      try {
        expect(image.width, 1080);
        expect(image.height, height * 3);
      } finally {
        image.dispose();
      }
    }
  });

  testWidgets('offline launch reaches the library without authentication', (
    tester,
  ) async {
    await tester.binding.setSurfaceSize(const Size(900, 1200));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    final db = LocalStore(NativeDatabase.memory());
    await tester.pumpWidget(
      ProviderScope(
        overrides: [storeProvider.overrideWithValue(Future.value(db))],
        child: const TrainingApp(),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('Local only'), findsOneWidget);
    expect(find.text('Make room for progress.'), findsOneWidget);
    await tester.tap(find.text('Library'));
    await tester.pumpAndSettle();
    expect(find.text('Your training library'), findsOneWidget);
    expect(find.text('Everyday foundation'), findsOneWidget);
    await tester.pumpWidget(const SizedBox.shrink());
    await db.close();
  });

  testWidgets('actuals start empty and need explicit successful completion', (
    tester,
  ) async {
    Json? saved;
    await tester.pumpWidget(
      MaterialApp(
        home: Builder(
          builder: (context) => Scaffold(
            body: TextButton(
              onPressed: () async {
                saved = await showDialog<Json>(
                  context: context,
                  builder: (_) => ActualLogDialog(
                    section: const {'id': sampleSectionId},
                    exercise: {
                      'id': sampleExerciseId(0),
                      'name': 'Air squat',
                      'reps': 50,
                    },
                    unit: 'kg',
                  ),
                );
              },
              child: const Text('Open actuals'),
            ),
          ),
        ),
      ),
    );
    await tester.tap(find.text('Open actuals'));
    await tester.pumpAndSettle();
    final reps = find.widgetWithText(TextField, 'Actual reps');
    expect(tester.widget<TextField>(reps).controller!.text, isEmpty);
    expect(
      tester.widget<CheckboxListTile>(find.byType(CheckboxListTile)).value,
      isFalse,
    );
    await tester.ensureVisible(find.byType(CheckboxListTile));
    await tester.tap(find.text('I completed this effort successfully'));
    await tester.pump();
    await tester.tap(find.text('Save completed record'));
    await tester.pumpAndSettle();
    expect(saved, isNull);
    expect(find.textContaining('Enter at least one positive'), findsOneWidget);
    await tester.ensureVisible(reps);
    await tester.enterText(reps, '8');
    await tester.tap(find.text('Save completed record'));
    await tester.pumpAndSettle();
    expect(saved!['reps'], 8);
    expect(saved!['completed'], isTrue);
    expect(saved!['loadGrams'], isNull);
  });
}
