import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';

class AdminStrings {
  const AdminStrings(this.locale);

  final Locale locale;

  static AdminStrings of(BuildContext context) =>
      Localizations.of<AdminStrings>(context, AdminStrings)!;

  static const delegate = _AdminStringsDelegate();
  static const supportedLocales = [Locale('en'), Locale('es')];

  String text(String key) {
    final translations = locale.languageCode == 'es' ? _es : _en;
    return translations[key] ?? _en[key] ?? key;
  }

  static const _en = {
    'app': 'Training community administration',
    'setup': 'Backend configuration required',
    'setupHelp': 'Set SUPABASE_URL and SUPABASE_ANON_KEY using --dart-define, then rebuild. Use only the public anon/publishable key, never a service-role key. The admin is not connected.',
    'login': 'Sign in',
    'email': 'Email',
    'password': 'Password',
    'required': 'Required',
    'signOut': 'Sign out',
    'communities': 'My communities',
    'allCommunities': 'All communities',
    'platformAdmin': 'Platform administrator',
    'noCommunities': 'You do not belong to any communities.',
    'createCommunity': 'Create community',
    'name': 'Name',
    'slug': 'Slug',
    'create': 'Create',
    'cancel': 'Cancel',
    'save': 'Save',
    'reload': 'Reload',
    'branding': 'Community settings',
    'members': 'Members',
    'workouts': 'Workouts',
    'noMembers': 'No members found.',
    'noWorkouts': 'No workouts yet.',
    'role': 'Role',
    'member': 'Member',
    'coach': 'Coach',
    'admin': 'Administrator',
    'owner': 'Owner',
    'userId': 'User ID',
    'addMember': 'Add member',
    'inviteMember': 'Invite member',
    'invitation': 'Invitation token',
    'inviteHelp': 'Share this single-use token privately. The invited user must sign in and join using this token before you can change their role.',
    'optionalEmail': 'Restrict to email (optional)',
    'removeMember': 'Remove member',
    'removeMemberConfirm': 'Remove this member from the community?',
    'done': 'Done',
    'logoPath': 'Validated logo path (managed by the upload service)',
    'color': 'Brand color (#RRGGBB)',
    'colorInvalid': 'Use a six-digit hex color such as #2457A7.',
    'description': 'Description',
    'saveSuccess': 'Saved.',
    'newWorkout': 'New workout',
    'editWorkout': 'Edit workout draft',
    'title': 'Title',
    'json': 'Structured workout JSON',
    'jsonHelp': 'Enter a title and your workout content. Quantities use integer grams, milliseconds and millimeters. Notes-only sections do not require movements.',
    'invalidJson': 'Invalid workout JSON',
    'invalidPublication': 'This workout is invalid or marked incomplete. Correct the draft before publishing.',
    'draft': 'Draft',
    'draftConflict': 'This draft changed elsewhere. Copy your changes, cancel this editor and reload the community before saving again.',
    'cachedDraft': 'Cached draft JSON (copy before reloading)',
    'archived': 'Archived',
    'archive': 'Archive',
    'archiveConfirm': 'Archive this workout?',
    'archiveHelp': 'This removes the workout from active publication.',
    'published': 'Published',
    'publish': 'Publish version',
    'schedule': 'Publication time (ISO 8601 with Z or offset; blank = now)',
    'scheduleInvalid': 'Enter a valid future timestamp with a timezone.',
    'publishHelp': 'Publishing creates an immutable version of this draft. Later draft edits do not change published versions.',
    'publishConfirm': 'Publish this workout?',
    'confirm': 'Confirm',
    'readOnly': 'Your community role has read-only access here.',
    'accessDenied': 'Community not found or access denied.',
    'error': 'The request failed. Check your connection and permissions.',
    'loginError': 'Sign-in failed. Check your credentials and connection.',
    'sessionExpired': 'Your session has expired. Sign in again.',
    'slugInvalid': 'Use lowercase letters, digits and hyphens.',
    'versions': 'Published versions',
    'noVersions': 'No published versions.',
    'version': 'Version',
    'scheduledAt': 'Publication time',
    'back': 'Back',
  };

