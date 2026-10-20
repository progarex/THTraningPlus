import 'package:training_domain/training_domain.dart' as domain;

import 'model.dart';

final formatNames = domain.WorkoutFormat.values.map((f) => f.name).toSet();
final scoringNames = domain.Scoring.values.map((s) => s.name).toList();

String formatLabel(String name) => switch (name) {
  'strength' => 'Strength',
  'forTime' => 'For time',
  'amrap' => 'AMRAP',
  'emom' => 'EMOM',
  'intervals' => 'Intervals',
  'tabata' => 'Tabata',
  'chipper' => 'Chipper',
  'maxEffort' => 'Max effort',
  'cardio' => 'Cardio',
  'notes' => 'Notes',
  'free' => 'Free',
  _ => name,
};

String formatHelp(String name) => switch (name) {
  'strength' => 'Ordered sets with target reps and optional load. Rest is a guide.',
  'forTime' || 'chipper' => 'Complete the prescribed work. Work / cap is the time cap.',
  'amrap' => 'As many rounds as possible in the work duration.',
  'emom' => 'One work interval per round. Work seconds is the full interval length; rest is ignored.',
  'intervals' || 'tabata' => 'Repeat work seconds and explicit rest seconds for each round.',
  'maxEffort' => 'Record an actual best effort; targets do not count as results.',
  'cardio' => 'Use the work duration as your guide; log actual distance or duration.',
  'notes' => 'Instructions only. No prescribed movements or numeric score.',
  'free' => 'An open section with optional movements and your own instructions.',
  _ => '',
};

domain.Workout toDomainWorkout(Json workout) {
  final movementMap = <String, domain.Movement>{};
  for (final section in records(workout, 'sections')) {
    for (final exercise in records(section, 'exercises')) {
      movementMap[exercise['movementId'] as String] = domain.Movement(
        id: exercise['movementId'] as String,
        labels: {'en': exercise['name'] as String},
        source: domain.MovementSource.user,
        bodyweight: number(exercise['loadKg']) == 0,
      );
    }
  }
  return domain.Workout(
    id: workout['id'] as String,
    title: workout['name'] as String,
    notes: workout['notes'] as String,
    scoring: domain.Scoring.values.byName(workout['scoring'] as String? ?? 'none'),
    movements: movementMap.values.toList(),
    sections: records(workout, 'sections').map((section) {
      final format = domain.WorkoutFormat.values.byName(section['format'] as String);
      final seconds = number(section['seconds']).toInt() * 1000;
      final interval = [domain.WorkoutFormat.emom, domain.WorkoutFormat.intervals,
        domain.WorkoutFormat.tabata].contains(format);
      return domain.WorkoutSection(
        id: section['id'] as String,
        title: section['name'] as String,
        notes: section['notes'] as String? ?? '',
        format: format,
        rounds: number(section['rounds']).toInt(),
        durationMs: [domain.WorkoutFormat.amrap, domain.WorkoutFormat.cardio]
            .contains(format) ? seconds : null,
        workMs: interval ? seconds : null,
        restMs: interval ? number(section['restSeconds']).toInt() * 1000 : null,
        timeCapMs: [domain.WorkoutFormat.forTime, domain.WorkoutFormat.chipper]
            .contains(format) ? seconds : null,
        prescriptions: records(section, 'exercises').map((e) => domain.Prescription(
          id: e['id'] as String,
          movementId: e['movementId'] as String,
          reps: number(e['reps']).toInt(),
          loadGrams: (number(e['loadKg']) * 1000).round(),
        )).toList(),
      );
    }).toList(),
  );
}

void validateDomainWorkout(Json workout) {
  toDomainWorkout(workout);
}
