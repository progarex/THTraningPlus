import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'l10n.dart';
import 'main.dart' show AdminScaffold, showRequestError;
import 'repository.dart';
import 'validation.dart';

class CommunitiesPage extends ConsumerWidget {
  const CommunitiesPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final strings = AdminStrings.of(context);
    return AdminScaffold(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Wrap(
            spacing: 16,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              Text(
                strings.text(
                  ref.watch(platformAdminProvider).valueOrNull == true
                      ? 'allCommunities'
                      : 'communities',
                ),
                style: Theme.of(context).textTheme.headlineSmall,
              ),
              FilledButton.icon(
                onPressed: () async {
                  final result = await showDialog<bool>(
                    context: context,
                    builder: (_) => const CreateCommunityDialog(),
                  );
                  if (result == true) ref.invalidate(communitiesProvider);
                },
                icon: const Icon(Icons.add),
                label: Text(strings.text('createCommunity')),
              ),
            ],
          ),
          const SizedBox(height: 16),
          Expanded(
            child: ref
                .watch(communitiesProvider)
                .when(
                  loading: () =>
                      const Center(child: CircularProgressIndicator()),
                  error: (_, __) => RetryPanel(
                    onRetry: () => ref.invalidate(communitiesProvider),
                  ),
                  data: (communities) => communities.isEmpty
                      ? Text(strings.text('noCommunities'))
                      : ListView(
                          children: [
                            for (final community in communities)
                              Card(
                                child: ListTile(
                                  title: Text(community.name),
                                  subtitle: Text(strings.text(community.role)),
                                  trailing: const Icon(Icons.chevron_right),
                                  onTap: () => context.go(
                                    '/communities/${Uri.encodeComponent(community.id)}',
                                  ),
                                ),
                              ),
                          ],
                        ),
                ),
          ),
        ],
      ),
    );
  }
}

class RetryPanel extends StatelessWidget {
  const RetryPanel({required this.onRetry, super.key});
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    final strings = AdminStrings.of(context);
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        Text(strings.text('error')),
        TextButton(onPressed: onRetry, child: Text(strings.text('reload'))),
      ],
    );
  }
}

class CreateCommunityDialog extends ConsumerStatefulWidget {
  const CreateCommunityDialog({super.key});

  @override
  ConsumerState<CreateCommunityDialog> createState() =>
      _CreateCommunityDialogState();
}

class _CreateCommunityDialogState extends ConsumerState<CreateCommunityDialog> {
  final _form = GlobalKey<FormState>();
  final _name = TextEditingController();
  bool _busy = false;
  bool _failed = false;

  @override
  void dispose() {
    _name.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    if (_busy || !_form.currentState!.validate()) return;
    setState(() {
      _busy = true;
      _failed = false;
    });
    try {
      await ref.read(repositoryProvider).createCommunity(_name.text.trim());
      if (mounted) Navigator.of(context).pop(true);
    } catch (_) {
      if (mounted) setState(() => _failed = true);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final strings = AdminStrings.of(context);
    return AlertDialog(
      title: Text(strings.text('createCommunity')),
      content: SizedBox(
        width: 440,
        child: Form(
          key: _form,
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextFormField(
                controller: _name,
                decoration: InputDecoration(labelText: strings.text('name')),
                maxLength: 100,
                validator: (value) => requiredValue(context, value),
              ),
              if (_failed) Text(strings.text('error')),
            ],
          ),
        ),
      ),
      actions: [
        TextButton(
          onPressed: _busy ? null : () => Navigator.of(context).pop(),
          child: Text(strings.text('cancel')),
        ),
        FilledButton(
          onPressed: _busy ? null : _save,
          child: Text(strings.text('create')),
        ),
      ],
    );
  }
}

String? requiredValue(BuildContext context, String? value) =>
    value == null || value.trim().isEmpty
    ? AdminStrings.of(context).text('required')
    : null;

class CommunityPage extends ConsumerStatefulWidget {
  const CommunityPage({required this.communityId, super.key});
  final String communityId;

  @override
  ConsumerState<CommunityPage> createState() => _CommunityPageState();
}

class _CommunityPageState extends ConsumerState<CommunityPage> {
  bool _busy = false;

  void _reload() {
    ref.invalidate(communityProvider(widget.communityId));
    ref.invalidate(communitiesProvider);
  }

