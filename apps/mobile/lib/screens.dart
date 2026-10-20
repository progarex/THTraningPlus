import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'app.dart';
import 'controller.dart';
import 'formats.dart';
import 'model.dart';
import 'platform_files.dart';

class DashboardScreen extends ConsumerWidget {
  const DashboardScreen({super.key});
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final state = ref.watch(appProvider);
    if (state.data == null) return const SizedBox.shrink();
    final data = state.data!;
    final sessions = records(
      data,
      'sessions',
    ).where((s) => s['status'] == 'finished').toList();
    final workouts = records(
      data,
      'workouts',
    ).where((w) => w['archived'] != true).toList();
    final drafts = records(data, 'drafts');
    return PageBody(
      children: [
        PageHeading(
          tr(context, 'Make room for progress.', 'Haz espacio para progresar.'),
          tr(
            context,
            'Your training. Your pace. Everything on this device.',
            'Tu entrenamiento. Tu ritmo. Todo en este dispositivo.',
          ),
        ),
        Container(
          padding: const EdgeInsets.all(24),
          decoration: BoxDecoration(
            gradient: const LinearGradient(
              colors: [Color(0xff5148c9), Color(0xff30315f)],
            ),
            borderRadius: BorderRadius.circular(24),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Icon(Icons.bolt, size: 34, color: Color(0xff83efc4)),
              const SizedBox(height: 16),
              Text(
                tr(
                  context,
                  'A little stronger, every day.',
                  'Un poco más fuerte, cada día.',
                ),
                style: const TextStyle(
                  fontSize: 26,
                  fontWeight: FontWeight.w800,
                  color: Colors.white,
                ),
              ),
              const SizedBox(height: 12),
              Text(
                tr(
                  context,
                  'Start with an original sample, or build a session that fits you.',
                  'Empieza con un ejemplo original o crea una sesión a tu medida.',
                ),
                style: const TextStyle(color: Colors.white70),
              ),
              const SizedBox(height: 20),
              FilledButton.icon(
                style: FilledButton.styleFrom(
                  backgroundColor: const Color(0xff83efc4),
                  foregroundColor: const Color(0xff12251f),
                ),
                onPressed: () => context.go('/library'),
                icon: const Icon(Icons.arrow_forward),
                label: Text(
                  tr(context, 'Find a workout', 'Buscar entrenamiento'),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 20),
        Row(
          children: [
            Expanded(
              child: _stat(
                context,
                '${sessions.length}',
                tr(context, 'Sessions finished', 'Sesiones finalizadas'),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: _stat(
                context,
                '${sessions.fold<int>(0, (sum, s) => sum + (sessionTotals(s)['completed'] as int))}',
                tr(context, 'Completed records', 'Registros completados'),
              ),
            ),
          ],
        ),
        const SizedBox(height: 24),
        if (drafts.isNotEmpty) ...[
          Text(
            tr(context, 'PICK UP YOUR DRAFT', 'CONTINÚA TU BORRADOR'),
            style: Theme.of(context).textTheme.labelLarge,
          ),
          for (final draft in drafts)
            Card(
              child: ListTile(
                leading: const Icon(Icons.edit_note),
                title: Text(
                  (draft['name'] as String).isEmpty
                      ? tr(context, 'Untitled workout', 'Sin título')
                      : draft['name'] as String,
                ),
                subtitle: Text(
                  tr(
                    context,
                    'Saved on this device',
                    'Guardado en este dispositivo',
                  ),
                ),
                trailing: const Icon(Icons.arrow_forward),
                onTap: () => context.go('/editor/${draft['id']}'),
              ),
            ),
          const SizedBox(height: 20),
        ],
        Text(
          tr(context, 'READY WHEN YOU ARE', 'LISTO CUANDO TÚ LO ESTÉS'),
          style: Theme.of(context).textTheme.labelLarge,
        ),
        const SizedBox(height: 8),
        for (final workout in workouts.take(3)) WorkoutTile(workout: workout),
        const SizedBox(height: 12),
        Text(
          tr(
            context,
            'Starter collection: 1 original workout and 6 movements. This is not the complete 100/141 collection. No account, cloud sync, or backend connection.',
            'Colección inicial: 1 entrenamiento original y 6 ejercicios. No es la colección completa 100/141. Sin cuenta, sincronización ni conexión al servidor.',
          ),
          style: Theme.of(context).textTheme.bodySmall,
        ),
      ],
    );
  }

  Widget _stat(BuildContext context, String number, String label) => Card(
    child: Padding(
      padding: const EdgeInsets.all(20),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            number,
            style: Theme.of(context).textTheme.headlineMedium?.copyWith(
              color: Theme.of(context).colorScheme.secondary,
              fontWeight: FontWeight.w800,
            ),
          ),
          const SizedBox(height: 4),
          Text(label),
        ],
      ),
    ),
  );
}

