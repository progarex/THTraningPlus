import 'package:training_domain/training_domain.dart' as domain;

import 'model.dart';

final formatNames = domain.WorkoutFormat.values.map((f) => f.name).toSet();
final scoringNames = domain.Scoring.values.map((s) => s.name).toList();

String formatLabel(String name, {bool spanish = false}) => spanish
    ? switch (name) {
        'strength' => 'Fuerza',
        'forTime' => 'Por tiempo',
        'amrap' => 'AMRAP',
        'emom' => 'EMOM',
        'intervals' => 'Intervalos',
        'tabata' => 'Tabata',
        'chipper' => 'Chipper',
        'maxEffort' => 'Esfuerzo máximo',
        'cardio' => 'Cardio',
        'notes' => 'Notas',
        'free' => 'Libre',
        _ => name,
      }
    : switch (name) {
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

String formatHelp(String name, {bool spanish = false}) => spanish
    ? switch (name) {
        'strength' =>
          'Series ordenadas con repeticiones y carga opcional. El descanso es orientativo.',
        'forTime' || 'chipper' =>
          'Completa el trabajo prescrito. Trabajo / límite indica el tiempo máximo.',
        'amrap' => 'Tantas rondas como puedas durante el tiempo de trabajo.',
        'emom' =>
          'Un intervalo de trabajo por ronda. Los segundos de trabajo son el intervalo completo; se ignora el descanso.',
        'intervals' ||
        'tabata' => 'Repite el trabajo y el descanso indicados en cada ronda.',
        'maxEffort' =>
          'Registra tu mejor esfuerzo real; los objetivos no cuentan como resultados.',
        'cardio' =>
          'Usa la duración como guía; registra la distancia o duración real.',
        'notes' =>
          'Solo instrucciones. Sin ejercicios prescritos ni puntuación numérica.',
        'free' =>
          'Sección abierta con ejercicios opcionales e instrucciones propias.',
        _ => '',
      }
    : switch (name) {
        'strength' =>
          'Ordered sets with target reps and optional load. Rest is a guide.',
        'forTime' || 'chipper' =>
          'Complete the prescribed work. Work / cap is the time cap.',
        'amrap' => 'As many rounds as possible in the work duration.',
        'emom' =>
          'One work interval per round. Work seconds is the full interval length; rest is ignored.',
        'intervals' || 'tabata' =>
          'Repeat work seconds and explicit rest seconds for each round.',
        'maxEffort' =>
          'Record an actual best effort; targets do not count as results.',
        'cardio' =>
          'Use the work duration as your guide; log actual distance or duration.',
        'notes' =>
          'Instructions only. No prescribed movements or numeric score.',
        'free' =>
          'An open section with optional movements and your own instructions.',
        _ => '',
      };

domain.Movement toDomainMovement(Json movement) {
  if (movement['domain'] is Json) {
    final canonical = copyJson(movement['domain'] as Json);
    canonical['id'] = movement['id'];
    final labels = Map<String, String>.from(canonical['labels'] as Map);
    labels['en'] = movement['name'] as String;
    canonical['labels'] = labels;
    return domain.Movement.fromJson(canonical);
  }
  return domain.Movement(
    id: movement['id'] as String,
    labels: {'en': movement['name'] as String},
    source: movement['custom'] == false
        ? domain.MovementSource.original
        : domain.MovementSource.user,
    bodyweight: movement['bodyweight'] == true,
  );
}

domain.Workout toDomainWorkout(Json workout) {
  final metadata = workout['domainMetadata'] as Json? ?? <String, dynamic>{};
  final movementMap = <String, domain.Movement>{};
  for (final canonical in (workout['domainMovements'] as List? ?? const [])) {
    final movement = domain.Movement.fromJson(canonical as Json);
    movementMap[movement.id] = movement;
  }
  for (final section in records(workout, 'sections')) {
    for (final exercise in records(section, 'exercises')) {
      final id = exercise['movementId'] as String;
      movementMap[id] = exercise['movement'] is Json
          ? domain.Movement.fromJson(exercise['movement'] as Json)
          : movementMap[id] ??
                domain.Movement(
                  id: id,
                  labels: {'en': exercise['name'] as String},
                );
    }
  }
  return domain.Workout(
    id: workout['id'] as String,
    title: workout['name'] as String,
    notes: workout['notes'] as String,
    scoring: domain.Scoring.values.byName(
      workout['scoring'] as String? ?? 'none',
    ),
    incomplete: metadata['incomplete'] as bool? ?? false,
    category: metadata['category'] as String? ?? 'general',
    difficulty: metadata['difficulty'] as String?,
    equipment: List<String>.from(metadata['equipment'] as List? ?? const []),
    tags: List<String>.from(metadata['tags'] as List? ?? const []),
    source:
        metadata['source'] as String? ??
        (workout['source'] == true ? 'original' : 'user'),
    sourceReference:
        metadata['sourceReference'] as String? ??
        (workout['sourceWorkoutId'] == null
            ? null
            : 'training-plus:workout:${workout['sourceWorkoutId']}@${workout['sourceWorkoutVersion']}'),
    version: workout['version'] as int,
    benchmarkKey: metadata['benchmarkKey'] as String?,
    parentId:
        metadata['parentId'] as String? ??
        workout['sourceWorkoutId'] as String?,
    ownerId: metadata['ownerId'] as String?,
    movements: movementMap.values.toList(),
    sections: records(workout, 'sections').map((section) {
      final format = domain.WorkoutFormat.values.byName(
        section['format'] as String,
      );
      final milliseconds = section['durationMs'] as int?;
      final interval = [
        domain.WorkoutFormat.emom,
        domain.WorkoutFormat.intervals,
        domain.WorkoutFormat.tabata,
      ].contains(format);
      final timing = section['canonicalTiming'] as Json?;
      return domain.WorkoutSection(
        id: section['id'] as String,
        title: section['name'] as String,
        notes: section['notes'] as String? ?? '',
        format: format,
        rounds: timing != null
            ? timing['rounds'] as int?
            : section['rounds'] as int?,
        durationMs: timing != null
            ? timing['durationMs'] as int?
            : [
                domain.WorkoutFormat.amrap,
                domain.WorkoutFormat.cardio,
              ].contains(format)
            ? milliseconds
            : null,
        workMs: timing != null
            ? timing['workMs'] as int?
            : interval
            ? milliseconds
            : null,
        restMs: timing != null
            ? timing['restMs'] as int?
            : interval
            ? section['restMs'] as int?
            : null,
        timeCapMs: timing != null
            ? timing['timeCapMs'] as int?
            : [
                domain.WorkoutFormat.forTime,
                domain.WorkoutFormat.chipper,
              ].contains(format)
            ? milliseconds
            : null,
        prescriptions: records(section, 'exercises')
            .map(
              (e) => domain.Prescription(
                id: e['id'] as String,
                movementId: e['movementId'] as String,
                reps: e['reps'] as int?,
                loadGrams: e['loadGrams'] as int?,
                durationMs: e['durationMs'] as int?,
                distanceMm: e['distanceMm'] as int?,
                calories: e['calories'] as int?,
              ),
            )
            .toList(),
      );
    }).toList(),
  );
}

// These are the only catalogue interchange boundaries. Local backups use a
// separate envelope; published/admin JSON always uses shared Workout.toJson.
Json toCanonicalWorkout(Json workout) => toDomainWorkout(workout).toJson();

Json fromCanonicalWorkout(Json canonical) {
  final workout = domain.Workout.fromJson(canonical);
  final metadata = workout.toJson()
    ..remove('id')
    ..remove('title')
    ..remove('notes')
    ..remove('scoring')
    ..remove('sections')
    ..remove('movements');
  return {
    'id': workout.id,
    'version': workout.version,
    'name': workout.title,
    'notes': workout.notes,
    'scoring': workout.scoring.name,
    'source': false,
    'archived': false,
    'domainMetadata': metadata,
    'domainMovements': workout.movements.map((m) => m.toJson()).toList(),
    'sections': workout.sections
        .map(
          (section) => {
            'id': section.id,
            'name': section.title,
            'notes': section.notes,
            'format': section.format.name,
            'rounds': section.rounds,
            'durationMs':
                section.workMs ?? section.durationMs ?? section.timeCapMs,
            'restMs': section.restMs,
            'canonicalTiming': {
              'rounds': section.rounds,
              'durationMs': section.durationMs,
              'workMs': section.workMs,
              'restMs': section.restMs,
              'timeCapMs': section.timeCapMs,
            },
            'exercises': section.prescriptions.map((p) {
              final movement = workout.movements.firstWhere(
                (m) => m.id == p.movementId,
              );
              return {
                'id': p.id,
                'movementId': p.movementId,
                'name': movement.label('en'),
                'movement': movement.toJson(),
                'reps': p.reps,
                'loadGrams': p.loadGrams,
                'durationMs': p.durationMs,
                'distanceMm': p.distanceMm,
                'calories': p.calories,
              };
            }).toList(),
          },
        )
        .toList(),
  };
}

domain.ResultScore toDomainScore(Json session) {
  final completed = records(
    session,
    'logs',
  ).where((log) => actualSetForLog(log).counts).toList();
  int? total(String key) {
    final values = completed.where((l) => l[key] != null).toList();
    if (values.isEmpty) return null;
    return values.fold<int>(0, (sum, l) => sum + (l[key] as int));
  }

  final loads =
      completed
          .where((l) => l['loadGrams'] != null)
          .map((l) => l['loadGrams'] as int)
          .toList()
        ..sort();
  return domain.ResultScore(
    timeMs: total('durationMs'),
    reps: total('reps'),
    rounds: total('rounds'),
    distanceMm: total('distanceMm'),
    calories: total('calories'),
    loadGrams: loads.isEmpty ? null : loads.last,
    // Session termination is not evidence that the entire prescription passed.
    passed: session['passed'] as bool?,
  );
}

Json toCanonicalActualSet(Json session, Json log) {
  final section = byId(
    records(session['snapshot'] as Json, 'sections'),
    log['sectionId'] as String,
  );
  require(section != null, 'Result section is missing from its snapshot.');
  final exercise = byId(
    sessionExercises(section!),
    log['exerciseId'] as String,
  );
  require(exercise != null, 'Result movement is missing from its snapshot.');
  return actualSetForLog(
    log,
    movementId: exercise!['movementId'] as String? ?? exercise['id'] as String,
    prescriptionId: exercise['movementId'] == null
        ? null
        : exercise['id'] as String,
  ).toJson();
}

String? actualScoreLabel(Json session, String unit) {
  final scoring = toDomainWorkout(session['snapshot'] as Json).scoring;
  final score = toDomainScore(session);
  if (scoring == domain.Scoring.none || !score.supports(scoring)) return null;
  return switch (scoring) {
    domain.Scoring.none => null,
    domain.Scoring.time => '${compact(score.timeMs! / 1000)} s',
    domain.Scoring.roundsReps => '${score.rounds} + ${score.reps}',
    domain.Scoring.reps => '${score.reps} reps',
    domain.Scoring.load =>
      '${compact(displayLoad(score.loadGrams!, unit))} $unit',
    domain.Scoring.distance => '${compact(score.distanceMm! / 1000)} m',
    domain.Scoring.calories => '${score.calories} kcal',
    domain.Scoring.passFail => score.passed == true ? 'PASS' : 'FAIL',
  };
}

void validateDomainWorkout(Json workout) {
  toDomainWorkout(workout);
}
