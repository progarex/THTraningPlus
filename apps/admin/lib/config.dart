class AdminConfig {
  const AdminConfig({required this.url, required this.anonKey});

  const AdminConfig.environment()
      : url = const String.fromEnvironment('SUPABASE_URL'),
        anonKey = const String.fromEnvironment('SUPABASE_ANON_KEY');

  final String url;
  final String anonKey;

  bool get isConfigured {
    final uri = Uri.tryParse(url);
    return anonKey.trim().isNotEmpty &&
        uri != null &&
        uri.hasAuthority &&
        (uri.scheme == 'https' ||
            (uri.scheme == 'http' &&
                (uri.host == 'localhost' || uri.host == '127.0.0.1')));
  }
}
