import 'dart:async';
import 'dart:math';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'app.dart';
import 'controller.dart';
import 'formats.dart';
import 'model.dart';

class SessionScreen extends ConsumerStatefulWidget {
  const SessionScreen({super.key, required this.id});
  final String id;
  @override
  ConsumerState<SessionScreen> createState() => _SessionScreenState();
}

class _SessionScreenState extends ConsumerState<SessionScreen> {
  Timer? ticker;
  bool busy = false;
  @override
  void initState() {
    super.initState();
    // Repaint only. Elapsed time is always derived from persisted wall anchors.
    ticker = Timer.periodic(const Duration(seconds: 1), (_) {
      if (mounted) setState(() {});
    });
  }

  @override
  void dispose() {
    ticker?.cancel();
    super.dispose();
  }

  Future<void> run(Future<void> Function() task) async {
    if (busy) return;
    setState(() => busy = true);
    await perform(context, task);
    if (mounted) setState(() => busy = false);
  }

  Future<void> editLog(
    Json session,
    Json section,
    Json exercise, [
    Json? existing,
  ]) async {
    final unit = ref.read(appProvider).preferences['unit'] as String;
    final result = await showDialog<Json>(
      context: context,
      builder: (_) => ActualLogDialog(
        section: section,
        exercise: exercise,
        unit: unit,
        existing: existing,
      ),
    );
    if (result == null || !mounted) return;
    await run(() => ref.read(appProvider.notifier).saveLog(widget.id, result));
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(appProvider);
    if (state.data == null) return const SizedBox.shrink();
    final session = byId(records(state.data!, 'sessions'), widget.id);
    if (session == null) {
      return EmptyState(
        tr(context, 'Session not found.', 'Sesión no encontrada.'),
      );
    }
    final workout = session['snapshot'] as Json;
    final active = ['running', 'paused'].contains(session['status']);
    final unit = state.preferences['unit'] as String;
    final controller = ref.read(appProvider.notifier);
    final logs = records(session, 'logs');
    final totals = sessionTotals(session);
    final timerSection = byId(
      records(workout, 'sections'),
      session['timerSectionId'] as String?,
    );
    return PageBody(
      children: [
        PageHeading(
          workout['name'] as String,
          '${statusLabel(context, session['status'] as String)} • '
          '${tr(context, 'Planned variant', 'Variante prevista')}: '
          '${session['variant'] == 'rx' ? 'RX' : tr(context, 'Scaled', 'Adaptado')} • '
          '${tr(context, 'Immutable session snapshot', 'Copia inmutable de la sesión')}',
        ),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Column(
              children: [
                Text(
                  tr(context, 'SESSION TIME', 'TIEMPO DE SESIÓN'),
                  style: Theme.of(context).textTheme.labelLarge,
                ),
                const SizedBox(height: 8),
                Text(
                  clock(
                    state.recovery
                        ? (session['elapsedMilliseconds'] as int) ~/ 1000
                        : elapsed(session),
                  ),
                  style: Theme.of(context).textTheme.displayMedium?.copyWith(
                    fontWeight: FontWeight.w800,
                    color: Theme.of(context).colorScheme.secondary,
                  ),
                ),
                if (active) ...[
                  const SizedBox(height: 16),
                  FilledButton.icon(
                    onPressed: busy || state.recovery
                        ? null
                        : () => run(
                            () => controller.sessionStatus(
                              widget.id,
                              session['status'] == 'running'
                                  ? 'paused'
                                  : 'running',
                            ),
                          ),
                    icon: Icon(
                      session['status'] == 'running'
                          ? Icons.pause
                          : Icons.play_arrow,
                    ),
                    label: Text(
                      session['status'] == 'running'
                          ? tr(context, 'Pause', 'Pausar')
                          : tr(context, 'Resume', 'Reanudar'),
                    ),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    tr(
                      context,
                      'Timer pauses do not complete any movement.',
                      'Pausar el cronómetro no completa ningún ejercicio.',
                    ),
                    textAlign: TextAlign.center,
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                ],
              ],
            ),
          ),
        ),
        if (timerSection != null) sectionTimer(session, timerSection),
        const SizedBox(height: 16),
        TotalsCard(totals: totals, unit: unit),
        if (workout['scoring'] == 'passFail') ...[
          const SizedBox(height: 12),
          SegmentedButton<bool>(
            emptySelectionAllowed: true,
            selected: session['passed'] is bool
                ? {session['passed'] as bool}
                : {},
            segments: [
              ButtonSegment(
                value: true,
                label: Text(tr(context, 'Explicit PASS', 'APROBADO explícito')),
              ),
              ButtonSegment(
                value: false,
                label: Text(tr(context, 'Explicit FAIL', 'FALLO explícito')),
              ),
            ],
            onSelectionChanged: busy || state.recovery
                ? null
                : (values) => run(
                    () => controller.setSessionOutcome(
                      widget.id,
                      values.firstOrNull,
                    ),
                  ),
          ),
        ],
        if ((workout['scoring'] as String? ?? 'none') != 'none')
          Card(
            child: ListTile(
              leading: const Icon(Icons.assessment_outlined),
              title: Text(
                tr(
                  context,
                  'Actual score — entered metrics only',
                  'Puntuación real — solo métricas introducidas',
                ),
              ),
              subtitle: Text(
                actualScoreLabel(session, unit) ??
                    tr(
                      context,
                      'Not enough measured data for this score. Session time and targets are not a score.',
                      'Faltan datos reales para esta puntuación. El tiempo de sesión y los objetivos no son una puntuación.',
                    ),
              ),
            ),
          ),
        const SizedBox(height: 20),
        if (active)
          Padding(
            padding: const EdgeInsets.only(bottom: 16),
            child: Text(
              tr(
                context,
                'Targets are not results. Add an effort and enter your actual numbers, then explicitly mark it completed. Add a separate record for each set or round.',
                'Los objetivos no son resultados. Añade un esfuerzo, introduce tus números reales y márcalo como completado. Añade un registro por serie o ronda.',
              ),
            ),
          ),
        for (final section in records(workout, 'sections'))
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    section['name'] as String,
                    style: Theme.of(context).textTheme.titleLarge,
                  ),
                  const SizedBox(height: 8),
                  Text(
                    '${formatLabel(section['format'] as String, spanish: Localizations.localeOf(context).languageCode == 'es')} • '
                    '${section['rounds'] ?? '?'} ${tr(context, 'rounds', 'rondas')} • '
                    '${millisecondsLabel(section['durationMs'] as int?)}s ${tr(context, 'work/cap', 'trabajo/límite')} • '
                    '${millisecondsLabel(section['restMs'] as int?)}s ${tr(context, 'rest', 'descanso')}',
                  ),
                  if ((section['notes'] as String? ?? '').isNotEmpty) ...[
                    const SizedBox(height: 8),
                    Text(section['notes'] as String),
                  ],
                  if (active && section['format'] != 'notes')
                    TextButton.icon(
                      icon: const Icon(Icons.timer_outlined),
                      onPressed:
                          busy ||
                              state.recovery ||
                              session['status'] != 'running' ||
                              section['durationMs'] == null
                          ? null
                          : () => run(
                              () => controller.startSectionTimer(
                                widget.id,
                                section['id'] as String,
                              ),
                            ),
                      label: Text(
                        tr(
                          context,
                          'Start / restart section timer',
                          'Iniciar / reiniciar cronómetro de sección',
                        ),
                      ),
                    ),
                  const Divider(height: 24),
                  for (final exercise in sessionExercises(section)) ...[
                    Row(
                      children: [
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                exercise['name'] as String,
                                style: const TextStyle(
                                  fontWeight: FontWeight.w700,
                                  fontSize: 16,
                                ),
                              ),
                              if (targetSummary(exercise, unit).isNotEmpty)
                                Text(
                                  '${tr(context, 'Target', 'Objetivo')}: ${targetSummary(exercise, unit)}',
                                  style: Theme.of(context).textTheme.bodySmall,
                                ),
                            ],
                          ),
                        ),
                        if (active)
                          IconButton.filledTonal(
                            tooltip: tr(
                              context,
                              'Log actual effort',
                              'Registrar esfuerzo real',
                            ),
                            onPressed: busy || state.recovery
                                ? null
                                : () => editLog(session, section, exercise),
                            icon: const Icon(Icons.add),
                          ),
                      ],
                    ),
                    for (final log in logs.where(
                      (l) => l['exerciseId'] == exercise['id'],
                    ))
                      ListTile(
                        contentPadding: EdgeInsets.zero,
                        leading: Icon(
                          log['completed'] == true
                              ? Icons.check_circle
                              : Icons.radio_button_unchecked,
                          color: log['completed'] == true
                              ? Theme.of(context).colorScheme.secondary
                              : null,
                        ),
                        title: Text(resultLabel(context, log, unit)),
                        subtitle: Text(
                          log['completed'] == true
                              ? tr(
                                  context,
                                  'Explicitly completed',
                                  'Completado explícitamente',
                                )
                              : tr(
                                  context,
                                  'Incomplete • excluded from totals',
                                  'Incompleto • excluido de totales',
                                ),
                        ),
                        onTap: busy || state.recovery
                            ? null
                            : () => editLog(session, section, exercise, log),
                        trailing: IconButton(
                          tooltip: tr(
                            context,
                            'Delete result record',
                            'Eliminar registro',
                          ),
                          onPressed: busy || state.recovery
                              ? null
                              : () => run(() async {
                                  if (await confirm(
                                    context,
                                    tr(
                                      context,
                                      'Delete this result?',
                                      '¿Eliminar este resultado?',
                                    ),
                                    tr(
                                      context,
                                      'Totals will be recalculated immediately.',
                                      'Los totales se recalcularán inmediatamente.',
                                    ),
                                  )) {
                                    await controller.deleteLog(
                                      widget.id,
                                      log['id'] as String,
                                    );
                                  }
                                }),
                          icon: const Icon(Icons.delete_outline, size: 20),
                        ),
                      ),
                    const SizedBox(height: 16),
                  ],
                ],
              ),
            ),
          ),
        const SizedBox(height: 20),
        if (active) ...[
          FilledButton.icon(
            onPressed: busy || state.recovery
                ? null
                : () => run(() async {
                    if (await confirm(
                      context,
                      tr(context, 'Finish session?', '¿Finalizar sesión?'),
                      tr(
                        context,
                        'Only explicitly completed actual records count. Unlogged movements and incomplete records will NOT be marked completed.',
                        'Solo cuentan los registros reales marcados como completados. Los ejercicios sin registrar y los registros incompletos NO se completarán.',
                      ),
                      action: tr(context, 'Finish', 'Finalizar'),
                    )) {
                      await controller.sessionStatus(widget.id, 'finished');
                    }
                  }),
            icon: const Icon(Icons.check),
            label: Text(tr(context, 'Finish session', 'Finalizar sesión')),
          ),
          const SizedBox(height: 8),
          TextButton(
            onPressed: busy || state.recovery
                ? null
                : () => run(() async {
                    if (await confirm(
                      context,
                      tr(context, 'Abandon session?', '¿Abandonar sesión?'),
                      tr(
                        context,
                        'Entered records stay in history, but this will not count as a finished session.',
                        'Los registros permanecen en el historial, pero la sesión no contará como finalizada.',
                      ),
                    )) {
                      await controller.sessionStatus(widget.id, 'abandoned');
                    }
                  }),
            child: Text(tr(context, 'Abandon session', 'Abandonar sesión')),
          ),
        ] else ...[
          FilledButton.icon(
            icon: const Icon(Icons.ios_share),
            onPressed: () => context.go('/share/${widget.id}'),
            label: Text(
              tr(context, 'Share a local image', 'Compartir imagen local'),
            ),
          ),
          const SizedBox(height: 8),
          Text(
            tr(
              context,
              'Tap a record to correct it. Your totals always use the current records.',
              'Toca un registro para corregirlo. Los totales siempre usan los registros actuales.',
            ),
          ),
        ],
        if (busy) const LinearProgressIndicator(),
      ],
    );
  }

  Widget sectionTimer(Json session, Json section) {
    final used = max(
      0,
      elapsedMilliseconds(session) - (session['timerStartedElapsedMs'] as int),
    );
    final work = section['durationMs'] as int;
    final rest =
        section['format'] == 'emom' ||
            !['intervals', 'tabata'].contains(section['format'])
        ? 0
        : section['restMs'] as int;
    final rounds = section['rounds'] as int? ?? 1;
    final interval = [
      'emom',
      'intervals',
      'tabata',
    ].contains(section['format']);
    final cycle = work + rest;
    final done = interval ? used >= rounds * cycle : used >= work;
    final inRest = interval && used % cycle >= work;
    final remaining = interval
        ? (inRest ? cycle - used % cycle : work - used % cycle)
        : max(0, work - used);
    return Card(
      color: Theme.of(context).colorScheme.secondaryContainer,
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          children: [
            Text(
              '${section['name']} • ${done
                  ? tr(context, 'Timer ended', 'Cronómetro finalizado')
                  : inRest
                  ? tr(context, 'REST', 'DESCANSO')
                  : tr(context, 'WORK', 'TRABAJO')}',
              style: Theme.of(context).textTheme.titleMedium,
            ),
            Text(
              clock(done ? 0 : remaining ~/ 1000),
              style: Theme.of(context).textTheme.headlineLarge,
            ),
            if (interval)
              Text(
                '${tr(context, 'Interval', 'Intervalo')} ${min(rounds, used ~/ cycle + 1)} / $rounds',
              ),
            Text(
              tr(
                context,
                'Visual guide only. No effort is completed automatically.',
                'Solo guía visual. No se completa ningún esfuerzo automáticamente.',
              ),
              textAlign: TextAlign.center,
              style: Theme.of(context).textTheme.bodySmall,
            ),
          ],
        ),
      ),
    );
  }
}

