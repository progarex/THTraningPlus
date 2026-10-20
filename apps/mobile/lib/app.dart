import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'controller.dart';
import 'editor.dart';
import 'screens.dart';
import 'session.dart';
import 'share_card.dart';

String tr(BuildContext context, String en, String es) =>
    Localizations.localeOf(context).languageCode == 'es' ? es : en;

final routerProvider = Provider<GoRouter>((ref) {
  final router = GoRouter(
    routes: [
      ShellRoute(
        builder: (context, state, child) => AppShell(child: child),
        routes: [
          GoRoute(path: '/', builder: (_, __) => const DashboardScreen()),
          GoRoute(path: '/library', builder: (_, __) => const LibraryScreen()),
          GoRoute(
            path: '/movements',
            builder: (_, __) => const MovementsScreen(),
          ),
          GoRoute(path: '/history', builder: (_, __) => const HistoryScreen()),
          GoRoute(
            path: '/settings',
            builder: (_, __) => const SettingsScreen(),
          ),
          GoRoute(
            path: '/workout/:id',
            builder: (_, s) => WorkoutScreen(id: s.pathParameters['id']!),
          ),
          GoRoute(
            path: '/editor/:id',
            builder: (_, s) => EditorScreen(
              key: ValueKey('editor-${s.pathParameters['id']}'),
              id: s.pathParameters['id']!,
            ),
          ),
          GoRoute(
            path: '/session/:id',
            builder: (_, s) => SessionScreen(id: s.pathParameters['id']!),
          ),
          GoRoute(
            path: '/share/:id',
            builder: (_, s) => ShareCardScreen(id: s.pathParameters['id']!),
          ),
        ],
      ),
    ],
  );
  ref.onDispose(router.dispose);
  return router;
});

class TrainingApp extends ConsumerWidget {
  const TrainingApp({super.key});
  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final state = ref.watch(appProvider);
    final prefs = state.data?['preferences'] as Map<String, dynamic>?;
    final mode = switch (prefs?['theme']) {
      'light' => ThemeMode.light,
      'system' => ThemeMode.system,
      _ => ThemeMode.dark,
    };
    ThemeData theme(Brightness brightness) {
      final scheme = ColorScheme.fromSeed(
        seedColor: const Color(0xff6b62ff),
        brightness: brightness,
      );
      return ThemeData(
        useMaterial3: true,
        colorScheme: scheme.copyWith(
          secondary: brightness == Brightness.dark
              ? const Color(0xff83efc4)
              : const Color(0xff167456),
        ),
        scaffoldBackgroundColor: brightness == Brightness.dark
            ? const Color(0xff11131b)
            : const Color(0xfff5f5fb),
        inputDecorationTheme: const InputDecorationTheme(
          border: OutlineInputBorder(
            borderRadius: BorderRadius.all(Radius.circular(12)),
          ),
          filled: true,
        ),
      );
    }

    return MaterialApp.router(
      title: 'Training+',
      debugShowCheckedModeBanner: false,
      theme: theme(Brightness.light),
      darkTheme: theme(Brightness.dark),
      themeMode: mode,
      locale: Locale(prefs?['locale'] as String? ?? 'en'),
      supportedLocales: const [Locale('en'), Locale('es')],
      localizationsDelegates: GlobalMaterialLocalizations.delegates,
      routerConfig: ref.watch(routerProvider),
    );
  }
}

Future<bool> confirm(
  BuildContext context,
  String title,
  String body, {
  String? action,
}) async =>
    await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(title),
        content: Text(body),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: Text(tr(context, 'Cancel', 'Cancelar')),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: Text(action ?? tr(context, 'Confirm', 'Confirmar')),
          ),
        ],
      ),
    ) ??
    false;

void showError(BuildContext context, Object error) {
  if (!context.mounted) return;
  ScaffoldMessenger.of(context).showSnackBar(
    SnackBar(
      content: Text(error.toString().replaceFirst('FormatException: ', '')),
      duration: const Duration(seconds: 6),
    ),
  );
}

