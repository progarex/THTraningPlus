import 'dart:convert';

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

final platformAdminProvider = FutureProvider.autoDispose<bool>(
  (ref) => ref.watch(repositoryProvider).isPlatformAdmin(),
);

final communityProvider = FutureProvider.autoDispose
    .family<CommunityData?, String>(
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

  bool get canManagePrivilegedRoles =>
      role == 'owner' || role == 'platformAdmin';
  bool get canAdminister => canManagePrivilegedRoles || role == 'admin';
  bool get canEditWorkouts => canAdminister || role == 'coach';

  factory Community.fromMembership(Map<String, dynamic> membership) {
    final community = Map<String, dynamic>.from(
      membership['communities'] as Map,
    );
    return Community.fromJson(community, role: membership['role'] as String);
  }

  factory Community.fromJson(
    Map<String, dynamic> json, {
    required String role,
  }) => Community(
    id: json['id'] as String,
    name: json['name'] as String,
    role: role,
    color: json['accent_color'] as String,
    logoPath: json['logo_path'] as String?,
  );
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

  factory PublishedVersion.fromJson(Map<String, dynamic> json) =>
      PublishedVersion(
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
    this.backendWorkoutId,
    this.draftRevision = 0,
  });

  final String id;
  final String title;
  final Map<String, dynamic> definition;
  final String status;
  final List<PublishedVersion> versions;
  final String? backendWorkoutId;
  final int draftRevision;
}

class DraftConflict implements Exception {
  const DraftConflict();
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
  Future<bool>? _platformAdmin;

  Future<bool> isPlatformAdmin() {
    _userId;
    return _platformAdmin ??= _fetchPlatformAdmin();
  }

  Future<bool> _fetchPlatformAdmin() async {
    try {
      return await client.rpc('is_platform_admin') == true;
    } catch (_) {
      _platformAdmin = null;
      rethrow;
    }
  }

  String get _userId {
    final session = client.auth.currentSession;
    if (session == null) throw StateError('Authentication is required.');
    return session.user.id;
  }

  Future<List<Community>> listMyCommunities() async {
    if (await isPlatformAdmin()) {
      final rows = await client
          .from('communities')
          .select('id, name, accent_color, logo_path')
          .order('created_at');
      return [
        for (final row in rows) Community.fromJson(row, role: 'platformAdmin'),
      ];
    }
    final rows = await client
        .from('memberships')
        .select('role, communities!inner(id, name, accent_color, logo_path)')
        .eq('user_id', _userId)
        .order('joined_at');
    return rows.map(Community.fromMembership).toList();
  }

  Future<CommunityData?> loadCommunity(String id) async {
    final Community community;
    if (await isPlatformAdmin()) {
      final row = await client
          .from('communities')
          .select('id, name, accent_color, logo_path')
          .eq('id', id)
          .maybeSingle();
      if (row == null) return null;
      community = Community.fromJson(row, role: 'platformAdmin');
    } else {
      final membership = await client
          .from('memberships')
          .select('role, communities!inner(id, name, accent_color, logo_path)')
          .eq('user_id', _userId)
          .eq('community_id', id)
          .maybeSingle();
      if (membership == null) return null;
      community = Community.fromMembership(membership);
    }
    final members = await client
        .from('memberships')
        .select('user_id, role')
        .eq('community_id', id)
        .order('joined_at');
    final workouts = await client
        .from('workouts')
        .select('id, archived_at')
        .eq('community_id', id)
        .order('created_at', ascending: false);
    final drafts = await client
        .from('workout_drafts')
        .select('workout_id, title, content, revision, updated_at')
        .eq('community_id', id);
    final versions = await client
        .from('workout_versions')
        .select(
          'workout_id, version, title, content, available_at, published_at',
        )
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
          if (versions.any(
                (version) => version['workout_id'] == workout['id'],
              ) ||
              drafts.any((draft) => draft['workout_id'] == workout['id']))
            _workout(workout, drafts, versions),
      ],
    );
  }

  WorkoutDraft _workout(
    Map<String, dynamic> workout,
    List<Map<String, dynamic>> drafts,
    List<Map<String, dynamic>> versions,
  ) {
    final id = workout['id'] as String;
    final matching = versions
        .where((version) => version['workout_id'] == id)
        .toList();
    final matchingDrafts = drafts.where((draft) => draft['workout_id'] == id);
    final draft = matchingDrafts.isEmpty ? null : matchingDrafts.first;
    final latest = matching.isEmpty ? null : matching.first;
    final unpublishedChanges =
        draft != null &&
        (latest == null ||
            DateTime.parse(draft['updated_at'] as String)
                .isAfter(DateTime.parse(latest['published_at'] as String)));
    final content = unpublishedChanges ? draft! : latest!;
    return WorkoutDraft(
      id: id,
      backendWorkoutId: id,
      draftRevision: (draft?['revision'] as int?) ?? 0,
      title: content['title'] as String,
      definition: Map<String, dynamic>.from(content['content'] as Map),
      status: workout['archived_at'] != null
          ? 'archived'
          : unpublishedChanges || latest == null
          ? 'draft'
          : 'published',
      versions: matching.map(PublishedVersion.fromJson).toList(),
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
    await client.rpc(
      'update_community',
      params: {
        'p_community': communityId,
        'p_name': name,
        'p_accent_color': color,
        'p_logo_path': logoPath,
      },
    );
  }

  Future<void> setMemberRole(
    String communityId,
    String userId,
    String? role,
  ) async {
    _userId;
    await client.rpc(
      'set_member_role',
      params: {'p_community': communityId, 'p_user': userId, 'p_role': role},
    );
  }

  Future<String> createInvitation(String communityId, String email) async {
    _userId;
    final result = await client.rpc(
      'create_invitation',
      params: {
        'p_community': communityId,
        'p_email': email.isEmpty ? null : email,
      },
    );
    return (result as Map)['token'] as String;
  }

  Future<void> saveDraft(
    String communityId,
    Map<String, dynamic> definition, {
    String? workoutId,
    int expectedRevision = 0,
  }) async {
    _userId;
    final validated = validateWorkoutJson(jsonEncode(definition));
    try {
      await client.rpc(
        'save_workout_draft',
        params: {
          'p_community': communityId,
          'p_title': validated['title'],
          'p_content': validated,
          'p_workout': workoutId,
          'p_expected_revision': expectedRevision,
        },
      );
    } on PostgrestException catch (error) {
      if (error.code == '40001') throw const DraftConflict();
      rethrow;
    }
  }

  Future<void> publishWorkout(
    String communityId,
    WorkoutDraft draft,
    DateTime? scheduledAt,
  ) async {
    _userId;
    try {
      await client.rpc(
        'publish_workout',
        params: publicationParameters(
          communityId: communityId,
          workoutId: draft.backendWorkoutId,
          expectedRevision: draft.draftRevision,
          definition: draft.definition,
          scheduledAt: scheduledAt,
        ),
      );
    } on PostgrestException catch (error) {
      if (error.code == '40001') throw const DraftConflict();
      rethrow;
    }
  }

  Future<void> archiveWorkout(String communityId, String workoutId) async {
    _userId;
    await client.rpc(
      'archive_workout',
      params: {
        'p_community': communityId,
        'p_workout': workoutId,
        'p_archived': true,
      },
    );
  }
}