class WorkoutTile extends StatelessWidget {
  const WorkoutTile({super.key, required this.workout});
  final Json workout;
  @override
  Widget build(BuildContext context) => Card(
    child: ListTile(
      contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
      leading: CircleAvatar(
        backgroundColor: Theme.of(context).colorScheme.primaryContainer,
        child: Icon(
          workout['source'] == true ? Icons.auto_awesome : Icons.fitness_center,
        ),
      ),
      title: Text(
        workout['name'] as String,
        style: const TextStyle(fontWeight: FontWeight.w700),
      ),
      subtitle: Text(
        '${(workout['sections'] as List).length} '
        '${tr(context, 'sections', 'secciones')} • '
        '${workout['source'] == true ? tr(context, 'Original sample', 'Ejemplo original') : tr(context, 'Your workout', 'Tu entrenamiento')}'
        '${workout['archived'] == true ? ' • ${tr(context, 'Archived', 'Archivado')}' : ''}',
      ),
      trailing: const Icon(Icons.chevron_right),
      onTap: () => context.go('/workout/${workout['id']}'),
    ),
  );
}

class LibraryScreen extends ConsumerStatefulWidget {
  const LibraryScreen({super.key});
  @override
  ConsumerState<LibraryScreen> createState() => _LibraryScreenState();
}

class _LibraryScreenState extends ConsumerState<LibraryScreen> {
  String query = '';
  bool archived = false;
  @override
  Widget build(BuildContext context) {
    final data = ref.watch(appProvider).data;
    if (data == null) return const SizedBox.shrink();
    final workouts = records(data, 'workouts')
        .where(
          (w) =>
              (archived || w['archived'] != true) &&
              ('${w['name']} ${w['notes']} ${records(w, 'sections').map((s) => records(s, 'exercises').map((e) => e['name']).join(' ')).join(' ')}')
                  .toLowerCase()
                  .contains(query.toLowerCase()),
        )
        .toList();
    return PageBody(
      children: [
        PageHeading(
          tr(context, 'Your training library', 'Tu biblioteca'),
          tr(
            context,
            'Built for real life. Saved for your next session.',
            'Hecha para la vida real. Lista para tu próxima sesión.',
          ),
          action: IconButton.filled(
            tooltip: tr(context, 'Create workout', 'Crear entrenamiento'),
            onPressed: () => context.go('/editor/new'),
            icon: const Icon(Icons.add),
          ),
        ),
        TextField(
          decoration: InputDecoration(
            prefixIcon: const Icon(Icons.search),
            labelText: tr(
              context,
              'Search workouts or movements',
              'Buscar entrenamientos o ejercicios',
            ),
          ),
          onChanged: (value) => setState(() => query = value),
        ),
        const SizedBox(height: 12),
        FilterChip(
          label: Text(tr(context, 'Include archived', 'Incluir archivados')),
          selected: archived,
          onSelected: (v) => setState(() => archived = v),
        ),
        const SizedBox(height: 12),
        if (workouts.isEmpty)
          EmptyState(
            tr(
              context,
              'No matches. Build something that fits you.',
              'Sin resultados. Crea algo a tu medida.',
            ),
          ),
        for (final workout in workouts) WorkoutTile(workout: workout),
        const SizedBox(height: 16),
        Text(
          tr(
            context,
            '1 original starter workout • not the full published library.',
            '1 entrenamiento original inicial • no es la biblioteca completa.',
          ),
          style: Theme.of(context).textTheme.bodySmall,
        ),
      ],
    );
  }
}