Future<void> perform(BuildContext context, Future<void> Function() task) async {
  try {
    await task();
  } catch (error) {
    if (context.mounted) showError(context, error);
  }
}

class AppShell extends ConsumerStatefulWidget {
  const AppShell({super.key, required this.child});
  final Widget child;
  @override
  ConsumerState<AppShell> createState() => _AppShellState();
}

class _AppShellState extends ConsumerState<AppShell>
    with WidgetsBindingObserver {
  bool _recovering = false;
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.inactive &&
        ref.read(appProvider).data != null &&
        !ref.read(appProvider).recovery) {
      unawaited(
        ref.read(appProvider.notifier).checkpoint().catchError((Object e) {
          if (mounted) showError(context, e);
        }),
      );
    }
  }

  Future<void> _recover() async {
    if (_recovering || !mounted) return;
    _recovering = true;
    final clockChanged =
        ref.read(appProvider).active?['timerRecovery'] is Map;
    final includeGap = await showDialog<bool>(
      context: context,
      barrierDismissible: false,
      builder: (context) => PopScope(
        canPop: false,
        child: AlertDialog(
          title: Text(
            clockChanged
                ? tr(context, 'Check your timer', 'Revisa el cronómetro')
                : tr(context, 'Recover your timer', 'Recuperar el cronómetro'),
          ),
          content: Text(
            clockChanged
                ? tr(
                    context,
                    'The device clock changed while the session was running. The session is paused. Use the elapsed time estimated by the monotonic clock, or keep only the last saved time?',
                    'El reloj del dispositivo cambió mientras la sesión estaba activa. La sesión está pausada. ¿Usar el tiempo estimado por el reloj monotónico o conservar solo el último tiempo guardado?',
                  )
                : tr(
                    context,
                    'The app closed with a running session. We cannot know whether you kept training. Include wall-clock time since the saved anchor, or keep only the last saved elapsed time? Either choice pauses the session for review.',
                    'La app se cerró con una sesión activa. No sabemos si seguiste entrenando. ¿Incluir el tiempo transcurrido desde el anclaje guardado o conservar solo el último tiempo guardado? Ambas opciones pausan la sesión.',
                  ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(context, false),
              child: Text(
                tr(context, 'Last saved time', 'Último tiempo guardado'),
              ),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(context, true),
              child: Text(
                tr(
                  context,
                  clockChanged ? 'Use monotonic estimate' : 'Include elapsed time',
                  clockChanged
                      ? 'Usar estimación monotónica'
                      : 'Incluir tiempo transcurrido',
                ),
              ),
            ),
          ],
        ),
      ),
    );
    if (!mounted) return;
    await perform(
      context,
      () => ref.read(appProvider.notifier).recover(includeGap == true),
    );
    _recovering = false;
    if (mounted && ref.read(appProvider).recovery) {
      setState(() {});
    }
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(appProvider);
    ref.listen(appProvider, (previous, next) {
      if (next.error != null &&
          next.data != null &&
          next.error != previous?.error) {
        showError(context, next.error!);
      }
    });
    if (state.recovery && !_recovering) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _recover());
    }
    final location = GoRouterState.of(context).uri.path;
    final index =
        location.startsWith('/library') ||
            location.startsWith('/workout') ||
            location.startsWith('/editor')
        ? 1
        : location.startsWith('/movements')
        ? 2
        : location.startsWith('/history') || location.startsWith('/share')
        ? 3
        : location.startsWith('/settings')
        ? 4
        : 0;
    return Scaffold(
      appBar: AppBar(
        title: const Row(
          children: [
            Icon(Icons.bolt_rounded, color: Color(0xff83efc4)),
            SizedBox(width: 8),
            Text(
              'TRAINING+',
              style: TextStyle(fontWeight: FontWeight.w900, letterSpacing: 2),
            ),
          ],
        ),
        actions: [
          Padding(
            padding: const EdgeInsets.only(right: 16),
            child: Chip(
              avatar: const Icon(Icons.offline_pin_outlined, size: 16),
              label: Text(tr(context, 'Local only', 'Solo local')),
              visualDensity: VisualDensity.compact,
            ),
          ),
        ],
      ),
      body: state.loading
          ? const Center(child: CircularProgressIndicator())
          : state.data == null
          ? Center(
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: SelectableText(
                  state.error ?? 'Local storage unavailable.',
                ),
              ),
            )
          : Column(
              children: [
                if (state.active != null && !location.startsWith('/session'))
                  Material(
                    color: Theme.of(context).colorScheme.primaryContainer,
                    child: ListTile(
                      dense: true,
                      leading: const Icon(Icons.play_circle_outline),
                      title: Text(
                        tr(context, 'Session in progress', 'Sesión en curso'),
                      ),
                      trailing: const Icon(Icons.arrow_forward),
                      onTap: () =>
                          context.go('/session/${state.active!['id']}'),
                    ),
                  ),
                Expanded(child: widget.child),
              ],
            ),
      bottomNavigationBar: NavigationBar(
        selectedIndex: index,
        onDestinationSelected: (i) => context.go(
          ['/', '/library', '/movements', '/history', '/settings'][i],
        ),
        destinations: [
          NavigationDestination(
            icon: const Icon(Icons.space_dashboard_outlined),
            selectedIcon: const Icon(Icons.space_dashboard),
            label: tr(context, 'Today', 'Hoy'),
          ),
          NavigationDestination(
            icon: const Icon(Icons.fitness_center),
            label: tr(context, 'Library', 'Biblioteca'),
          ),
          NavigationDestination(
            icon: const Icon(Icons.accessibility_new),
            label: tr(context, 'Moves', 'Ejercicios'),
          ),
          NavigationDestination(
            icon: const Icon(Icons.history),
            label: tr(context, 'History', 'Historial'),
          ),
          NavigationDestination(
            icon: const Icon(Icons.tune),
            label: tr(context, 'Settings', 'Ajustes'),
          ),
        ],
      ),
    );
  }
}

