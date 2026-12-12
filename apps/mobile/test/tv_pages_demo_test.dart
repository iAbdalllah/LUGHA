// Game pages on a real LUGHA TV: the screenshot shown full screen in the TV's browser, its whole-screen read (from
// test/fixtures/screens.json) recognised as a page and translated in place, 12 s each.
//   flutter test test/tv_pages_demo_test.dart --dart-define=TV_HOST=… --dart-define=TV_CODE=… \
//     --dart-define=WEB=http://<mac>:8765 --dart-define=WORDS=<english→arabic json> --dart-define=ADB=<host:port>
import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:lugha_engine/lugha_engine.dart';
import 'package:lugha_mobile/display.dart';
import 'package:lugha_mobile/game_pages.dart';
import 'package:lugha_mobile/tv_link.dart';

const host = String.fromEnvironment('TV_HOST');
const code = String.fromEnvironment('TV_CODE');
const web = String.fromEnvironment('WEB');
const words = String.fromEnvironment('WORDS');
const adb = String.fromEnvironment('ADB');
const only = String.fromEnvironment('ONLY'); // names, comma-separated
const shots = String.fromEnvironment('SHOTS', defaultValue: '.');
const adbBin = String.fromEnvironment('ADB_BIN', defaultValue: 'adb');

void main() {
  test('game pages on a real TV', () async {
    final ar = {for (final e in (jsonDecode(File(words).readAsStringSync()) as Map<String, dynamic>).entries) norm(e.key): e.value as String};
    final j = jsonDecode(File('test/fixtures/screens.json').readAsStringSync()) as Map<String, dynamic>;
    ScreenText screen(String k) {
      final ls = (j[k] as List).cast<List>();
      return ScreenText([for (final l in ls) l[0] as String], [for (final l in ls) (l[1] as List).map((e) => (e as num).toDouble()).toList()],
          [for (final l in ls) (l[2] as List).map((e) => (e as num).toInt()).toList()]);
    }

    final keys = LinkCrypto().generateKeys();
    final tv = await TvSender.pair(host: host, port: Frame.defaultPort, code: code, name: 'TV', senderName: 'Pages check', secretHex: keys.secretHex);
    tv.setStyle(fontScale: 1, bottom: true, bgOpacity: 0.75, extra: const DisplayPrefs().tvStyle());
    final list = only.isNotEmpty
        ? [for (final n in only.split(',')) (n, <String>{})]
        : [('vm-map-keys-shops', <String>{}), ('vm-jason-stats', <String>{}), ('vm-photo-studio', {'buttons'}), ('demo-wasted', <String>{})];
    for (final (name, off) in list) {
      await Process.run(adbBin, ['-s', adb, 'shell', 'am', 'start', '-a', 'android.intent.action.VIEW', '-d', '$web/$name.html', '-p', 'com.tcl.browser']);
      await Future<void>.delayed(const Duration(seconds: 4));
      final s = screen(name);
      final page = detectPage(s);
      final items = pageItems(s, page!, (e) => ar[norm(e)] == null ? null : (text: ar[norm(e)]!, marked: null), off: off, titleFont: 'ruqaa', bodyFont: 'tajawal');
      // ignore: avoid_print
      print('$name → $page, ${items.length} lines');
      for (var i = 0; i < 24; i++) {
        tv.showItems(items.map((i) => i['text']).join('\n'), items);
        if (i == 10) await Process.run(adbBin, ['-s', adb, 'exec-out', 'screencap', '-p'], stdoutEncoding: null).then((r) => File('$shots/tvpage-$name.png').writeAsBytesSync(r.stdout as List<int>));
        await Future<void>.delayed(const Duration(milliseconds: 500));
      }
      tv.clearAll();
    }
  }, timeout: const Timeout(Duration(minutes: 3)), skip: code.isEmpty);
}