  Future<void> _run(Future<void> Function() action) async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      await action();
      if (mounted) _reload();
    } catch (_) {
      if (mounted) showRequestError(context);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final strings = AdminStrings.of(context);
    return AdminScaffold(
      child: ref
          .watch(communityProvider(widget.communityId))
          .when(
            loading: () => const Center(child: CircularProgressIndicator()),
            error: (_, __) => RetryPanel(onRetry: _reload),
            data: (data) {
              if (data == null) return Text(strings.text('accessDenied'));
              return DefaultTabController(
                length: 3,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    TextButton.icon(
                      onPressed: () => context.go('/communities'),
                      icon: const Icon(Icons.arrow_back),
                      label: Text(strings.text('communities')),
                    ),
                    Row(
                      children: [
                        Expanded(
                          child: Text(
                            data.community.name,
                            style: Theme.of(context).textTheme.headlineSmall,
                          ),
                        ),
                        IconButton(
                          onPressed: _busy ? null : _reload,
                          tooltip: strings.text('reload'),
                          icon: const Icon(Icons.refresh),
                        ),
                      ],
                    ),
                    if (_busy) const LinearProgressIndicator(),
                    TabBar(
                      tabs: [
                        Tab(text: strings.text('branding')),
                        Tab(text: strings.text('members')),
                        Tab(text: strings.text('workouts')),
                      ],
                    ),
                    const SizedBox(height: 16),
                    Expanded(
                      child: TabBarView(
                        children: [
                          BrandingForm(
                            key: ValueKey(data.community),
                            community: data.community,
                            enabled: data.community.canAdminister && !_busy,
                            onSave: (name, color) => _run(() async {
                              await ref
                                  .read(repositoryProvider)
                                  .updateBranding(
                                    widget.communityId,
                                    name: name,
                                    color: color,
                                    logoPath: data.community.logoPath,
                                  );
                            }),
                          ),
                          _members(data),
                          _workouts(data),
                        ],
                      ),
                    ),
                  ],
                ),
              );
            },
          ),
    );
  }

  Widget _members(CommunityData data) {
    final strings = AdminStrings.of(context);
    final community = data.community;
    return ListView(
      children: [
        if (community.canAdminister)
          Align(
            alignment: Alignment.centerLeft,
            child: FilledButton.icon(
              onPressed: _busy
                  ? null
                  : () async {
                      final saved = await showDialog<bool>(
                        context: context,
                        builder: (_) =>
                            AddMemberDialog(communityId: community.id),
                      );
                      if (saved == true && mounted) _reload();
                    },
              icon: const Icon(Icons.person_add),
              label: Text(strings.text('inviteMember')),
            ),
          ),
        if (!community.canAdminister) Text(strings.text('readOnly')),
        if (data.members.isEmpty) Text(strings.text('noMembers')),
        for (final member in data.members)
          Card(
            child: ListTile(
              title: SelectableText(member.userId),
              subtitle: Text(strings.text(member.role)),
              trailing:
                  community.canAdminister &&
                      (community.canManagePrivilegedRoles ||
                          (member.role != 'owner' && member.role != 'admin'))
                  ? Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        DropdownButton<String>(
                          value: member.role,
                          onChanged: _busy
                              ? null
                              : (role) {
                                  if (role == null || role == member.role)
                                    return;
                                  _run(
                                    () => ref
                                        .read(repositoryProvider)
                                        .setMemberRole(
                                          community.id,
                                          member.userId,
                                          role,
                                        ),
                                  );
                                },
                          items: [
                            for (final role in [
                              'member',
                              'coach',
                              if (community.canManagePrivilegedRoles) 'admin',
                              if (community.canManagePrivilegedRoles) 'owner',
                            ])
                              DropdownMenuItem(
                                value: role,
                                child: Text(strings.text(role)),
                              ),
                          ],
                        ),
                        IconButton(
                          tooltip: strings.text('removeMember'),
                          onPressed: _busy
                              ? null
                              : () async {
                                  final confirmed = await showDialog<bool>(
                                    context: context,
                                    builder: (context) => AlertDialog(
                                      title: Text(
                                        strings.text('removeMemberConfirm'),
                                      ),
                                      actions: [
                                        TextButton(
                                          onPressed: () =>
                                              Navigator.of(context).pop(false),
                                          child: Text(strings.text('cancel')),
                                        ),
                                        FilledButton(
                                          onPressed: () =>
                                              Navigator.of(context).pop(true),
                                          child: Text(strings.text('confirm')),
                                        ),
                                      ],
                                    ),
                                  );
                                  if (confirmed == true && mounted) {
                                    await _run(
                                      () => ref
                                          .read(repositoryProvider)
                                          .setMemberRole(
                                            community.id,
                                            member.userId,
                                            null,
                                          ),
                                    );
                                  }
                                },
                          icon: const Icon(Icons.person_remove),
                        ),
                      ],
                    )
                  : null,
            ),
          ),
      ],
    );
  }

  Widget _workouts(CommunityData data) {
    final strings = AdminStrings.of(context);
    final community = data.community;
    return ListView(
      children: [
        if (community.canEditWorkouts)
          Align(
            alignment: Alignment.centerLeft,
            child: FilledButton.icon(
              onPressed: _busy ? null : () => _editWorkout(community.id),
              icon: const Icon(Icons.add),
              label: Text(strings.text('newWorkout')),
            ),
          ),
        if (!community.canEditWorkouts) Text(strings.text('readOnly')),
        if (data.workouts.isEmpty) Text(strings.text('noWorkouts')),
        for (final workout in data.workouts)
          Card(
            child: Padding(
              padding: const EdgeInsets.all(12),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    workout.title,
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                  Text(strings.text(workout.status)),
                  if (community.canEditWorkouts && workout.status != 'archived')
                    Wrap(
                      spacing: 8,
                      children: [
                        TextButton.icon(
                          onPressed: _busy
                              ? null
                              : () => _editWorkout(community.id, workout),
                          icon: const Icon(Icons.edit),
                          label: Text(strings.text('editWorkout')),
                        ),
                        TextButton(
                          onPressed: _busy
                              ? null
                              : () async {
                                  final saved = await showDialog<bool>(
                                    context: context,
                                    builder: (_) => PublishDialog(
                                      communityId: community.id,
                                      workout: workout,
                                    ),
                                  );
                                  if (saved == true && mounted) _reload();
                                },
                          child: Text(strings.text('publish')),
                        ),
                        TextButton(
                          onPressed: _busy
                              ? null
                              : () => _archive(community.id, workout.id),
                          child: Text(strings.text('archive')),
                        ),
                      ],
                    ),
                  ExpansionTile(
                    title: Text(strings.text('versions')),
                    children: [
                      if (workout.versions.isEmpty)
                        ListTile(title: Text(strings.text('noVersions'))),
                      for (final version in workout.versions)
                        ListTile(
                          title: Text(
                            '${strings.text('version')} ${version.number}',
                          ),
                          subtitle: Text(
                            '${strings.text('scheduledAt')}: '
                            '${version.scheduledAt.toLocal().toIso8601String()}',
                          ),
                        ),
                    ],
                  ),
                ],
              ),
            ),
          ),
      ],
    );
  }

  Future<void> _archive(String communityId, String workoutId) async {
    final strings = AdminStrings.of(context);
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(strings.text('archiveConfirm')),
        content: Text(strings.text('archiveHelp')),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(false),
            child: Text(strings.text('cancel')),
          ),
          FilledButton(
            onPressed: () => Navigator.of(context).pop(true),
            child: Text(strings.text('confirm')),
          ),
        ],
      ),
    );
    if (confirmed == true && mounted) {
      await _run(
        () =>
            ref.read(repositoryProvider).archiveWorkout(communityId, workoutId),
      );
    }
  }

  Future<void> _editWorkout(String communityId, [WorkoutDraft? workout]) async {
    final saved = await showDialog<bool>(
      context: context,
      barrierDismissible: false,
      builder: (_) =>
          WorkoutEditorDialog(communityId: communityId, workout: workout),
    );
    if (saved == true && mounted) _reload();
  }
}