class PageBody extends StatelessWidget {
  const PageBody({super.key, required this.children});
  final List<Widget> children;
  @override
  Widget build(BuildContext context) => Align(
    alignment: Alignment.topCenter,
    child: ConstrainedBox(
      constraints: const BoxConstraints(maxWidth: 760),
      child: ListView(
        padding: const EdgeInsets.fromLTRB(20, 20, 20, 32),
        children: children,
      ),
    ),
  );
}

class PageHeading extends StatelessWidget {
  const PageHeading(this.title, this.subtitle, {super.key, this.action});
  final String title;
  final String subtitle;
  final Widget? action;
  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(bottom: 24),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            Expanded(
              child: Text(
                title,
                style: Theme.of(context).textTheme.headlineMedium?.copyWith(
                  fontWeight: FontWeight.w800,
                ),
              ),
            ),
            if (action != null) action!,
          ],
        ),
        const SizedBox(height: 8),
        Text(
          subtitle,
          style: Theme.of(context).textTheme.bodyMedium?.copyWith(
            color: Theme.of(context).colorScheme.onSurfaceVariant,
          ),
        ),
      ],
    ),
  );
}

class EmptyState extends StatelessWidget {
  const EmptyState(this.text, {super.key});
  final String text;
  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.symmetric(vertical: 36, horizontal: 16),
    child: Column(
      children: [
        Icon(
          Icons.layers_outlined,
          size: 42,
          color: Theme.of(context).colorScheme.secondary,
        ),
        const SizedBox(height: 16),
        Text(text, textAlign: TextAlign.center),
      ],
    ),
  );
}