String statusLabel(BuildContext context, String status) => switch (status) {
  'running' => tr(context, 'Running', 'En curso'),
  'paused' => tr(context, 'Paused', 'Pausada'),
  'finished' => tr(context, 'Finished', 'Finalizada'),
  'abandoned' => tr(context, 'Abandoned', 'Abandonada'),
  _ => status,
};

String resultLabel(BuildContext context, Json log, String unit) {
  final values = <String>[];
  if (log['reps'] != null) values.add('${compact(number(log['reps']))} reps');
  if (log['loadGrams'] != null)
    values.add('${compact(displayLoad(log['loadGrams'] as int, unit))} $unit');
  if (log['durationMs'] != null)
    values.add('${compact((log['durationMs'] as int) / 1000)} s');
  if (log['distanceMm'] != null)
    values.add('${compact((log['distanceMm'] as int) / 1000)} m');
  if (log['calories'] != null)
    values.add('${compact(number(log['calories']))} kcal');
  if (log['rounds'] != null)
    values.add(
      '${compact(number(log['rounds']))} ${tr(context, 'rounds', 'rondas')}',
    );
  return values.isEmpty
      ? tr(context, 'No actual values entered', 'Sin valores reales')
      : values.join(' • ');
}

class TotalsCard extends StatelessWidget {
  const TotalsCard({super.key, required this.totals, required this.unit});
  final Json totals;
  final String unit;
  @override
  Widget build(BuildContext context) => Card(
    child: Padding(
      padding: const EdgeInsets.all(16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            tr(context, 'COMPLETED ACTUALS', 'RESULTADOS COMPLETADOS'),
            style: Theme.of(context).textTheme.labelLarge,
          ),
          const SizedBox(height: 12),
          Wrap(
            spacing: 20,
            runSpacing: 12,
            children: [
              Text(
                '${totals['completed']} ${tr(context, 'records', 'registros')}',
              ),
              Text('${compact(number(totals['reps']))} reps'),
              Text(
                '${compact(displayLoad(totals['volumeGrams'] as int, unit))} $unit '
                '${tr(context, 'volume', 'volumen')}',
              ),
              Text('${compact((totals['durationMs'] as int) / 1000)} s'),
              Text('${compact((totals['distanceMm'] as int) / 1000)} m'),
              Text('${compact(number(totals['calories']))} kcal'),
              Text(
                '${compact(number(totals['rounds']))} ${tr(context, 'rounds', 'rondas')}',
              ),
            ],
          ),
        ],
      ),
    ),
  );
}

