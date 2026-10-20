import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

import 'validation.dart';

final supabaseClientProvider = Provider<SupabaseClient?>((ref) => null);

final authEventsProvider = StreamProvider<AuthState>((ref) {
  final client = ref.watch(supabaseClientProvider);
  return client?.auth.onAuthStateChange ?? const Stream<AuthState>.empty();
});

final repositoryProvider = Provider<AdminRepository>((ref) {
  ref.watch(authEventsProvider);
  final client = ref.watch(supabaseClientProvider);
  if (client == null) throw StateError('Backend is not configured.');
  return AdminRepository(client);
});

final communitiesProvider = FutureProvider.autoDispose<List<Community>>(
  (ref) => ref.watch(repositoryProvider).listMyCommunities(),
);

final communityProvider = FutureProvider.autoDispose.family<CommunityData?, String>(
  (ref, id) => ref.watch(repositoryProvider).loadCommunity(id),
);

class Community {
  const Community({
    required this.id,
    required this.name,
    required this.role,
    required this.color,
    this.logoPath,
  });

  final String id;
  final String name;
  final String role;
  final String color;
  final String? logoPath;

  bool get canAdminister => role == 'owner' || role == 'admin';
  bool get canEditWorkouts => canAdminister || role == 'coach';

  factory Community.fromMembership(Map<String, dynamic> membership) {
    final community = Map<String, dynamic>.from(membership['communities'] as Map);
    return Community(
      id: community['id'] as String,
      name: community['name'] as String,
      role: membership['role'] as String,
      color: community['accent_color'] as String,
      logoPath: community['logo_path'] as String?,
    );
  }
}

class CommunityMember {
  const CommunityMember({required this.userId, required this.role});
  final String userId;
  final String role;
}

class PublishedVersion {
  const PublishedVersion({required this.number, required this.scheduledAt});
  final int number;
  final DateTime scheduledAt;

  factory PublishedVersion.fromJson(Map<String, dynamic> json) => PublishedVersion(
        number: json['version'] as int,
        scheduledAt: DateTime.parse(json['available_at'] as String),
      );
}

class WorkoutDraft {
  const WorkoutDraft({
    required this.id,
    required this.title,
    required this.definition,
    required this.status,
    required this.versions,
  });

  final String id;
  final String title;
  final Map<String, dynamic> definition;
  final String status;
  final List<PublishedVersion> versions;
}

class CommunityData {
  const CommunityData({
    required this.community,
    required this.members,
    required this.workouts,
  });
  final Community community;
  final List<CommunityMember> members;
  final List<WorkoutDraft> workouts;
}

class AdminRepository {
  AdminRepository(this.client);
  final SupabaseClient client;

  String get _userId {
    final session = client.auth.currentSession;
    if (session == null) throw StateError('Authentication is required.');
    return session.user.id;
  }

  Future<List<Community>> listMyCommunities() async {
    final rows = await client
        .from('memberships')
        .select('role, communities!inner(id, name, accent_color, logo_path)')
        .eq('user_id', _userId)
        .order('joined_at');
    return rows.map(Community.fromMembership).toList();
  }

  Future<CommunityData?> loadCommunity(String id) async {
    // Explicit membership scoping remains necessary even for platform admins,
    // whose RLS policy may allow them to read additional communities.
    final membership = await client
        .from('memberships')
        .select('role, communities!inner(id, name, accent_color, logo_path)')
        .eq('user_id', _userId)
        .eq('community_id', id)
        .maybeSingle();
    if (membership == null) return null;
    final community = Community.fromMembership(membership);
    final members = await client
        .from('memberships')
        .select('user_id, role')
        .eq('community_id', id)
        .order('joined_at');
    final workouts = await client
        .from('workouts')
        .select('id, draft_title, draft_content, archived_at')
        .eq('community_id', id)
        .order('created_at', ascending: false);
    final versions = await client
        .from('workout_versions')
        .select('workout_id, version, available_at')
        .eq('community_id', id)
        .order('version', ascending: false);
    return CommunityData(
      community: community,
      members: [
        for (final member in members)
          CommunityMember(
            userId: member['user_id'] as String,
            role: member['role'] as String,
          ),
      ],
      workouts: [
        for (final workout in workouts)
          WorkoutDraft(
            id: workout['id'] as String,
            title: workout['draft_title'] as String,
            definition: Map<String, dynamic>.from(workout['draft_content'] as Map),
            status: workout['archived_at'] != null
                ? 'archived'
                : versions.any((version) => version['workout_id'] == workout['id'])
                    ? 'published'
                    : 'draft',
            versions: [
              for (final version in versions)
                if (version['workout_id'] == workout['id'])
                  PublishedVersion.fromJson(version),
            ],
          ),
      ],
    );
  }

  Future<void> createCommunity(String name) async {
    _userId;
    await client.rpc('create_community', params: {'p_name': name});
  }

  Future<void> updateBranding(
    String communityId, {
    required String name,
    required String color,
    required String? logoPath,
  }) async {
    _userId;
    await client.rpc('update_community', params: {
      'p_community': communityId,
      'p_name': name,
      'p_accent_color': color,
      'p_logo_path': logoPath,
    });
  }

  Future<void> setMemberRole(
    String communityId,
    String userId,
    String? role,
  ) async {
    _userId;
    await client.rpc('set_member_role', params: {
      'p_community': communityId,
      'p_user': userId,
      'p_role': role,
    });
  }

  Future<String> createInvitation(String communityId, String email) async {
    _userId;
    final result = await client.rpc('create_invitation', params: {
      'p_community': communityId,
      'p_email': email.isEmpty ? null : email,
    });
    return (result as Map)['token'] as String;
  }

  Future<void> saveDraft(
    String communityId,
    Map<String, dynamic> definition, {
    String? workoutId,
  }) async {
    _userId;
    await client.rpc('save_workout_draft', params: {
      'p_community': communityId,
      'p_title': definition['title'],
      'p_content': definition,
      'p_workout': workoutId,
    });
  }

  Future<void> publishWorkout(
    String communityId,
    String workoutId,
    DateTime? scheduledAt,
  ) async {
    final data = await loadCommunity(communityId);
    if (data == null) throw StateError('Community access denied.');
    final draft = data.workouts.firstWhere((workout) => workout.id == workoutId);
    await client.rpc('publish_workout', params: {
      'p_community': communityId,
      'p_title': draft.title,
      'p_content': draft.definition,
      'p_available_at': (scheduledAt ?? DateTime.now()).toUtc().toIso8601String(),
      'p_workout': workoutId,
    });
  }

  Future<void> archiveWorkout(String communityId, String workoutId) async {
    _userId;
    await client.rpc('archive_workout', params: {
      'p_community': communityId,
      'p_workout': workoutId,
    });
  }
}
