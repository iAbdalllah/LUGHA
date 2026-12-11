// Phone messages on a real LUGHA TV (game style): Arabic bubbles beside the phone, each level with its English bubble,
// in the bubble's colours (white received, blue sent). Positions are from a GTA VI phone screenshot.
//   LUGHA_FFI_LIB=… flutter test test/tv_phone_messages_demo_test.dart --dart-define=TV_HOST=… --dart-define=TV_CODE=…
import 'package:flutter_test/flutter_test.dart';
import 'package:lugha_engine/lugha_engine.dart';
import 'package:lugha_mobile/display.dart';
import 'package:lugha_mobile/game_style.dart';
import 'package:lugha_mobile/tv_link.dart';

const host = String.fromEnvironment('TV_HOST');
const code = String.fromEnvironment('TV_CODE');

void main() {
  test('phone messages on a real TV', () async {
    final keys = LinkCrypto().generateKeys();
    final tv = await TvSender.pair(host: host, port: Frame.defaultPort, code: code, name: 'TV', senderName: 'Phone check', secretHex: keys.secretHex);
    await Future<void>.delayed(const Duration(seconds: 5)); // time to press Home, so the overlay (not the app) draws
    tv.setStyle(fontScale: 1, bottom: true, bgOpacity: 0.8, extra: DisplayPrefs(display: 'game', areas: ReadingArea.preset('game', (s) => s)).tvStyle());
    const received = [0xF4F4F4, 0x1E1E1E, 1, -1], sent = [0xCFE3FF, 0x1E1E1E, 1, -1];
    // Fractions of the screenshot; [pad]/[scale]: where it sits on the screen when shown with side bars.
    final pad = double.tryParse(const String.fromEnvironment('PAD')) ?? 0, scale = double.tryParse(const String.fromEnvironment('SCALE')) ?? 1;
    Map<String, Object?> msg(String t, double x, double y, double w, double h, int lines, List<int> tone) =>
        {'text': t, 'x': pad + x * scale, 'y': y, 'w': w * scale, 'h': h, 'lines': lines, ...gameFields('message', tone)};
    // SET=right: the phone on the right (bubbles go left); SET=left: the phone on the left (bubbles go right).
    final items = const String.fromEnvironment('SET') == 'left'
        ? [
            msg('شغل نظيف مع برايان قبل شوي. كنا فيها سوا، لا تنسى! خليت لك نصيبك من الأرباح في صندوق بريدك. وطز في الـ Kingfishers، بنكون تمام.', 0.403, 0.30, 0.17, 0.145, 5, received),
            msg('يعني، ذاك الشي كان جنون صح؟؟؟؟ 🤘', 0.403, 0.45, 0.12, 0.075, 2, received),
            msg('جد، طز في الـ Kingfishers!', 0.403, 0.535, 0.113, 0.075, 2, received),
            msg('المهم كله تمام. برايان أكيد نسى الموضوع. ثق فيني. احنا تماااام.', 0.383, 0.615, 0.19, 0.115, 3, received),
            msg('اللي تقوله يا دوني.', 0.403, 0.71, 0.14, 0.072, 1, sent),
          ]
        : [
            msg('طيب. فيه شوية فلوس ورا، خذها على تعبك. وروح لمحل وغيّر لبسك عشان ما تلاحقك الشرطة 🚓', 0.595, 0.26, 0.163, 0.15, 5, received),
            msg('قابلني هنا. جيب معك سلاح.', 0.595, 0.44, 0.13, 0.03, 1, received),
            msg('صراحة الوقت متأخر. نام شوي. سوّ اللي عليك، بس لازم أشوفك في Crastenburg الصبح، فاهم؟', 0.595, 0.565, 0.163, 0.125, 4, received),
            msg('تمام', 0.73, 0.735, 0.04, 0.03, 1, sent),
            msg('أوكي.', 0.597, 0.79, 0.025, 0.03, 1, received),
          ];
    for (var i = 0; i < 10; i++) {
      tv.showItems('demo', items);
      await Future<void>.delayed(const Duration(milliseconds: 700));
    }
    await Future<void>.delayed(const Duration(seconds: 6));
  }, timeout: const Timeout(Duration(minutes: 1)), skip: code.isEmpty);
}