class BrandingForm extends StatefulWidget {
  const BrandingForm({
    required this.community,
    required this.enabled,
    required this.onSave,
    super.key,
  });

  final Community community;
  final bool enabled;
  final Future<void> Function(String name, String color) onSave;

  @override
  State<BrandingForm> createState() => _BrandingFormState();
}

class _BrandingFormState extends State<BrandingForm> {
  final _form = GlobalKey<FormState>();
  late final _name = TextEditingController(text: widget.community.name);
  late final _color = TextEditingController(text: widget.community.color);

  @override
  void dispose() {
    _name.dispose();
    _color.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final strings = AdminStrings.of(context);
    return Form(
      key: _form,
      child: ListView(
        children: [
          if (!widget.community.canAdminister) Text(strings.text('readOnly')),
          TextFormField(
            controller: _name,
            enabled: widget.enabled,
            maxLength: 100,
            decoration: InputDecoration(labelText: strings.text('name')),
            validator: (value) => requiredValue(context, value),
          ),
          if (widget.community.logoPath != null)
            SelectableText(
              '${strings.text('logoPath')}: ${widget.community.logoPath}',
            ),
          TextFormField(
            controller: _color,
            enabled: widget.enabled,
            decoration: InputDecoration(labelText: strings.text('color')),
            validator: (value) =>
                RegExp(r'^#[0-9a-fA-F]{6}$').hasMatch(value?.trim() ?? '')
                ? null
                : strings.text('colorInvalid'),
          ),
          const SizedBox(height: 16),
          Align(
            alignment: Alignment.centerLeft,
            child: FilledButton(
              onPressed: !widget.enabled
                  ? null
                  : () async {
                      if (!_form.currentState!.validate()) return;
                      await widget.onSave(
                        _name.text.trim(),
                        _color.text.trim(),
                      );
                    },
              child: Text(strings.text('save')),
            ),
          ),
        ],
      ),
    );
  }
}