class WorkoutScreen extends ConsumerWidget {
  const WorkoutScreen({super.key, required this.id});
  final String id;
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final state = ref.watch(appProvider);
    if (state.data == null) return const SizedBox.shrink();
    final workout = byId(records(state.data!, 'workouts'), id);
    if (workout == null)
      return EmptyState(
        tr(context, 'Workout not found.', 'Entrenamiento no encontrado.'),
      );
    final source = workout['source'] == true;
    final unit = state.preferences['unit'] as String;
    final controller = ref.read(appProvider.notifier);
    return PageBody(
      children: [
        PageHeading(
          workout['name'] as String,
          source
              ? tr(
                  context,
                  'Read-only original sample. Duplicate to customize.',
                  'Ejemplo original de solo lectura. Duplica para personalizar.',
                )
              : tr(
                  context,
                  'Your reusable training plan.',
                  'Tu plan de entrenamiento reutilizable.',
                ),
        ),
        if (workout['sourceWorkoutId'] != null) ...[
          Text(
            '${tr(context, 'Copied from', 'Copiado de')}: '
            '${workout['sourceWorkoutTitle']} • '
            '${tr(context, 'source version', 'versión de origen')} '
            '${workout['sourceWorkoutVersion']}',
            style: Theme.of(context).textTheme.bodySmall,
          ),
          const SizedBox(height: 12),
        ],
        if ((workout['notes'] as String).isNotEmpty) ...[
          Text(workout['notes'] as String),
          const SizedBox(height: 20),
        ],
        if (workout['archived'] != true)
          FilledButton.icon(
            icon: const Icon(Icons.play_arrow),
            onPressed: () => perform(context, () async {
              if (state.active != null) {
                context.go('/session/${state.active!['id']}');
                return;
              }
              final sessionId = await controller.start(id);
              if (context.mounted) context.go('/session/$sessionId');
            }),
            label: Text(
              state.active == null
                  ? tr(context, 'Start session', 'Iniciar sesión')
                  : tr(
                      context,
                      'Return to active session',
                      'Volver a la sesión activa',
                    ),
            ),
          ),
        const SizedBox(height: 12),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            OutlinedButton.icon(
              icon: const Icon(Icons.copy),
              label: Text(tr(context, 'Duplicate', 'Duplicar')),
              onPressed: () => perform(context, () async {
                final newId = await controller.duplicateWorkout(id);
                if (context.mounted) context.go('/editor/$newId');
              }),
            ),
            if (!source) ...[
              OutlinedButton.icon(
                icon: const Icon(Icons.edit_outlined),
                label: Text(tr(context, 'Edit', 'Editar')),
                onPressed: () => context.go('/editor/$id'),
              ),
              OutlinedButton.icon(
                icon: const Icon(Icons.archive_outlined),
                label: Text(
                  workout['archived'] == true
                      ? tr(context, 'Restore', 'Restaurar')
                      : tr(context, 'Archive', 'Archivar'),
                ),
                onPressed: () =>
                    perform(context, () => controller.archiveWorkout(id)),
              ),
              TextButton.icon(
                icon: const Icon(Icons.delete_outline),
                label: Text(tr(context, 'Delete', 'Eliminar')),
                onPressed: () => perform(context, () async {
                  if (await confirm(
                    context,
                    tr(context, 'Delete workout?', '¿Eliminar entrenamiento?'),
                    tr(
                      context,
                      'History snapshots will be kept. This cannot be undone.',
                      'Se conservan las sesiones anteriores. No se puede deshacer.',
                    ),
                  )) {
                    await controller.deleteWorkout(id);
                    if (context.mounted) context.go('/library');
                  }
                }),
              ),
            ],
          ],
        ),
        const SizedBox(height: 20),
        for (final section in records(workout, 'sections'))
          Card(
            child: Padding(
              padding: const EdgeInsets.all(20),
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
                    '${section['durationMs'] == null ? '?' : clock((section['durationMs'] as int) ~/ 1000)} • '
                    '${tr(context, 'rest', 'descanso')} ${millisecondsLabel(section['restMs'] as int?)}s',
                    style: TextStyle(
                      color: Theme.of(context).colorScheme.secondary,
                    ),
                  ),
                  const Divider(height: 28),
                  for (final exercise in records(section, 'exercises'))
                    Padding(
                      padding: const EdgeInsets.only(bottom: 12),
                      child: Text(
                        '${exercise['name']}\n${targetSummary(exercise, unit)}',
                      ),
                    ),
                ],
              ),
            ),
          ),
      ],
    );
  }
}

