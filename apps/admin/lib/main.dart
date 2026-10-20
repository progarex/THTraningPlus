import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

import 'config.dart';
import 'l10n.dart';
import 'pages.dart';
import 'repository.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  const config = AdminConfig.environment();
  SupabaseClient? client;
  var initializationFailed = false;
  if (config.isConfigured) {
    try {
      await Supabase.initialize(
        url: config.url.trim(),
        anonKey: config.anonKey.trim(),
      );
      client = Supabase.instance.client;
    } catch (_) {
      initializationFailed = true;
    }
  }
  runApp(
    ProviderScope(
      overrides: [
        supabaseClientProvider.overrideWithValue(client),
        initializationFailedProvider.overrideWithValue(initializationFailed),
      ],
      child: const AdminApp(),
    ),
  );
}

final initializationFailedProvider = Provider<bool>((ref) => false);
final localeProvider = StateProvider<Locale?>((ref) => null);

final routerProvider = Provider<GoRouter>((ref) {
  final client = ref.watch(supabaseClientProvider);
  final refresh = _AuthRefresh(client);
  final router = GoRouter(
    initialLocation: '/communities',
    refreshListenable: refresh,
    redirect: (context, state) {
      final path = state.uri.path;
      if (client == null) return path == '/setup' ? null : '/setup';
      if (client.auth.currentSession == null) {
        return path == '/login' ? null : '/login';
      }
      if (path == '/login' || path == '/setup' || path == '/') {
        return '/communities';
      }
      return null;
    },
    routes: [
      GoRoute(path: '/setup', builder: (_, __) => const SetupPage()),
      GoRoute(path: '/login', builder: (_, __) => const LoginPage()),
      GoRoute(
        path: '/communities',
        builder: (_, __) => const CommunitiesPage(),
        routes: [
          GoRoute(
            path: ':communityId',
            builder: (_, state) => CommunityPage(
              communityId: state.pathParameters['communityId']!,
            ),
          ),
        ],
      ),
    ],
    errorBuilder: (context, state) => AdminScaffold(
      child: Center(child: Text(AdminStrings.of(context).text('accessDenied'))),
    ),
  );
  ref.onDispose(() {
    router.dispose();
    refresh.dispose();
  });
  return router;
});

class _AuthRefresh extends ChangeNotifier {
  _AuthRefresh(SupabaseClient? client) {
    _subscription = client?.auth.onAuthStateChange.listen(
      (_) => notifyListeners(),
    );
  }

  StreamSubscription<AuthState>? _subscription;

  @override
  void dispose() {
    _subscription?.cancel();
    super.dispose();
  }
}

class AdminApp extends ConsumerWidget {
  const AdminApp({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) => MaterialApp.router(
    debugShowCheckedModeBanner: false,
    onGenerateTitle: (context) => AdminStrings.of(context).text('app'),
    locale: ref.watch(localeProvider),
    supportedLocales: AdminStrings.supportedLocales,
    localizationsDelegates: const [
      AdminStrings.delegate,
      GlobalMaterialLocalizations.delegate,
      GlobalWidgetsLocalizations.delegate,
      GlobalCupertinoLocalizations.delegate,
    ],
    theme: ThemeData(
      colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xff2457a7)),
      useMaterial3: true,
    ),
    routerConfig: ref.watch(routerProvider),
  );
}

class AdminScaffold extends ConsumerWidget {
  const AdminScaffold({required this.child, super.key});
  final Widget child;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final strings = AdminStrings.of(context);
    final client = ref.watch(supabaseClientProvider);
    return Scaffold(
      appBar: AppBar(
        title: Text(strings.text('app')),
        actions: [
          DropdownButton<String>(
            value: Localizations.localeOf(context).languageCode,
            onChanged: (value) {
              if (value != null) {
                ref.read(localeProvider.notifier).state = Locale(value);
              }
            },
            items: const [
              DropdownMenuItem(value: 'en', child: Text('English')),
              DropdownMenuItem(value: 'es', child: Text('Español')),
            ],
          ),
          if (client?.auth.currentSession != null)
            TextButton(
              onPressed: () async {
                try {
                  await client!.auth.signOut();
                } catch (_) {
                  if (context.mounted) showRequestError(context);
                }
              },
              child: Text(strings.text('signOut')),
            ),
          const SizedBox(width: 16),
        ],
      ),
      body: Align(
        alignment: Alignment.topCenter,
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 1100),
          child: Padding(padding: const EdgeInsets.all(20), child: child),
        ),
      ),
    );
  }
}

void showRequestError(BuildContext context, {String key = 'error'}) {
  ScaffoldMessenger.of(
    context,
  ).showSnackBar(SnackBar(content: Text(AdminStrings.of(context).text(key))));
}

class SetupPage extends ConsumerWidget {
  const SetupPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final strings = AdminStrings.of(context);
    return AdminScaffold(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            strings.text('setup'),
            style: Theme.of(context).textTheme.headlineSmall,
          ),
          const SizedBox(height: 16),
          Text(strings.text('setupHelp')),
          if (ref.watch(initializationFailedProvider)) ...[
            const SizedBox(height: 16),
            Text(strings.text('error')),
          ],
        ],
      ),
    );
  }
}

class LoginPage extends ConsumerStatefulWidget {
  const LoginPage({super.key});

  @override
  ConsumerState<LoginPage> createState() => _LoginPageState();
}

class _LoginPageState extends ConsumerState<LoginPage> {
  final _form = GlobalKey<FormState>();
  final _email = TextEditingController();
  final _password = TextEditingController();
  bool _busy = false;
  String? _error;

  @override
  void dispose() {
    _email.dispose();
    _password.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (_busy || !_form.currentState!.validate()) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await ref
          .read(supabaseClientProvider)!
          .auth
          .signInWithPassword(
            email: _email.text.trim(),
            password: _password.text,
          );
    } catch (_) {
      if (mounted) setState(() => _error = 'loginError');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final strings = AdminStrings.of(context);
    return AdminScaffold(
      child: Center(
        child: SizedBox(
          width: 420,
          child: Form(
            key: _form,
            child: ListView(
              shrinkWrap: true,
              children: [
                Text(
                  strings.text('login'),
                  style: Theme.of(context).textTheme.headlineSmall,
                ),
                const SizedBox(height: 16),
                TextFormField(
                  controller: _email,
                  decoration: InputDecoration(labelText: strings.text('email')),
                  keyboardType: TextInputType.emailAddress,
                  autofillHints: const [AutofillHints.username],
                  validator: (value) => value == null || value.trim().isEmpty
                      ? strings.text('required')
                      : null,
                ),
                TextFormField(
                  controller: _password,
                  decoration: InputDecoration(
                    labelText: strings.text('password'),
                  ),
                  obscureText: true,
                  autofillHints: const [AutofillHints.password],
                  onFieldSubmitted: (_) => _submit(),
                  validator: (value) => value == null || value.isEmpty
                      ? strings.text('required')
                      : null,
                ),
                if (_error != null)
                  Padding(
                    padding: const EdgeInsets.only(top: 12),
                    child: Text(
                      strings.text(_error!),
                      style: TextStyle(
                        color: Theme.of(context).colorScheme.error,
                      ),
                    ),
                  ),
                const SizedBox(height: 20),
                FilledButton(
                  onPressed: _busy ? null : _submit,
                  child: _busy
                      ? const SizedBox(
                          height: 20,
                          width: 20,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        )
                      : Text(strings.text('login')),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
