import 'package:flutter_test/flutter_test.dart';
import 'package:lugha_mobile/display.dart';

void main() {
  test('an area keeps its text look and line behaviour through saving, and sends the look to the TV', () {
    final a = const ReadingArea('Subtitles', 0.1, 0.8, 0.8, 0.12, look: 'outline').copyWith(
        typeface: 'cairo', fg: '#FFE45C', keys: false, bg: '#14161B', opacity: 0.5, pad: 12, radius: 8, sizePx: 34, bold: false,
        spacing: 1.5, stroke: '#1B1030', strokeW: 3, shadow: true, minBox: true, early: true, stack: true, sure: true, fadeMs: 300);
    final back = ReadingArea.fromJson(a.toJson());
    expect(back.toJson(), a.toJson());
    final tv = a.tvStyle();
    expect(tv['typeface'], 'cairo');
    expect(tv['look'], 'outline');
    expect(tv['size_px'], 34);
    expect(tv['stroke_w'], 3);
    expect(tv['keys'], false);
    expect(tv.containsKey('sure'), isFalse, reason: 'matching is the phone\'s job');
    // Reset: the look goes back to defaults, the place stays.
    final r = a.resetLook();
    expect(r.tvStyle().containsKey('typeface'), isFalse);
    expect(r.look, 'auto');
    expect(r.x, a.x);
  });

  test('an area saved before these options keeps its old look', () {
    final old = ReadingArea.fromJson({'name': 'Subtitles', 'x': 0.1, 'y': 0.8, 'w': 0.8, 'h': 0.12, 'look': 'box'});
    expect(old.tvStyle().keys.toSet().intersection({'typeface', 'fg', 'size_px', 'stroke', 'min_box', 'stack', 'fade_ms', 'bold', 'spacing'}), isEmpty);
    expect(old.bold, isTrue);
  });

  test('game pages, stream quality and screen-off are saved', () {
    final d = const DisplayPrefs().copyWith(pagesOff: {'ui', 'items'}, streamHeight: 1080, screenOff: false);
    final back = DisplayPrefs.fromJson(d.toJson());
    expect(back.pagesOff, {'ui', 'items'});
    expect(back.streamHeight, 1080);
    expect(back.screenOff, isFalse);
    expect(DisplayPrefs.fromJson(const {}).screenOff, isTrue, reason: 'reading in the background stays on, as before');
  });
}
