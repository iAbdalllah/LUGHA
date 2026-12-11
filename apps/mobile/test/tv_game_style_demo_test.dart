// "Game style" on a real LUGHA TV: a subtitle with the speaker in the game's colour, an objective in its frame, a copy of
// a hint box under the game's box, and labels beside button prompts — the English stays visible in each case.
//   LUGHA_FFI_LIB=… flutter test test/tv_game_style_demo_test.dart --dart-define=TV_HOST=192.168.8.130 --dart-define=TV_CODE=…
import 'package:flutter_test/flutter_test.dart';
import 'package:lugha_engine/lugha_engine.dart';
import 'package:lugha_mobile/display.dart';
import 'package:lugha_mobile/game_style.dart';
import 'package:lugha_mobile/tv_link.dart';

const host = String.fromEnvironment('TV_HOST');
const code = String.fromEnvironment('TV_CODE');

void main() {
  test('game style on a real TV', () async {
    final keys = LinkCrypto().generateKeys();
    final tv = await TvSender.pair(host: host, port: Frame.defaultPort, code: code, name: 'TV', senderName: 'Game style check', secretHex: keys.secretHex);
    await Future<void>.delayed(const Duration(seconds: 5)); // time to press Home, so the overlay (not the app) draws
    final areas = ReadingArea.preset('game', (s) => s);
    tv.setStyle(fontScale: 1, bottom: true, bgOpacity: 0.8, extra: DisplayPrefs(display: 'game', areas: areas).tvStyle());
    for (var i = 0; i < 6; i++) {
      tv.showItems('demo', [
        {'text': 'طوال الخمسة عشر عامًا الماضية ونحن نجلس على هذه الطاولة بالذات،', 'speaker': 'براين', 'x': 0.33, 'y': 0.88, 'w': 0.34, 'h': 0.03, 'lines': 1,
         ...gameFields('subtitle', [0x202020, 0xFFFFFF, 0, 0xE58BD8])},
        {'text': 'يمكنك إدارة عتادك في صندوق سيارتك أو في أي Ammu-Nation قبل المهمة.', 'x': 0.025, 'y': 0.28, 'w': 0.22, 'h': 0.06, 'lines': 3,
         ...gameFields('box', [0x14171C, 0xF2F2F2, 1, -1])},
        {'text': 'توسيط', 'x': 0.86, 'y': 0.77, 'w': 0.05, 'h': 0.02, 'lines': 1, ...gameFields('prompt', [0x5A8FB0, 0xFFFFFF, 0, -1])},
        {'text': 'عرض ثنائي الأبعاد', 'x': 0.86, 'y': 0.82, 'w': 0.05, 'h': 0.02, 'lines': 1, ...gameFields('prompt', [0x5A8FB0, 0xFFFFFF, 0, -1])},
      ]);
      await Future<void>.delayed(const Duration(milliseconds: 600));
    }
    await Future<void>.delayed(const Duration(seconds: 6));
    tv.showItems('demo2', [
      {'text': 'اركب شاحنة براين', 'x': 0.45, 'y': 0.95, 'w': 0.1, 'h': 0.025, 'lines': 1, ...gameFields('objective', [0x6A6A6A, 0xFFFFFF, 0, -1])},
    ]);
    await Future<void>.delayed(const Duration(seconds: 8));
  }, timeout: const Timeout(Duration(minutes: 1)), skip: code.isEmpty);
}
