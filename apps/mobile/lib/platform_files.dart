import 'dart:convert';
import 'dart:typed_data';
import 'dart:ui';

import 'package:cross_file/cross_file.dart';
import 'package:file_picker/file_picker.dart';
import 'package:share_plus/share_plus.dart';

// Native plugins stay outside the domain, database and widget-test paths.
class PlatformFiles {
  Future<String?> pickBackup() async {
    final selected = await FilePicker.platform.pickFiles(
      type: FileType.custom,
      allowedExtensions: ['json'],
      withData: true,
    );
    if (selected == null) return null;
    final file = selected.files.single;
    if (file.size > 20 * 1024 * 1024) {
      throw const FormatException('Backup exceeds the 20 MB limit.');
    }
    final bytes =
        file.bytes ??
        (file.path == null ? null : await XFile(file.path!).readAsBytes());
    if (bytes == null)
      throw const FormatException('The selected file is unreadable.');
    return utf8.decode(bytes);
  }

  Future<void> shareBackup(String contents, Rect origin) async {
    await SharePlus.instance.share(
      ShareParams(
        files: [
          XFile.fromData(
            Uint8List.fromList(utf8.encode(contents)),
            mimeType: 'application/json',
          ),
        ],
        fileNameOverrides: ['training-plus-backup.json'],
        sharePositionOrigin: origin,
      ),
    );
  }

  Future<void> sharePng(Uint8List bytes, String filename, Rect origin) async {
    await SharePlus.instance.share(
      ShareParams(
        files: [XFile.fromData(bytes, mimeType: 'image/png')],
        fileNameOverrides: [filename],
        sharePositionOrigin: origin,
      ),
    );
  }
}
