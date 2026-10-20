import 'dart:convert';

class AdminConfig {
  const AdminConfig({required this.url, required this.anonKey});

  const AdminConfig.environment()
    : url = const String.fromEnvironment('SUPABASE_URL'),
      anonKey = const String.fromEnvironment('SUPABASE_ANON_KEY');

  final String url;
  final String anonKey;

  bool get isConfigured {
    final uri = Uri.tryParse(url.trim());
    return _hasPublicKey &&
        uri != null &&
        uri.hasAuthority &&
        uri.host.isNotEmpty &&
        uri.userInfo.isEmpty &&
        (uri.scheme == 'https' ||
            (uri.scheme == 'http' &&
                (uri.host == 'localhost' || uri.host == '127.0.0.1')));
  }

  bool get _hasPublicKey {
    final key = anonKey.trim();
    if (key.isEmpty || key.startsWith('sb_secret_')) return false;
    final parts = key.split('.');
    if (parts.length == 3) {
      try {
        final payload = jsonDecode(
          utf8.decode(base64Url.decode(base64Url.normalize(parts[1]))),
        );
        if (payload is Map && payload['role'] != 'anon') return false;
      } catch (_) {
        return false;
      }
    }
    return true;
  }
}
