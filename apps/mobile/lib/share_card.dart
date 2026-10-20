import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'app.dart';
import 'controller.dart';
import 'model.dart';
import 'platform_files.dart';
import 'session.dart';

class ShareCardScreen extends ConsumerStatefulWidget {
  const ShareCardScreen({super.key, required this.id});
  final String id;
  @override
  ConsumerState<ShareCardScreen> createState() => _ShareCardScreenState();
}

class _ShareCardScreenState extends ConsumerState<ShareCardScreen> {
  final boundaryKey = GlobalKey();
  int height = 360;
  bool busy = false;
  Future<void> share() async {
    if (busy) return;
    setState(() => busy = true);
    await perform(context, () async {
      await WidgetsBinding.instance.endOfFrame;
      if (!mounted) return;
      final boundary =
          boundaryKey.currentContext!.findRenderObject()!
              as RenderRepaintBoundary;
      final image = await boundary.toImage(pixelRatio: 3);
      try {
        if (image.width != 1080 || image.height != height * 3) {
          throw StateError('Unexpected image size; image was not shared.');
        }
        final encoded = await image.toByteData(format: ui.ImageByteFormat.png);
        if (encoded == null) throw StateError('PNG encoding failed.');
        if (!mounted) return;
        final box = context.findRenderObject() as RenderBox;
        await PlatformFiles().sharePng(
          encoded.buffer.asUint8List(
            encoded.offsetInBytes,
            encoded.lengthInBytes,
          ),
          'training-plus-1080x${height * 3}.png',
          box.localToGlobal(Offset.zero) & box.size,
        );
      } finally {
        image.dispose();
      }
    });
    if (mounted) setState(() => busy = false);
  }

  @override
  Widget build(BuildContext context) {
    final state = ref.watch(appProvider);
    if (state.data == null) return const SizedBox.shrink();
    final session = byId(records(state.data!, 'sessions'), widget.id);
    if (session == null) {
      return EmptyState(
        tr(context, 'Session not found.', 'Sesión no encontrada.'),
      );
    }
    return PageBody(
      children: [
        PageHeading(
          tr(context, 'Share the effort.', 'Comparte el esfuerzo.'),
          tr(
            context,
            'A local PNG, not a public post. You choose where it goes.',
            'Un PNG local, no una publicación pública. Tú eliges dónde compartirlo.',
          ),
        ),
        DropdownButtonFormField<int>(
          initialValue: height,
          decoration: InputDecoration(
            labelText: tr(
              context,
              'Exact PNG dimensions',
              'Dimensiones exactas del PNG',
            ),
          ),
          items: const [
            DropdownMenuItem(value: 360, child: Text('1080 × 1080')),
            DropdownMenuItem(value: 450, child: Text('1080 × 1350')),
            DropdownMenuItem(value: 640, child: Text('1080 × 1920')),
          ],
          onChanged: busy ? null : (value) => setState(() => height = value!),
        ),
        const SizedBox(height: 20),
        Center(
          child: SizedBox(
            width: 360,
            height: height.toDouble(),
            child: FittedBox(
              fit: BoxFit.contain,
              child: RepaintBoundary(
                key: boundaryKey,
                child: SizedBox(
                  width: 360,
                  height: height.toDouble(),
                  child: MediaQuery(
                    data: const MediaQueryData(
                      textScaler: TextScaler.noScaling,
                    ),
                    child: ResultImage(
                      session: session,
                      unit: state.preferences['unit'] as String,
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
        const SizedBox(height: 20),
        FilledButton.icon(
          onPressed: busy ? null : share,
          icon: const Icon(Icons.ios_share),
          label: Text(
            busy
                ? tr(context, 'Rendering PNG…', 'Generando PNG…')
                : tr(context, 'Share PNG', 'Compartir PNG'),
          ),
        ),
        const SizedBox(height: 10),
        Text(
          tr(
            context,
            'Images include your workout name and actual results. Review before sharing.',
            'Las imágenes incluyen el nombre y resultados del entrenamiento. Revisa antes de compartir.',
          ),
          style: Theme.of(context).textTheme.bodySmall,
        ),
      ],
    );
  }
}

class ResultImage extends StatelessWidget {
  const ResultImage({super.key, required this.session, required this.unit});
  final Json session;
  final String unit;
  @override
  Widget build(BuildContext context) {
    final totals = sessionTotals(session);
    final workout = session['snapshot'] as Json;
    Widget metric(String value, String label) => Expanded(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            value,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: const TextStyle(
              color: Color(0xff83efc4),
              fontWeight: FontWeight.w900,
              fontSize: 25,
              height: 1.15,
            ),
          ),
          Text(
            label,
            style: const TextStyle(color: Color(0xffbfc2d6), fontSize: 11),
          ),
        ],
      ),
    );
    return DecoratedBox(
      decoration: const BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [Color(0xff25234a), Color(0xff10131b)],
        ),
      ),
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: DefaultTextStyle(
          style: const TextStyle(color: Colors.white, fontFamily: 'sans-serif'),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Row(
                children: [
                  Icon(Icons.bolt, color: Color(0xff83efc4), size: 20),
                  SizedBox(width: 4),
                  Text(
                    'TRAINING+',
                    style: TextStyle(
                      fontWeight: FontWeight.w800,
                      letterSpacing: 2,
                      fontSize: 13,
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 14),
              Text(
                workout['name'] as String,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: const TextStyle(
                  fontSize: 28,
                  height: 1.05,
                  fontWeight: FontWeight.w900,
                ),
              ),
              const SizedBox(height: 8),
              Text(
                '${statusLabel(context, session['status'] as String).toUpperCase()} • '
                '${tr(context, 'PLAN', 'PLAN')}: ${session['variant'] == 'rx' ? 'RX' : tr(context, 'SCALED', 'ADAPTADO')}',
                style: const TextStyle(
                  color: Color(0xffc7c3ff),
                  fontSize: 12,
                  letterSpacing: 1,
                ),
              ),
              const Spacer(),
              Row(
                children: [
                  metric(
                    clock(elapsed(session)),
                    tr(context, 'SESSION TIME', 'TIEMPO DE SESIÓN'),
                  ),
                  metric(
                    '${totals['completed']}',
                    tr(context, 'COMPLETED RECORDS', 'REGISTROS COMPLETADOS'),
                  ),
                ],
              ),
              const SizedBox(height: 14),
              Row(
                children: [
                  metric(
                    compact(number(totals['reps'])),
                    tr(context, 'ACTUAL REPS', 'REPS REALES'),
                  ),
                  metric(
                    '${compact(displayLoad(totals['volumeGrams'] as int, unit))} $unit',
                    tr(context, 'ACTUAL VOLUME', 'VOLUMEN REAL'),
                  ),
                ],
              ),
              const Spacer(),
              const Divider(color: Color(0xff48485f), height: 20),
              Text(
                tr(
                  context,
                  'YOUR TRAINING. YOUR PACE. • LOCAL ONLY',
                  'TU ENTRENAMIENTO. TU RITMO. • SOLO LOCAL',
                ),
                style: const TextStyle(
                  color: Color(0xffbfc2d6),
                  fontSize: 9,
                  letterSpacing: .5,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
