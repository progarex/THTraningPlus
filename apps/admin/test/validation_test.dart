import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:training_admin/config.dart';
import 'package:training_admin/repository.dart';
import 'package:training_admin/validation.dart';

void main() {
  test(
    'server-confirmed platform administrators can manage community roles',
    () {
      final community = Community.fromJson({
        'id': 'community',
        'name': 'Community',
        'accent_color': '#2457A7',
        'logo_path': null,
      }, role: 'platformAdmin');
      expect(community.canAdminister, isTrue);
      expect(community.canEditWorkouts, isTrue);
      expect(community.canManagePrivilegedRoles, isTrue);
    },
  );

  group('backend configuration', () {
    test('missing credentials do not enable the backend', () {
      expect(const AdminConfig(url: '', anonKey: '').isConfigured, isFalse);
      expect(
        const AdminConfig(
          url: 'https://project.supabase.co',
          anonKey: '',
        ).isConfigured,
        isFalse,
      );
    });

    test('requires HTTPS except for a local development backend', () {
      expect(
        const AdminConfig(
          url: 'http://example.com',
          anonKey: 'public',
        ).isConfigured,
        isFalse,
      );
      expect(
        const AdminConfig(
          url: 'https://project.supabase.co',
          anonKey: 'public',
        ).isConfigured,
        isTrue,
      );
      expect(
        const AdminConfig(
          url: 'http://127.0.0.1:54321',
          anonKey: 'public',
        ).isConfigured,
        isTrue,
      );
    });

    test('rejects known privileged credentials', () {
      final privilegedPayload = base64Url.encode(
        utf8.encode(jsonEncode({'role': 'service_role'})),
      );
      expect(
        AdminConfig(
          url: 'https://project.supabase.co',
          anonKey: 'header.$privilegedPayload.signature',
        ).isConfigured,
        isFalse,
      );
      expect(
        const AdminConfig(
          url: 'https://project.supabase.co',
          anonKey: 'sb_secret_not-a-real-key',
        ).isConfigured,
        isFalse,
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

    test('publication includes the observed draft revision and snapshot', () {
      final definition = workout();
      final params = publicationParameters(
        communityId: 'community',
        workoutId: 'logical-workout',
        expectedRevision: 7,
        definition: definition,
      );
      definition['title'] = 'Later local edit';
      expect(params['p_expected_revision'], 7);
      expect(params['p_workout'], 'logical-workout');
      expect(params['p_title'], 'Test workout');
      expect((params['p_content'] as Map)['title'], 'Test workout');
      expect(params.containsKey('p_available_at'), isFalse);
    });

    test('publication rejects invalid revision numbers', () {
      expect(
        () => publicationParameters(
          communityId: 'community',
          workoutId: 'logical-workout',
          expectedRevision: -1,
          definition: workout(),
        ),
        throwsArgumentError,
      );
    });

    test('incomplete workouts can be saved but cannot be published', () {
      final value = jsonEncode(workout()..['incomplete'] = true);
      expect(validateWorkoutJson(value)['incomplete'], isTrue);
      expect(
        () => validateWorkoutJson(value, forPublication: true),
        throwsFormatException,
      );
    });

    test('rejects unsupported schemas and missing sections', () {
      expect(
        () =>
            validateWorkoutJson(jsonEncode(workout()..['schemaVersion'] = 99)),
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
      expect(() => validateWorkoutJson(jsonEncode(value)), throwsArgumentError);
    });
  });
}
