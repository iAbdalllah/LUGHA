// Replays the moments from real play that went wrong (overlaps, a subtitle in the objective's frame, a stretched box) on
// a real LUGHA TV:
//   LUGHA_FFI_LIB=… flutter test test/tv_overlap_demo_test.dart --dart-define=TV_HOST=… --dart-define=TV_CODE=…
import 'package:flutter_test/flutter_test.dart';
import 'package:lugha_engine/lugha_engine.dart';
import 'package:lugha_mobile/display.dart';
import 'package:lugha_mobile/tv_link.dart';

const host = String.fromEnvironment('TV_HOST');
const code = String.fromEnvironment('TV_CODE');

void main() {
  test('overlaps on a real TV', () async {
    final keys = LinkCrypto().generateKeys();
    final tv = await TvSender.pair(host: host, port: Frame.defaultPort, code: code, name: 'TV', senderName: 'Overlap check', secretHex: keys.secretHex);
    await Future<void>.delayed(const Duration(seconds: 4));
    tv.setStyle(fontScale: 1, bottom: true, bgOpacity: 0.8, extra: const DisplayPrefs(display: 'game', history: 'right').tvStyle());
    Map<String, dynamic> it(String t, String kind, double x, double y, double w, double h, {int lines = 1, String? who, String? name}) =>
        {'text': t, 'kind': kind, 'speaker': ?who, 'name_color': ?name, 'x': x, 'y': y, 'w': w, 'h': h, 'lines': lines};
    // As an older phone app sends them: the nameless line as an objective, dark name colours, a stretched box.
    final scenes = [
      [it('بتوصلنا للغوص ولا لا؟', 'objective', 0.43, 0.888, 0.2, 0.027)],
      [it('إيه، جيسون... وش قاعد يصير يا رجال؟', 'subtitle', 0.37, 0.888, 0.26, 0.027, who: 'Kyle', name: '#555555')],
      [it('يوم جميل يا شباب. بتسبحون عند الشعاب المرجانية،', 'subtitle', 0.35, 0.73, 0.5, 0.185, lines: 2, who: 'Kenton', name: '#3A2010')],
      // From the recorded hour: a missed name, two readings taking turns, scraps of the picture, a mission hint.
      [it('وش قاعد تسوي أنت؟', 'subtitle', 0.416, 0.892, 0.167, 0.025, who: 'Local')],
      [it('لوسيا، وش قاعدة تسوين؟', 'objective', 0.415, 0.892, 0.169, 0.025)],
      [it('وش قاعد تسوي أنت؟', 'objective', 0.416, 0.839, 0.167, 0.078, lines: 3), it('شمال', 'subtitle', 0.17, 0.894, 0.01, 0.016), it('d', 'box', 0.62, 0.804, 0.02, 0.018)],
      [it('يلعن أبو هالسالفة. هذا فن، فاهم؟', 'subtitle', 0.394, 0.892, 0.212, 0.025, who: 'Cal'), it('اجلس على الـ كنبة', 'box', 0.444, 0.946, 0.112, 0.024)],
      [it('السطر الأول من اثنين', 'subtitle', 0.38, 0.853, 0.24, 0.027, who: 'Jeremy'), it('هذا هو وصل!', 'objective', 0.43, 0.888, 0.14, 0.027)],
    ];
    for (final s in scenes) {
      tv.showItems('demo', s);
      await Future<void>.delayed(const Duration(milliseconds: 1200));
    }
    await Future<void>.delayed(const Duration(seconds: 4));
    tv.clearAll();
    await tv.close();
  }, timeout: const Timeout(Duration(minutes: 1)), skip: code.isEmpty);
}