class AddMemberDialog extends ConsumerStatefulWidget {
  const AddMemberDialog({required this.communityId, super.key});
  final String communityId;

  @override
  ConsumerState<AddMemberDialog> createState() => _AddMemberDialogState();
}

class _AddMemberDialogState extends ConsumerState<AddMemberDialog> {
  final _email = TextEditingController();
  bool _busy = false;
  bool _failed = false;
  String? _token;

  @override
  void dispose() {
    _email.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _failed = false;
    });
    try {
      final token = await ref
          .read(repositoryProvider)
          .createInvitation(widget.communityId, _email.text.trim());
      if (mounted) setState(() => _token = token);
    } catch (_) {
      if (mounted) setState(() => _failed = true);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final strings = AdminStrings.of(context);
    return AlertDialog(
      title: Text(strings.text('inviteMember')),
      content: SizedBox(
        width: 440,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextFormField(
              controller: _email,
              enabled: !_busy && _token == null,
              keyboardType: TextInputType.emailAddress,
              decoration: InputDecoration(
                labelText: strings.text('optionalEmail'),
              ),
            ),
            if (_token != null) ...[
              const SizedBox(height: 16),
              Text(strings.text('invitation')),
              SelectableText(_token!),
              const SizedBox(height: 12),
              Text(strings.text('inviteHelp')),
            ],
            if (_failed) Text(strings.text('error')),
          ],
        ),
      ),
      actions: [
        TextButton(
          onPressed: _busy ? null : () => Navigator.of(context).pop(),
          child: Text(strings.text(_token == null ? 'cancel' : 'done')),
        ),
        if (_token == null)
          FilledButton(
            onPressed: _busy ? null : _save,
            child: Text(strings.text('save')),
          ),
      ],
    );
  }
}

class WorkoutEditorDialog extends ConsumerStatefulWidget {
  const WorkoutEditorDialog({
    required this.communityId,
    this.workout,
    super.key,
  });

  final String communityId;
  final WorkoutDraft? workout;

  @override
  ConsumerState<WorkoutEditorDialog> createState() =>
      _WorkoutEditorDialogState();
}

class _WorkoutEditorDialogState extends ConsumerState<WorkoutEditorDialog> {
  final _form = GlobalKey<FormState>();
  late final _json = TextEditingController(
    text: widget.workout == null
        ? const JsonEncoder.withIndent('  ').convert({
            'schemaVersion': 1,
            'id': 'draft-${DateTime.now().toUtc().microsecondsSinceEpoch}',
            'title': '',
            'scoring': 'none',
            'movements': <dynamic>[],
            'sections': [
              {
                'id': 'section-1',
                'title': '',
                'format': 'notes',
                'prescriptions': <dynamic>[],
                'notes': '',
              },
            ],
            'notes': '',
            'incomplete': false,
          })
        : const JsonEncoder.withIndent('  ')
              .convert(widget.workout!.definition),
  );
  bool _busy = false;
  String? _error;