Future<String?> movementNameDialog(
  BuildContext context, [
  String? initial,
]) async {
  final text = TextEditingController(text: initial);
  try {
    return await showDialog<String>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(tr(context, 'Custom movement', 'Ejercicio personalizado')),
        content: TextField(
          controller: text,
          autofocus: true,
          maxLength: 200,
          decoration: InputDecoration(
            labelText: tr(context, 'Movement name', 'Nombre del ejercicio'),
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: Text(tr(context, 'Cancel', 'Cancelar')),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, text.text),
            child: Text(tr(context, 'Save', 'Guardar')),
          ),
        ],
      ),
    );
  } finally {
    // Dialog reverse animation may still be using its controller.
    await Future<void>.delayed(const Duration(milliseconds: 300));
    text.dispose();
  }
}

class MovementsScreen extends ConsumerStatefulWidget {
  const MovementsScreen({super.key});
  @override
  ConsumerState<MovementsScreen> createState() => _MovementsScreenState();
}

class _MovementsScreenState extends ConsumerState<MovementsScreen> {
  String query = '';
  bool archived = false;
  @override
  Widget build(BuildContext context) {
    final data = ref.watch(appProvider).data;
    if (data == null) return const SizedBox.shrink();
    final movements = records(data, 'movements')
        .where(
          (m) =>
              (archived || m['archived'] != true) &&
              (m['name'] as String).toLowerCase().contains(query.toLowerCase()),
        )
        .toList();
    final controller = ref.read(appProvider.notifier);
    return PageBody(
      children: [
        PageHeading(
          tr(context, 'Movement studio', 'Estudio de ejercicios'),
          tr(
            context,
            'Six original starters. Add your own vocabulary.',
            'Seis ejercicios iniciales originales. Añade los tuyos.',
          ),
          action: IconButton.filled(
            tooltip: tr(context, 'Add custom movement', 'Añadir ejercicio'),
            icon: const Icon(Icons.add),
            onPressed: () => perform(context, () async {
              final name = await movementNameDialog(context);
              if (name != null) await controller.addMovement(name);
            }),
          ),
        ),
        TextField(
          decoration: InputDecoration(
            prefixIcon: const Icon(Icons.search),
            labelText: tr(context, 'Search movements', 'Buscar ejercicios'),
          ),
          onChanged: (value) => setState(() => query = value),
        ),
        const SizedBox(height: 12),
        FilterChip(
          label: Text(tr(context, 'Include archived', 'Incluir archivados')),
          selected: archived,
          onSelected: (v) => setState(() => archived = v),
        ),
        if (movements.isEmpty)
          EmptyState(
            tr(context, 'No movements found.', 'No se encontraron ejercicios.'),
          ),
        for (final movement in movements)
          Card(
            child: ListTile(
              leading: Icon(
                movement['custom'] == true
                    ? Icons.person_outline
                    : Icons.auto_awesome,
              ),
              title: Text(movement['name'] as String),
              subtitle: Text(
                '${movement['custom'] == true ? tr(context, 'Custom', 'Personalizado') : tr(context, 'Original sample', 'Ejemplo original')}'
                '${movement['archived'] == true ? ' • ${tr(context, 'Archived', 'Archivado')}' : ''}',
              ),
              trailing: movement['custom'] != true
                  ? null
                  : PopupMenuButton<String>(
                      onSelected: (action) => perform(context, () async {
                        if (action == 'rename') {
                          final name = await movementNameDialog(
                            context,
                            movement['name'] as String,
                          );
                          if (name != null)
                            await controller.renameMovement(
                              movement['id'] as String,
                              name,
                            );
                        } else {
                          await controller.archiveMovement(
                            movement['id'] as String,
                          );
                        }
                      }),
                      itemBuilder: (_) => [
                        PopupMenuItem(
                          value: 'rename',
                          child: Text(tr(context, 'Rename', 'Renombrar')),
                        ),
                        PopupMenuItem(
                          value: 'archive',
                          child: Text(
                            movement['archived'] == true
                                ? tr(context, 'Restore', 'Restaurar')
                                : tr(context, 'Archive', 'Archivar'),
                          ),
                        ),
                      ],
                    ),
            ),
          ),
      ],
    );
  }
}