class ActualLogDialog extends StatefulWidget {
  const ActualLogDialog({
    super.key,
    required this.section,
    required this.exercise,
    required this.unit,
    this.existing,
  });
  final Json section;
  final Json exercise;
  final String unit;
  final Json? existing;
  @override
  State<ActualLogDialog> createState() => _ActualLogDialogState();
}

class _ActualLogDialogState extends State<ActualLogDialog> {
  final fields = <String, TextEditingController>{};
  final initialText = <String, String>{};
  bool completed = false;
  String? error;
  @override
  void initState() {
    super.initState();
    completed = widget.existing?['completed'] == true;
    for (final key in [
      'reps',
      'loadGrams',
      'durationMs',
      'distanceMm',
      'rounds',
      'calories',
    ]) {
      final value = widget.existing?[key];
      fields[key] = TextEditingController(
        text: value == null
            ? ''
            : inputNumber(
                key == 'loadGrams'
                    ? displayLoad(number(value), widget.unit)
                    : ['durationMs', 'distanceMm'].contains(key)
                    ? number(value) / 1000
                    : number(value),
              ),
      );
      initialText[key] = fields[key]!.text;
    }
  }

  @override
  void dispose() {
    for (final field in fields.values) {
      field.dispose();
    }
    super.dispose();
  }