  static const _es = {
    'app': 'Administración de comunidades de entrenamiento',
    'setup': 'Se requiere configurar el servidor',
    'setupHelp': 'Configura SUPABASE_URL y SUPABASE_ANON_KEY con --dart-define y recompila. Usa solo la clave pública anon/publicable, nunca la clave service-role. La administración no está conectada.',
    'login': 'Iniciar sesión',
    'email': 'Correo electrónico',
    'password': 'Contraseña',
    'required': 'Obligatorio',
    'signOut': 'Cerrar sesión',
    'communities': 'Mis comunidades',
    'allCommunities': 'Todas las comunidades',
    'platformAdmin': 'Administrador de la plataforma',
    'noCommunities': 'No perteneces a ninguna comunidad.',
    'createCommunity': 'Crear comunidad',
    'name': 'Nombre',
    'slug': 'Identificador',
    'create': 'Crear',
    'cancel': 'Cancelar',
    'save': 'Guardar',
    'reload': 'Recargar',
    'branding': 'Configuración de la comunidad',
    'members': 'Miembros',
    'workouts': 'Entrenamientos',
    'noMembers': 'No se encontraron miembros.',
    'noWorkouts': 'Todavía no hay entrenamientos.',
    'role': 'Rol',
    'member': 'Miembro',
    'coach': 'Entrenador',
    'admin': 'Administrador',
    'owner': 'Propietario',
    'userId': 'ID de usuario',
    'addMember': 'Añadir miembro',
    'inviteMember': 'Invitar miembro',
    'invitation': 'Token de invitación',
    'inviteHelp': 'Comparte este token de un solo uso en privado. El usuario debe iniciar sesión y unirse con este token antes de que puedas cambiar su rol.',
    'optionalEmail': 'Restringir a un correo (opcional)',
    'removeMember': 'Eliminar miembro',
    'removeMemberConfirm': '¿Eliminar a este miembro de la comunidad?',
    'done': 'Listo',
    'logoPath': 'Ruta de logo validada (gestionada por el servicio de carga)',
    'color': 'Color de marca (#RRGGBB)',
    'colorInvalid': 'Usa un color hexadecimal de seis dígitos como #2457A7.',
    'description': 'Descripción',
    'saveSuccess': 'Guardado.',
    'newWorkout': 'Nuevo entrenamiento',
    'editWorkout': 'Editar borrador del entrenamiento',
    'title': 'Título',
    'json': 'JSON estructurado del entrenamiento',
    'jsonHelp': 'Introduce un título y el contenido del entrenamiento. Las cantidades usan gramos, milisegundos y milímetros enteros. Las secciones de notas no requieren movimientos.',
    'invalidJson': 'JSON de entrenamiento no válido',
    'invalidPublication': 'El entrenamiento no es válido o está marcado como incompleto. Corrige el borrador antes de publicarlo.',
    'draft': 'Borrador',
    'draftConflict': 'Este borrador ha cambiado. Copia tus cambios, cancela el editor y recarga la comunidad antes de guardar de nuevo.',
    'cachedDraft': 'JSON del borrador local (copia antes de recargar)',
    'archived': 'Archivado',
    'archive': 'Archivar',
    'archiveConfirm': '¿Archivar este entrenamiento?',
    'archiveHelp': 'Esto retira el entrenamiento de la publicación activa.',
    'published': 'Publicado',
    'publish': 'Publicar versión',
    'schedule':
        'Fecha de publicación (ISO 8601 con Z o desfase; vacío = ahora)',
    'scheduleInvalid': 'Introduce una fecha futura válida con zona horaria.',
    'publishHelp': 'La publicación crea una versión inmutable del borrador. Los cambios posteriores no alteran las versiones publicadas.',
    'publishConfirm': '¿Publicar este entrenamiento?',
    'confirm': 'Confirmar',
    'readOnly': 'Tu rol en esta comunidad solo permite lectura aquí.',
    'accessDenied': 'Comunidad no encontrada o acceso denegado.',
    'error': 'La solicitud falló. Comprueba tu conexión y tus permisos.',
    'loginError':
        'No se pudo iniciar sesión. Comprueba tus credenciales y conexión.',
    'sessionExpired': 'Tu sesión ha caducado. Inicia sesión de nuevo.',
    'slugInvalid': 'Usa letras minúsculas, números y guiones.',
    'versions': 'Versiones publicadas',
    'noVersions': 'No hay versiones publicadas.',
    'version': 'Versión',
    'scheduledAt': 'Fecha de publicación',
    'back': 'Volver',
  };
}

class _AdminStringsDelegate extends LocalizationsDelegate<AdminStrings> {
  const _AdminStringsDelegate();

  @override
  bool isSupported(Locale locale) => AdminStrings.supportedLocales.any(
    (supported) => supported.languageCode == locale.languageCode,
  );

  @override
  Future<AdminStrings> load(Locale locale) =>
      SynchronousFuture(AdminStrings(locale));

  @override
  bool shouldReload(_AdminStringsDelegate old) => false;
}