class SettingsScreen extends ConsumerStatefulWidget {
  const SettingsScreen({super.key});
  @override
  ConsumerState<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends ConsumerState<SettingsScreen> {
  bool busy = false;
  final files = PlatformFiles();
  Rect get shareOrigin {
    final box = context.findRenderObject() as RenderBox?;
    return box == null
        ? const Rect.fromLTWH(0, 0, 1, 1)
        : box.localToGlobal(Offset.zero) & box.size;
  }

  Future<void> run(Future<void> Function() operation) async {
    if (busy) return;
    setState(() => busy = true);
    await perform(context, operation);
    if (mounted) setState(() => busy = false);
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(appProvider);
    if (state.data == null) return const SizedBox.shrink();
    final p = state.preferences;
    final controller = ref.read(appProvider.notifier);
    Widget select(String key, String label, Map<String, String> options) =>
        Padding(
          padding: const EdgeInsets.only(bottom: 18),
          child: DropdownButtonFormField<String>(
            key: ValueKey('$key-${p[key]}'),
            initialValue: p[key] as String,
            decoration: InputDecoration(labelText: label),
            items: options.entries
                .map(
                  (e) => DropdownMenuItem(value: e.key, child: Text(e.value)),
                )
                .toList(),
            onChanged: (value) {
              if (value != null) {
                unawaitedPreference(context, controller, key, value);
              }
            },
          ),
        );
    return PageBody(
      children: [
        PageHeading(
          tr(context, 'Make it yours', 'Hazlo tuyo'),
          tr(
            context,
            'Local preferences. No account required.',
            'Preferencias locales. No necesitas cuenta.',
          ),
        ),
        Card(
          child: ListTile(
            leading: const Icon(Icons.cloud_off_outlined),
            title: Text(
              tr(
                context,
                'Personal sync disabled',
                'Sincronización personal desactivada',
              ),
            ),
            subtitle: Text(
              tr(
                context,
                'Personal edits stay in SQLite on this device. No upload queue or cloud connection is enabled. Use manual backups to transfer your data.',
                'Los cambios personales permanecen en SQLite en este dispositivo. No hay cola de subida ni conexión a la nube. Usa copias manuales para transferir tus datos.',
              ),
            ),
          ),
        ),
        const SizedBox(height: 18),
        select('unit', tr(context, 'Weight display', 'Unidad de peso'), {
          'kg': 'Kilograms (kg)',
          'lb': 'Pounds (lb)',
        }),
        Text(
          tr(
            context,
            'Stored in kilograms. Switching units never changes your original load.',
            'Se guarda en kilogramos. Cambiar unidades no modifica la carga original.',
          ),
          style: Theme.of(context).textTheme.bodySmall,
        ),
        const SizedBox(height: 20),
        select(
          'variant',
          tr(context, 'Default session variant', 'Variante predeterminada'),
          {'rx': 'RX', 'scaled': tr(context, 'Scaled', 'Adaptado')},
        ),
        select('theme', tr(context, 'Appearance', 'Apariencia'), {
          'system': tr(context, 'Follow device', 'Según dispositivo'),
          'dark': tr(context, 'Dark', 'Oscuro'),
          'light': tr(context, 'Light', 'Claro'),
        }),
        select('locale', tr(context, 'Language', 'Idioma'), {
          'en': 'English',
          'es': 'Español',
        }),
        const Divider(height: 32),
        Text(
          tr(context, 'YOUR DATA, IN YOUR HANDS', 'TUS DATOS, EN TUS MANOS'),
          style: Theme.of(context).textTheme.titleMedium,
        ),
        const SizedBox(height: 12),
        Text(
          tr(
            context,
            'Backups include workouts, custom movements, drafts, preferences and session snapshots. They are not encrypted. Keep them somewhere private. Import replaces all local data atomically; it does not merge.',
            'Las copias incluyen entrenamientos, ejercicios, borradores, preferencias y sesiones. No están cifradas. Guárdalas en un lugar privado. Importar reemplaza todos los datos locales; no los combina.',
          ),
        ),
        const SizedBox(height: 16),
        FilledButton.icon(
          icon: const Icon(Icons.ios_share),
          label: Text(tr(context, 'Export JSON backup', 'Exportar copia JSON')),
          onPressed: busy
              ? null
              : () => run(() async {
                  await controller.checkpoint();
                  if (!mounted) return;
                  await files.shareBackup(
                    controller.exportBackup(),
                    shareOrigin,
                  );
                }),
        ),
        const SizedBox(height: 8),
        OutlinedButton.icon(
          icon: const Icon(Icons.file_open_outlined),
          label: Text(tr(context, 'Import JSON backup', 'Importar copia JSON')),
          onPressed: busy
              ? null
              : () => run(() async {
                  final text = await files.pickBackup();
                  if (text == null || !mounted) return;
                  final data = controller.parseBackup(text);
                  final okay = await confirm(
                    context,
                    tr(
                      context,
                      'Replace all local data?',
                      '¿Reemplazar todos los datos?',
                    ),
                    '${tr(context, 'Validated backup', 'Copia validada')}:\n'
                    '${records(data, 'workouts').length} ${tr(context, 'workouts', 'entrenamientos')}\n'
                    '${records(data, 'sessions').length} ${tr(context, 'sessions', 'sesiones')}\n\n'
                    '${tr(context, 'Export your current data first. This cannot be undone.', 'Exporta tus datos actuales primero. No se puede deshacer.')}',
                  );
                  if (okay) await controller.importBackup(data);
                }),
        ),
        if (busy)
          const Padding(
            padding: EdgeInsets.all(16),
            child: LinearProgressIndicator(),
          ),
        const SizedBox(height: 24),
        TextButton(
          onPressed: () => perform(context, () async {
            final notice = await rootBundle.loadString('assets/provenance.txt');
            if (!context.mounted) return;
            await showDialog<void>(
              context: context,
              builder: (context) => AlertDialog(
                title: Text(
                  tr(
                    context,
                    'Sample provenance',
                    'Procedencia de los ejemplos',
                  ),
                ),
                content: SingleChildScrollView(child: Text(notice)),
                actions: [
                  TextButton(
                    onPressed: () => Navigator.pop(context),
                    child: Text(tr(context, 'Close', 'Cerrar')),
                  ),
                ],
              ),
            );
          }),
          child: Text(
            tr(
              context,
              'Original sample provenance',
              'Procedencia de los ejemplos originales',
            ),
          ),
        ),
        const Icon(Icons.offline_pin_outlined, size: 36),
        const SizedBox(height: 10),
        Text(
          tr(
            context,
            'Offline and local only. Uninstalling the app may delete its database. There is no automatic cloud backup, authentication, or community service in this mobile build.',
            'Sin conexión, solo local. Desinstalar puede borrar la base de datos. Esta app no tiene copia automática en la nube, autenticación ni servicio comunitario.',
          ),
          textAlign: TextAlign.center,
          style: Theme.of(context).textTheme.bodySmall,
        ),
      ],
    );
  }
}

void unawaitedPreference(
  BuildContext context,
  AppController controller,
  String key,
  String value,
) {
  perform(context, () => controller.preferences({key: value}));
}
