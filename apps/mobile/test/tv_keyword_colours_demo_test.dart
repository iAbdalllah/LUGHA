// Keyword colours on a real LUGHA TV: the game's coloured words ("Get in the ~o~plane~s~") in the same colour in the
// Arabic, in game style and in the usual box.
//   LUGHA_FFI_LIB=… flutter test test/tv_keyword_colours_demo_test.dart --dart-define=TV_HOST=… --dart-define=TV_CODE=…
import 'package:flutter_test/flutter_test.dart';
import 'package:lugha_engine/lugha_engine.dart';
import 'package:lugha_mobile/display.dart';
import 'package:lugha_mobile/game_style.dart';
import 'package:lugha_mobile/tv_link.dart';

const host = String.fromEnvironment('TV_HOST');
const code = String.fromEnvironment('TV_CODE');

void main() {
  test('keyword colours on a real TV', () async {
    final keys = LinkCrypto().generateKeys();
    final tv = await TvSender.pair(host: host, port: Frame.defaultPort, code: code, name: 'TV', senderName: 'Colour check', secretHex: keys.secretHex);
    await Future<void>.delayed(const Duration(seconds: 5)); // time to press Home, so the overlay (not the app) draws
    final areas = ReadingArea.preset('game', (s) => s);
    tv.setStyle(fontScale: 1, bottom: true, bgOpacity: 0.8, extra: DisplayPrefs(display: 'game', areas: areas).tvStyle());
    for (var i = 0; i < 8; i++) {
      tv.showItems('demo', [
        {'text': 'اركب الطيارة', 'marked': 'اركب ~o~الطيارة~s~', 'x': 0.45, 'y': 0.95, 'w': 0.1, 'h': 0.025, 'lines': 1, ...gameFields('objective', [0x6A6A6A, 0xFFFFFF, 0, -1])},
        {'text': 'روح لمحل السلاح واشتر مسدس.', 'marked': 'روح لمحل ~b~السلاح~s~ واشتر ~o~مسدس~s~.', 'speaker': 'برايان', 'x': 0.33, 'y': 0.86, 'w': 0.34, 'h': 0.03, 'lines': 1,
         ...gameFields('subtitle', [0x202020, 0xFFFFFF, 0, 0xE58BD8])},
      ]);
      await Future<void>.delayed(const Duration(milliseconds: 600));
    }
    await Future<void>.delayed(const Duration(seconds: 5));
    tv.setStyle(fontScale: 1, bottom: true, bgOpacity: 0.8, extra: const DisplayPrefs().tvStyle());
    await tv.show('خذ الشنطة وارجع للسيارة', marked: 'خذ ~o~الشنطة~s~ وارجع ~b~للسيارة~s~');
    await Future<void>.delayed(const Duration(seconds: 8));
  }, timeout: const Timeout(Duration(minutes: 1)), skip: code.isEmpty);
}