  void submit() {
    try {
      final log = <String, dynamic>{
        'id': widget.existing?['id'] ?? newId(),
        'exerciseId': widget.exercise['id'],
        'sectionId': widget.section['id'],
        'completed': completed,
      };
      for (final entry in fields.entries) {
        final text = entry.value.text.trim();
        if (widget.existing != null && text == initialText[entry.key]) {
          log[entry.key] = widget.existing![entry.key];
        } else if (text.isEmpty) {
          log[entry.key] = null;
        } else {
          final value = double.tryParse(text.replaceAll(',', '.'));
          require(
            value != null && value.isFinite && value >= 0,
            tr(
              context,
              'Use valid non-negative numbers.',
              'Introduce números válidos no negativos.',
            ),
          );
          final parsed = value!;
          if (entry.key == 'loadGrams') {
            log[entry.key] = storedLoad(parsed, widget.unit);
          } else if (['durationMs', 'distanceMm'].contains(entry.key)) {
            log[entry.key] = (parsed * 1000).round();
          } else {
            require(
              parsed % 1 == 0,
              tr(context, 'Use whole counts.', 'Usa cantidades enteras.'),
            );
            log[entry.key] = parsed.toInt();
          }
        }
      }
      validateLog(log);
      Navigator.pop(context, log);
    } catch (e) {
      setState(
        () => error = e.toString().replaceFirst('FormatException: ', ''),
      );
    }
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
    title: Text(widget.exercise['name'] as String),
    content: SizedBox(
      width: 380,
      child: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(
              tr(
                context,
                'Enter actual results only. Empty means unknown, not zero.',
                'Introduce solo resultados reales. Vacío significa desconocido, no cero.',
              ),
            ),
            const SizedBox(height: 16),
            for (final entry in fields.entries)
              Padding(
                padding: const EdgeInsets.only(bottom: 12),
                child: TextField(
                  controller: entry.value,
                  keyboardType: TextInputType.numberWithOptions(
                    decimal: ![
                      'reps',
                      'rounds',
                      'calories',
                    ].contains(entry.key),
                  ),
                  decoration: InputDecoration(
                    labelText: switch (entry.key) {
                      'reps' => tr(context, 'Actual reps', 'Reps reales'),
                      'loadGrams' =>
                        '${tr(context, 'Actual load', 'Carga real')} (${widget.unit})',
                      'durationMs' => tr(
                        context,
                        'Actual duration (s)',
                        'Duración real (s)',
                      ),
                      'distanceMm' => tr(
                        context,
                        'Actual distance (m)',
                        'Distancia real (m)',
                      ),
                      'calories' => tr(
                        context,
                        'Actual calories (kcal)',
                        'Calorías reales (kcal)',
                      ),
                      _ => tr(context, 'Actual rounds', 'Rondas reales'),
                    },
                  ),
                ),
              ),
            CheckboxListTile(
              value: completed,
              contentPadding: EdgeInsets.zero,
              controlAffinity: ListTileControlAffinity.leading,
              title: Text(
                tr(
                  context,
                  'I completed this effort successfully',
                  'Completé este esfuerzo correctamente',
                ),
              ),
              onChanged: (v) => setState(() => completed = v == true),
            ),
            if (error != null)
              Text(
                error!,
                style: TextStyle(color: Theme.of(context).colorScheme.error),
              ),
          ],
        ),
      ),
    ),
    actions: [
      TextButton(
        onPressed: () => Navigator.pop(context),
        child: Text(tr(context, 'Cancel', 'Cancelar')),
      ),
      FilledButton(
        onPressed: submit,
        child: Text(
          completed
              ? tr(
                  context,
                  'Save completed record',
                  'Guardar registro completado',
                )
              : tr(
                  context,
                  'Save incomplete record',
                  'Guardar registro incompleto',
                ),
        ),
      ),
    ],
  );
}

