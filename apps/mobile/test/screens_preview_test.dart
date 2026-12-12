// Renders the Home tab and one area's text-look panel to PNGs with real fonts, to look at them without a device:
//   flutter test test/screens_preview_test.dart --update-goldens   → test/goldens/*.png
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:lugha_mobile/display.dart';
import 'package:lugha_mobile/l10n.dart';
import 'package:lugha_mobile/screens/area_look.dart';
import 'package:lugha_mobile/screens/home_screen.dart';
import 'package:lugha_mobile/state.dart';

Future<void> _font(String family, String path) async {
  final f = File(path);
  if (!f.existsSync()) return;
  final l = FontLoader(family)..addFont(Future.value(ByteData.view(Uint8List.fromList(f.readAsBytesSync()).buffer)));
  await l.load();
}

void main() {
  const preview = bool.fromEnvironment('PREVIEW');
  setUpAll(() async {
    await _font('Base', '/System/Library/Fonts/Supplemental/Arial Unicode.ttf');
    await _font('MaterialIcons', '${Platform.environment['HOME']}/flutter/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf');
    for (final (f, file) in const [('naskh', 'noto_naskh_arabic'), ('kufi', 'noto_kufi_arabic'), ('cairo', 'cairo'), ('tajawal', 'tajawal_bold'), ('amiri', 'amiri_bold')]) {
      await _font(f, 'assets/fonts/$file.ttf');
    }
  });

  Widget frame(Widget child) => MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: ThemeData(
          brightness: Brightness.dark,
          fontFamily: 'Base',
          colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xFFE9B44C), brightness: Brightness.dark, surface: const Color(0xFF16181D)),
          scaffoldBackgroundColor: const Color(0xFF0E0F12),
        ),
        home: Directionality(textDirection: TextDirection.rtl, child: Scaffold(body: SafeArea(child: child))),
      );

  testWidgets('home tab', (t) async {
    L.lang = 'ar';
    t.view.physicalSize = const Size(430 * 3, 932 * 3);
    t.view.devicePixelRatio = 3;
    final app = AppState();
    app.history.addAll([
      Line('Ok. There\'s some cash in the back.', 'طيب. فيه شوية فلوس ورا.', 'برايان', DateTime.now()),
      Line('Meet here. Bring a piece.', 'قابلني هنا. جيب معك سلاح.', null, DateTime.now()),
    ]);
    await t.pumpWidget(frame(HomeScreen(app: app, open: (_) {})));
    await t.pumpAndSettle();
    await expectLater(find.byType(HomeScreen), matchesGoldenFile('goldens/home.png'));
  }, skip: !preview);

  testWidgets('area text look', (t) async {
    L.lang = 'ar';
    t.view.physicalSize = const Size(430 * 2, 2600 * 2);
    t.view.devicePixelRatio = 2;
    var a = const ReadingArea('الترجمة', 0.2, 0.8, 0.6, 0.14, place: 'over', look: 'outline').copyWith(typeface: 'cairo', strokeW: 2.5);
    await t.pumpWidget(frame(StatefulBuilder(builder: (context, set) => SingleChildScrollView(
          padding: const EdgeInsets.all(16),
          child: AreaLook(area: a, plate: '#000000', plateOpacity: 0.75, onChanged: (b) => set(() => a = b)),
        ))));
    await t.pumpAndSettle();
    await expectLater(find.byType(AreaLook), matchesGoldenFile('goldens/area_look.png'));
  }, skip: !preview);
}
