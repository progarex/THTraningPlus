import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:training_admin/main.dart';

void main() {
  testWidgets('unconfigured startup shows setup instead of fake data', (
    tester,
  ) async {
    await tester.pumpWidget(const ProviderScope(child: AdminApp()));
    await tester.pumpAndSettle();
    expect(find.text('Backend configuration required'), findsOneWidget);
    expect(find.text('My communities'), findsNothing);
    expect(find.textContaining('The admin is not connected.'), findsOneWidget);
  });

  testWidgets('setup labels can be switched to Spanish', (tester) async {
    await tester.pumpWidget(const ProviderScope(child: AdminApp()));
    await tester.pumpAndSettle();
    await tester.tap(find.byType(DropdownButton<String>));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Español').last);
    await tester.pumpAndSettle();
    expect(find.text('Se requiere configurar el servidor'), findsOneWidget);
  });
}
