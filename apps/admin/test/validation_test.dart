import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:training_admin/config.dart';
import 'package:training_admin/validation.dart';

void main() {
  group('backend configuration', () {
    test('missing credentials do not enable the backend', () {
      expect(const AdminConfig(url: '', anonKey: '').isConfigured, isFalse);
      expect(
        const AdminConfig(url: 'https://project.supabase.co', anonKey: '')
            .isConfigured,
        isFalse,
      );
    });

    test('requires HTTPS except for a local development backend', () {
      expect(
        const AdminConfig(url: 'http://example.com', anonKey: 'public')
            .isConfigured,
        isFalse,
      );
      expect(
        const AdminConfig(url: 'https://project.supabase.co', anonKey: 'public')
            .isConfigured,
        isTrue,
      );
      expect(
        const AdminConfig(url: 'http://127.0.0.1:54321', anonKey: 'public')
            .isConfigured,
        isTrue,
      );
    });
  });

  group('publication scheduling', () {
    final now = DateTime.utc(2026, 1, 1);

    test('blank means publish immediately', () {
      expect(parsePublicationTime('  ', now: now), isNull);
    });

    test('normalizes an explicit timezone to UTC', () {
      expect(
        parsePublicationTime('2026-02-01T12:30:00+02:00', now: now),
        DateTime.utc(2026, 2, 1, 10, 30),
      );
    });

    test('rejects ambiguous, past, and normalized invalid dates', () {
      for (final value in [
        '2026-02-01T12:30',
        '2025-12-31T12:30:00Z',
        '2026-02-31T12:30:00Z',
        '2026-02-01T25:30:00Z',
      ]) {
        expect(
          () => parsePublicationTime(value, now: now),
          throwsFormatException,
        );
      }
    });
  });

  group('shared workout validation', () {
    Map<String, dynamic> workout() => {
          'schemaVersion': 1,
          'id': 'test-workout',
          'title': 'Test workout',
          'scoring': 'none',
          'movements': <dynamic>[],
          'sections': [
            {
              'id': 'notes',
              'title': 'Instructions',
              'format': 'notes',
              'prescriptions': <dynamic>[],
              'notes': 'Test instructions',
            },
          ],
        };

    test('canonicalizes valid domain JSON', () {
      final result = validateWorkoutJson(jsonEncode(workout()));
      expect(result['schemaVersion'], 1);
      expect(result['incomplete'], isFalse);
    });

    test('rejects unsupported schemas and missing sections', () {
      expect(
        () => validateWorkoutJson(jsonEncode(workout()..['schemaVersion'] = 99)),
        throwsFormatException,
      );
      expect(
        () => validateWorkoutJson(jsonEncode(workout()..['sections'] = [])),
        throwsArgumentError,
      );
      expect(() => validateWorkoutJson('[]'), throwsFormatException);
    });

    test('rejects unknown movement references', () {
      final value = workout();
      value['sections'] = [
        {
          'id': 'strength',
          'title': 'Strength',
          'format': 'strength',
          'prescriptions': [
            {'id': 'set', 'movementId': 'missing', 'reps': 5},
          ],
        },
      ];
      expect(
        () => validateWorkoutJson(jsonEncode(value)),
        throwsArgumentError,
      );
    });
  });
}