class HistoryScreen extends ConsumerWidget {
  const HistoryScreen({super.key});
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final state = ref.watch(appProvider);
    if (state.data == null) return const SizedBox.shrink();
    final sessions = records(state.data!, 'sessions')
      ..sort(
        (a, b) =>
            (b['startedAt'] as String).compareTo(a['startedAt'] as String),
      );
    return PageBody(
      children: [
        PageHeading(
          tr(context, 'Your work, remembered.', 'Tu esfuerzo, recordado.'),
          tr(
            context,
            'Real results. Immutable workout snapshots. Honest totals.',
            'Resultados reales. Copias inmutables. Totales honestos.',
          ),
        ),
        if (sessions.isEmpty)
          EmptyState(
            tr(
              context,
              'No sessions yet. Your first effort starts in the library.',
              'Aún no hay sesiones. Tu primer esfuerzo empieza en la biblioteca.',
            ),
          ),
        for (final session in sessions)
          Card(
            child: ListTile(
              contentPadding: const EdgeInsets.symmetric(
                horizontal: 16,
                vertical: 12,
              ),
              leading: Icon(
                session['status'] == 'finished'
                    ? Icons.check_circle_outline
                    : session['status'] == 'abandoned'
                    ? Icons.stop_circle_outlined
                    : Icons.timelapse,
              ),
              title: Text(
                (session['snapshot'] as Json)['name'] as String,
                style: const TextStyle(fontWeight: FontWeight.w700),
              ),
              subtitle: Text(
                '${DateTime.parse(session['startedAt'] as String).toLocal().toString().substring(0, 16)}\n'
                '${statusLabel(context, session['status'] as String)} • '
                '${sessionTotals(session)['completed']} ${tr(context, 'completed records', 'registros completados')} • '
                '${clock(elapsed(session))}',
              ),
              isThreeLine: true,
              trailing: const Icon(Icons.chevron_right),
              onTap: () => context.go('/session/${session['id']}'),
            ),
          ),
      ],
    );
  }
}