  @override
  void dispose() {
    _json.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    if (_busy) return;
    Map<String, dynamic> definition;
    try {
      definition = validateWorkoutJson(_json.text);
    } catch (_) {
      setState(() => _error = 'invalidJson');
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await ref
          .read(repositoryProvider)
          .saveDraft(
            widget.communityId,
            definition,
            workoutId: widget.workout?.backendWorkoutId,
            expectedRevision: widget.workout?.draftRevision ?? 0,
          );
      if (mounted) Navigator.of(context).pop(true);
    } on DraftConflict {
      if (mounted) setState(() => _error = 'draftConflict');
    } catch (_) {
      if (mounted) setState(() => _error = 'error');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final strings = AdminStrings.of(context);
    return AlertDialog(
      title: Text(
        strings.text(widget.workout == null ? 'newWorkout' : 'editWorkout'),
      ),
      content: SizedBox(
        width: 780,
        height: MediaQuery.sizeOf(context).height * .6,
        child: Form(
          key: _form,
          child: Column(
            children: [
              Text(strings.text('jsonHelp')),
              const SizedBox(height: 12),
              Expanded(
                child: TextFormField(
                  controller: _json,
                  enabled: !_busy,
                  expands: true,
                  maxLines: null,
                  minLines: null,
                  textAlignVertical: TextAlignVertical.top,
                  style: const TextStyle(fontFamily: 'monospace', fontSize: 14),
                  decoration: InputDecoration(
                    labelText: strings.text('json'),
                    alignLabelWithHint: true,
                    border: const OutlineInputBorder(),
                  ),
                ),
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
            ],
          ),
        ),
      ),
      actions: [
        TextButton(
          onPressed: _busy ? null : () => Navigator.of(context).pop(),
          child: Text(strings.text('cancel')),
        ),
        FilledButton(
          onPressed: _busy ? null : _save,
          child: Text(strings.text('save')),
        ),
      ],
    );
  }
}

class PublishDialog extends ConsumerStatefulWidget {
  const PublishDialog({
    required this.communityId,
    required this.workout,
    super.key,
  });
  final String communityId;
  final WorkoutDraft workout;

  @override
  ConsumerState<PublishDialog> createState() => _PublishDialogState();
}

class _PublishDialogState extends ConsumerState<PublishDialog> {
  final _form = GlobalKey<FormState>();
  final _schedule = TextEditingController();
  bool _busy = false;
  String? _error;

  @override
  void dispose() {
    _schedule.dispose();
    super.dispose();
  }

  Future<void> _publish() async {
    if (_busy || !_form.currentState!.validate()) return;
    try {
      validateWorkoutJson(
        jsonEncode(widget.workout.definition),
        forPublication: true,
      );
    } catch (_) {
      setState(() => _error = 'invalidPublication');
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await ref
          .read(repositoryProvider)
          .publishWorkout(
            widget.communityId,
            widget.workout,
            parsePublicationTime(_schedule.text),
          );
      if (mounted) Navigator.of(context).pop(true);
    } on DraftConflict {
      if (mounted) setState(() => _error = 'draftConflict');
    } catch (_) {
      if (mounted) setState(() => _error = 'error');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final strings = AdminStrings.of(context);
    return AlertDialog(
      title: Text(strings.text('publishConfirm')),
      content: SizedBox(
        width: 540,
        child: Form(
          key: _form,
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(strings.text('publishHelp')),
              const SizedBox(height: 16),
              TextFormField(
                controller: _schedule,
                enabled: !_busy,
                decoration: InputDecoration(
                  labelText: strings.text('schedule'),
                ),
                validator: (value) {
                  try {
                    parsePublicationTime(value ?? '');
                    return null;
                  } catch (_) {
                    return strings.text('scheduleInvalid');
                  }
                },
              ),
              if (_error != null) Text(strings.text(_error!)),
              if (_error == 'draftConflict') ...[
                const SizedBox(height: 12),
                Text(strings.text('cachedDraft')),
                SizedBox(
                  height: 160,
                  child: SingleChildScrollView(
                    child: SelectableText(
                      const JsonEncoder.withIndent('  ')
                          .convert(widget.workout.definition),
                    ),
                  ),
                ),
              ],
            ],
          ),
        ),
      ),
      actions: [
        TextButton(
          onPressed: _busy ? null : () => Navigator.of(context).pop(),
          child: Text(strings.text('cancel')),
        ),
        FilledButton(
          onPressed: _busy ? null : _publish,
          child: Text(strings.text('publish')),
        ),
      ],
    );
  }
}
