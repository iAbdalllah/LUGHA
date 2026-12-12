// The per-area text look on a real LUGHA TV, 8 s each: outlined text like the game; a styled box; lines stacking up;
// a plain box over English that has no translation yet.
//   LUGHA_FFI_LIB=… flutter test test/tv_area_look_demo_test.dart --dart-define=TV_HOST=… --dart-define=TV_CODE=…
import 'package:flutter_test/flutter_test.dart';
import 'package:lugha_engine/lugha_engine.dart';
import 'package:lugha_mobile/display.dart';
import 'package:lugha_mobile/tv_link.dart';

const host = String.fromEnvironment('TV_HOST');
const code = String.fromEnvironment('TV_CODE');

void main() {
  test('area text looks on a real TV', () async {
    final keys = LinkCrypto().generateKeys();
    final tv = await TvSender.pair(host: host, port: Frame.defaultPort, code: code, name: 'TV', senderName: 'Look check', secretHex: keys.secretHex);
    tv.setStyle(fontScale: 1, bottom: true, bgOpacity: 0.75, extra: const DisplayPrefs().tvStyle());
    const base = ReadingArea('Subtitles', 0.2, 0.8, 0.6, 0.14, place: 'over', look: 'box');
    Map<String, dynamic> line(ReadingArea a, String text, {String? marked, String? speaker, double y = 0.86}) =>
        {'text': text, 'marked': ?marked, 'speaker': ?speaker, 'x': 0.36, 'y': y, 'w': 0.28, 'h': 0.03, 'lines': 1, 'area': a.tvStyle()};
    Future<void> hold(List<Map<String, dynamic>> items, {int seconds = 8}) async {
      for (var i = 0; i < seconds * 2; i++) {
        tv.showItems('demo', items);
        await Future<void>.delayed(const Duration(milliseconds: 500));
      }
    }

    // 1. Outlined like the game: Cairo, thick dark outline, no box, keyword in orange.
    final outline = base.copyWith(look: 'outline', typeface: 'cairo', strokeW: 2.5, sizePx: 40);
    await hold([line(outline, 'روح لمحل السلاح واشتر مسدس.', marked: 'روح لمحل ~o~السلاح~s~ واشتر مسدس.', speaker: 'برايان')]);
    // 2. A styled box: Kufi, regular weight, yellow text, navy box at 60 %, round corners, wide padding, shadow.
    final boxed = base.copyWith(typeface: 'kufi', bold: false, fg: '#FFE45C', bg: '#1B2440', opacity: 0.6, radius: 22, pad: 18, spacing: 1.5, shadow: true);
    await hold([line(boxed, 'خلنا نطلع من هنا قبل لا يوصلون.', speaker: 'لوسيا')]);
    // 3. Lines stacking up from the bottom (earlier ones stay above).
    final stacked = base.copyWith(stack: true, typeface: 'tajawal');
    for (final t in ['وين رحت أمس؟', 'كنت عند جيسون، ليش؟', 'لا بس أسأل.']) {
      await hold([line(stacked, t)], seconds: 3);
    }
    await Future<void>.delayed(const Duration(seconds: 2));
    // 4. Box straight away: English with no translation yet is covered by a plain box.
    final early = base.copyWith(early: true);
    await hold([{'text': '', 'cover': true, 'x': 0.36, 'y': 0.86, 'w': 0.28, 'h': 0.03, 'lines': 1, 'area': early.tvStyle()}]);
    tv.clearAll();
  }, timeout: const Timeout(Duration(minutes: 2)), skip: code.isEmpty);
}
