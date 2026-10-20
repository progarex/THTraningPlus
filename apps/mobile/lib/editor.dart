import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'app.dart';
import 'controller.dart';
import 'formats.dart';
import 'model.dart';

class EditorScreen extends ConsumerStatefulWidget {
  const EditorScreen({super.key, required this.id});
  final String id;
  @override
  ConsumerState<EditorScreen> createState() => _EditorScreenState();
}

class _EditorScreenState extends ConsumerState<EditorScreen> {
  Json? draft;
  String unit = 'kg';
  String? saveError;
  int revision = 0;
  int savedRevision = -1;
  bool saving = false;
  bool committing = false;
  bool blocked = false;
  int formatReset = 0;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (draft != null || blocked) return;
    final state = ref.read(appProvider);
    if (state.data == null) return;
    unit = state.preferences['unit'] as String;
    final saved =
        byId(records(state.data!, 'drafts'), widget.id) ??
        byId(records(state.data!, 'workouts'), widget.id);
    if (saved?['source'] == true) {
      blocked = true;
      return;
    }
    draft = saved == null
        ? {
            'id': widget.id == 'new' ? newId() : widget.id,
            'name': '',
            'notes': '',
            'source': false,
            'archived': false,
            'scoring': 'none',
            'version': 1,
            'sections': <Json>[],
          }
        : copyJson(saved);
    // Persist even an empty new draft so leaving the builder is recoverable.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) unawaited(_autosave());
    });
  }

  Future<void> _autosave() async {
    if (draft == null || committing) return;
    final version = revision;
    final snapshot = copyJson(draft!);
    final controller = ref.read(appProvider.notifier);
    if (mounted)
      setState(() {
        saving = true;
        saveError = null;
      });
    try {
      await controller.saveDraft(snapshot);
      if (mounted && version == revision) {
        setState(() {
          savedRevision = version;
          saving = false;
        });
      }
    } catch (e) {
      if (mounted)
        setState(() {
          saveError = '$e';
          saving = false;
        });
    }
  }

  void update(void Function() change) {
    if (committing) return;
    setState(() {
      change();
      revision++;
    });
    // Every edit is queued; a route change does not cancel the database write.
    unawaited(_autosave());
  }

  Future<void> addMovement(Json section) async {
    final data = ref.read(appProvider).data!;
    final selected = await showModalBottomSheet<Json>(
      context: context,
      isScrollControlled: true,
      builder: (context) => MovementPicker(
        movements: records(
          data,
          'movements',
        ).where((m) => m['archived'] != true).toList(),
      ),
    );
    if (selected == null || !mounted) return;
    update(
      () => (section['exercises'] as List).add({
        'id': newId(),
        'movementId': selected['id'],
        'name': selected['name'],
        'movement': toDomainMovement(selected).toJson(),
        'reps': 10,
        'loadGrams': null,
      }),
    );
  }

  Future<void> save() async {
    if (committing || draft == null) return;
    setState(() => committing = true);
    try {
      await ref.read(appProvider.notifier).saveWorkout(draft!);
      if (mounted) context.go('/workout/${draft!['id']}');
    } catch (e) {
      if (mounted) {
        setState(() => committing = false);
        showError(context, e);
      }
    }
  }

  void move(List values, int from, int to) {
    if (to < 0 || to >= values.length) return;
    update(() {
      final item = values.removeAt(from);
      values.insert(to, item);
    });
  }

  @override
  Widget build(BuildContext context) {
    if (blocked) {
      return EmptyState(
        tr(
          context,
          'Original samples are read-only. Duplicate one first.',
          'Los ejemplos originales son de solo lectura. Duplica uno primero.',
        ),
      );
    }
    if (draft == null) return const Center(child: CircularProgressIndicator());
    final sections = draft!['sections'] as List;
    return PageBody(
      children: [
        PageHeading(
          tr(context, 'Build your next session', 'Crea tu próxima sesión'),
          tr(
            context,
            'Ordered sections. Clear targets. Your own rhythm.',
            'Secciones ordenadas. Objetivos claros. Tu propio ritmo.',
          ),
        ),
        Row(
          children: [
            Icon(
              saveError != null
                  ? Icons.error_outline
                  : saving
                  ? Icons.sync
                  : Icons.cloud_done_outlined,
              size: 18,
              color: saveError != null
                  ? Theme.of(context).colorScheme.error
                  : Theme.of(context).colorScheme.secondary,
            ),
            const SizedBox(width: 8),
            Expanded(
              child: Text(
                saveError ??
                    (saving || savedRevision != revision
                        ? tr(
                            context,
                            'Saving draft locally…',
                            'Guardando borrador local…',
                          )
                        : tr(
                            context,
                            'Draft saved on this device',
                            'Borrador guardado en este dispositivo',
                          )),
                style: Theme.of(context).textTheme.bodySmall,
              ),
            ),
            if (saveError != null)
              TextButton(
                onPressed: _autosave,
                child: Text(tr(context, 'Retry', 'Reintentar')),
              ),
          ],
        ),
        const SizedBox(height: 16),
        TextFormField(
          initialValue: draft!['name'] as String,
          maxLength: 200,
          enabled: !committing,
          decoration: InputDecoration(
            labelText: tr(context, 'Workout name', 'Nombre del entrenamiento'),
          ),
          onChanged: (value) => update(() => draft!['name'] = value),
        ),
        const SizedBox(height: 12),
        TextFormField(
          initialValue: draft!['notes'] as String,
          maxLength: 10000,
          minLines: 2,
          maxLines: 5,
          enabled: !committing,
          decoration: InputDecoration(
            labelText: tr(
              context,
              'Notes / instructions',
              'Notas / instrucciones',
            ),
          ),
          onChanged: (value) => update(() => draft!['notes'] = value),
        ),
        const SizedBox(height: 12),
        DropdownButtonFormField<String>(
          initialValue: draft!['scoring'] as String? ?? 'none',
          decoration: InputDecoration(
            labelText: tr(
              context,
              'Workout scoring',
              'Puntuación del entrenamiento',
            ),
          ),
          items: scoringNames
              .map((s) => DropdownMenuItem(value: s, child: Text(s)))
              .toList(),
          onChanged: committing
              ? null
              : (v) => update(() => draft!['scoring'] = v),
        ),
        const SizedBox(height: 16),
        for (var i = 0; i < sections.length; i++) sectionCard(sections, i),
        if (sections.isEmpty)
          EmptyState(
            tr(
              context,
              'Add your first section, then choose movements.',
              'Añade tu primera sección y elige ejercicios.',
            ),
          ),
        OutlinedButton.icon(
          icon: const Icon(Icons.add),
          onPressed: committing || sections.length >= 100
              ? null
              : () => update(
                  () => sections.add({
                    'id': newId(),
                    'name':
                        '${tr(context, 'Section', 'Sección')} ${sections.length + 1}',
                    'notes': '',
                    'format': formatNames.first,
                    'rounds': 3,
                    'durationMs': 600000,
                    'restMs': 30000,
                    'exercises': <Json>[],
                  }),
                ),
          label: Text(tr(context, 'Add section', 'Añadir sección')),
        ),
        const SizedBox(height: 20),
        FilledButton.icon(
          onPressed: committing ? null : save,
          icon: const Icon(Icons.check),
          label: Text(tr(context, 'Save workout', 'Guardar entrenamiento')),
        ),
        const SizedBox(height: 8),
        TextButton(
          onPressed: committing
              ? null
              : () => perform(context, () async {
                  if (await confirm(
                    context,
                    tr(context, 'Discard draft?', '¿Descartar borrador?'),
                    tr(
                      context,
                      'The saved workout, if any, will not change.',
                      'El entrenamiento guardado no cambiará.',
                    ),
                  )) {
                    setState(() => committing = true);
                    try {
                      await ref
                          .read(appProvider.notifier)
                          .discardDraft(draft!['id'] as String);
                      if (context.mounted) context.go('/library');
                    } catch (_) {
                      if (mounted) setState(() => committing = false);
                      rethrow;
                    }
                  }
                }),
          child: Text(tr(context, 'Discard draft', 'Descartar borrador')),
        ),
      ],
    );
  }

  Widget sectionCard(List sections, int index) {
    final section = sections[index] as Json;
    final exercises = section['exercises'] as List;
    return Card(
      key: ValueKey(section['id']),
      margin: const EdgeInsets.only(bottom: 16),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                CircleAvatar(radius: 16, child: Text('${index + 1}')),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    tr(context, 'SECTION', 'SECCIÓN'),
                    style: Theme.of(context).textTheme.labelLarge,
                  ),
                ),
                IconButton(
                  tooltip: tr(context, 'Move section up', 'Subir sección'),
                  onPressed: index == 0 || committing
                      ? null
                      : () => move(sections, index, index - 1),
                  icon: const Icon(Icons.arrow_upward, size: 20),
                ),
                IconButton(
                  tooltip: tr(context, 'Move section down', 'Bajar sección'),
                  onPressed: index == sections.length - 1 || committing
                      ? null
                      : () => move(sections, index, index + 1),
                  icon: const Icon(Icons.arrow_downward, size: 20),
                ),
                IconButton(
                  tooltip: tr(context, 'Remove section', 'Eliminar sección'),
                  onPressed: committing
                      ? null
                      : () => update(() => sections.removeAt(index)),
                  icon: const Icon(Icons.close, size: 20),
                ),
              ],
            ),
            const SizedBox(height: 12),
            TextFormField(
              initialValue: section['name'] as String,
              maxLength: 200,
              enabled: !committing,
              decoration: InputDecoration(
                labelText: tr(context, 'Section name', 'Nombre de la sección'),
              ),
              onChanged: (v) => update(() => section['name'] = v),
            ),
            const SizedBox(height: 12),
            DropdownButtonFormField<String>(
              key: ValueKey(
                '${section['id']}-${section['format']}-$formatReset',
              ),
              initialValue: section['format'] as String,
              isExpanded: true,
              decoration: InputDecoration(
                labelText: tr(context, 'Format', 'Formato'),
              ),
              items: formatNames
                  .map(
                    (f) => DropdownMenuItem(
                      value: f,
                      child: Text(
                        formatLabel(
                          f,
                          spanish:
                              Localizations.localeOf(context).languageCode ==
                              'es',
                        ),
                      ),
                    ),
                  )
                  .toList(),
              onChanged: committing
                  ? null
                  : (v) async {
                      if (v == 'notes' && exercises.isNotEmpty) {
                        final okay = await confirm(
                          context,
                          tr(context, 'Switch to notes?', '¿Cambiar a notas?'),
                          tr(
                            context,
                            'Notes sections cannot prescribe workload. Remove this section’s movements?',
                            'Las secciones de notas no prescriben trabajo. ¿Eliminar los ejercicios de esta sección?',
                          ),
                        );
                        if (!mounted) return;
                        if (!okay) {
                          setState(() => formatReset++);
                          return;
                        }
                      }
                      update(() {
                        section['format'] = v!;
                        section.remove('canonicalTiming');
                        if (v == 'notes') exercises.clear();
                      });
                    },
            ),
            const SizedBox(height: 8),
            Text(
              formatHelp(
                section['format'] as String,
                spanish: Localizations.localeOf(context).languageCode == 'es',
              ),
              style: Theme.of(context).textTheme.bodySmall,
            ),
            const SizedBox(height: 12),
            TextFormField(
              initialValue: section['notes'] as String? ?? '',
              maxLength: 10000,
              enabled: !committing,
              decoration: InputDecoration(
                labelText: tr(
                  context,
                  'Section instructions',
                  'Instrucciones de la sección',
                ),
              ),
              onChanged: (v) => update(() => section['notes'] = v),
            ),
            const SizedBox(height: 16),
            Row(
              children: [
                Expanded(
                  child: numeric(
                    section,
                    'rounds',
                    tr(context, 'Rounds', 'Rondas'),
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: numeric(
                    section,
                    'durationMs',
                    tr(context, 'Work / cap (s)', 'Trabajo / límite (s)'),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 12),
            numeric(
              section,
              'restMs',
              tr(
                context,
                'Rest / interval recovery (s)',
                'Descanso / recuperación (s)',
              ),
            ),
            const SizedBox(height: 16),
            for (var j = 0; j < exercises.length; j++)
              exerciseRow(exercises, j),
            if (section['format'] != 'notes')
              OutlinedButton.icon(
                icon: const Icon(Icons.add),
                onPressed: committing || exercises.length >= 200
                    ? null
                    : () => addMovement(section),
                label: Text(tr(context, 'Add movement', 'Añadir ejercicio')),
              ),
          ],
        ),
      ),
    );
  }

  Widget numeric(Json value, String key, String label) => TextFormField(
    key: ValueKey('${value['id']}-$key'),
    initialValue: value[key] == null
        ? ''
        : inputNumber(
            number(value[key]) /
                (['durationMs', 'restMs'].contains(key) ? 1000 : 1),
          ),
    enabled: !committing,
    keyboardType: TextInputType.numberWithOptions(decimal: key != 'rounds'),
    decoration: InputDecoration(labelText: label),
    onChanged: (v) => update(() {
      value[key] = parseQuantityInput(
        v,
        scale: ['durationMs', 'restMs'].contains(key) ? 1000 : 1,
      );
      final timing = value['canonicalTiming'] as Json?;
      if (timing != null) {
        if (key == 'rounds') {
          timing['rounds'] = value[key];
        } else if (key == 'restMs') {
          timing['restMs'] = value[key];
        } else if (key == 'durationMs') {
          final field =
              ['emom', 'intervals', 'tabata'].contains(value['format'])
              ? 'workMs'
              : ['forTime', 'chipper'].contains(value['format'])
              ? 'timeCapMs'
              : 'durationMs';
          timing[field] = value[key];
        }
      }
    }),
  );

  Widget optionalNumeric(
    Json value,
    String key,
    String label, {
    bool whole = false,
  }) => TextFormField(
    key: ValueKey('${value['id']}-$key'),
    initialValue: value[key] == null
        ? ''
        : inputNumber(
            number(value[key]) /
                (['durationMs', 'distanceMm'].contains(key) ? 1000 : 1),
          ),
    enabled: !committing,
    keyboardType: TextInputType.numberWithOptions(decimal: !whole),
    decoration: InputDecoration(labelText: label),
    onChanged: (v) => update(
      () => value[key] = parseQuantityInput(
        v,
        scale: ['durationMs', 'distanceMm'].contains(key) ? 1000 : 1,
      ),
    ),
  );

  Widget exerciseRow(List exercises, int index) {
    final exercise = exercises[index] as Json;
    return Padding(
      key: ValueKey(exercise['id']),
      padding: const EdgeInsets.only(bottom: 16),
      child: Column(
        children: [
          Row(
            children: [
              Expanded(
                child: Text(
                  '${index + 1}. ${exercise['name']}',
                  style: const TextStyle(fontWeight: FontWeight.w700),
                ),
              ),
              IconButton(
                tooltip: tr(context, 'Move movement up', 'Subir ejercicio'),
                onPressed: index == 0 || committing
                    ? null
                    : () => move(exercises, index, index - 1),
                icon: const Icon(Icons.arrow_upward, size: 18),
              ),
              IconButton(
                tooltip: tr(context, 'Move movement down', 'Bajar ejercicio'),
                onPressed: index == exercises.length - 1 || committing
                    ? null
                    : () => move(exercises, index, index + 1),
                icon: const Icon(Icons.arrow_downward, size: 18),
              ),
              IconButton(
                tooltip: tr(context, 'Remove movement', 'Eliminar ejercicio'),
                onPressed: committing
                    ? null
                    : () => update(() => exercises.removeAt(index)),
                icon: const Icon(Icons.close, size: 18),
              ),
            ],
          ),
          Row(
            children: [
              Expanded(
                child: optionalNumeric(
                  exercise,
                  'reps',
                  tr(context, 'Target reps', 'Reps objetivo'),
                  whole: true,
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: TextFormField(
                  initialValue: exercise['loadGrams'] == null
                      ? ''
                      : inputNumber(
                          displayLoad(number(exercise['loadGrams']), unit),
                        ),
                  enabled: !committing,
                  keyboardType: const TextInputType.numberWithOptions(
                    decimal: true,
                  ),
                  decoration: InputDecoration(
                    labelText:
                        '${tr(context, 'Target load', 'Carga objetivo')} ($unit)',
                  ),
                  onChanged: (v) => update(
                    () => exercise['loadGrams'] = parseLoadInput(v, unit),
                  ),
                ),
              ),
            ],
          ),
          ExpansionTile(
            tilePadding: EdgeInsets.zero,
            title: Text(
              tr(
                context,
                'Duration, distance & calorie targets',
                'Objetivos de duración, distancia y calorías',
              ),
              style: Theme.of(context).textTheme.bodySmall,
            ),
            childrenPadding: const EdgeInsets.only(bottom: 12),
            children: [
              optionalNumeric(
                exercise,
                'durationMs',
                tr(context, 'Target duration (s)', 'Duración objetivo (s)'),
              ),
              const SizedBox(height: 10),
              optionalNumeric(
                exercise,
                'distanceMm',
                tr(context, 'Target distance (m)', 'Distancia objetivo (m)'),
              ),
              const SizedBox(height: 10),
              optionalNumeric(
                exercise,
                'calories',
                tr(
                  context,
                  'Target calories (kcal)',
                  'Calorías objetivo (kcal)',
                ),
                whole: true,
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class MovementPicker extends StatefulWidget {
  const MovementPicker({super.key, required this.movements});
  final List<Json> movements;
  @override
  State<MovementPicker> createState() => _MovementPickerState();
}

class _MovementPickerState extends State<MovementPicker> {
  String query = '';
  @override
  Widget build(BuildContext context) => SafeArea(
    child: Padding(
      padding: EdgeInsets.fromLTRB(
        20,
        20,
        20,
        MediaQuery.viewInsetsOf(context).bottom,
      ),
      child: SizedBox(
        height: MediaQuery.sizeOf(context).height * .6,
        child: Column(
          children: [
            Text(
              tr(context, 'Choose a movement', 'Elige un ejercicio'),
              style: Theme.of(context).textTheme.titleLarge,
            ),
            const SizedBox(height: 16),
            TextField(
              autofocus: true,
              decoration: InputDecoration(
                prefixIcon: const Icon(Icons.search),
                labelText: tr(context, 'Search', 'Buscar'),
              ),
              onChanged: (v) => setState(() => query = v),
            ),
            const SizedBox(height: 12),
            Expanded(
              child: ListView(
                children: [
                  for (final movement in widget.movements.where(
                    (m) => (m['name'] as String).toLowerCase().contains(
                      query.toLowerCase(),
                    ),
                  ))
                    ListTile(
                      title: Text(movement['name'] as String),
                      leading: const Icon(Icons.add_circle_outline),
                      onTap: () => Navigator.pop(context, movement),
                    ),
                ],
              ),
            ),
          ],
        ),
      ),
    ),
  );
}
