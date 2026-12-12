import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:lugha_mobile/game_pages.dart';

/// Whole-screen reads of GTA VI launch screenshots (Vision, accurate, with the phone's colour sampling).
Map<String, ScreenText> _screens() {
  final j = jsonDecode(File('test/fixtures/screens.json').readAsStringSync()) as Map<String, dynamic>;
  return j.map((k, v) {
    final ls = (v as List).cast<List>();
    return MapEntry(k, ScreenText([for (final l in ls) l[0] as String], [for (final l in ls) (l[1] as List).map((e) => (e as num).toDouble()).toList()],
        [for (final l in ls) (l[2] as List).map((e) => (e as num).toInt()).toList()]));
  });
}

void main() {
  final s = _screens();

  test('each page in the screenshots is recognised', () {
    const want = {
      'vm-pause-menu': 'pause',
      'vm-game-menu-save': 'game',
      'vm-jason-stats': 'people',
      'vm-map-keys-shops': 'map',
      'vm-map-counties': 'map',
      'vm-map-start': 'map',
      'gf-map-card': 'map',
      'gf-map-card2': 'map',
      'gf-map-filters': 'map',
      'gf-map-places': 'map',
      'vm-settings-subtitles': 'settings',
      'vm-photo-studio': 'photo',
      'gf-weapon-wheel': 'wheel',
      'vm-wardrobe-trunk': 'shop',
      'vm-clothing-store-outfit-heat': 'shop',
    };
    final wrong = {for (final e in want.entries) if (detectPage(s[e.key]!) != e.value) e.key: detectPage(s[e.key]!)};
    expect(wrong, isEmpty);
  });

  test('play is no page', () {
    for (final k in ['gf-gps', 'gf-tip', 'gf-texts', 'gf-vehicle-card', 'vm-focus-boat', 'vm-run-sprint-tutorial', 'vm-phone-home']) {
      expect(detectPage(s[k]!), isNull, reason: k);
    }
  });

  test('big screens, alerts and the chosen tab', () {
    ScreenText one(String t, List<double> b, [int ink = -1]) => ScreenText([t], [b], [[0, ink, 0]]);
    expect(detectPage(one('WASTED', [0.35, 0.42, 0.3, 0.1])), 'wasted');
    expect(detectPage(one('BUSTED', [0.36, 0.42, 0.28, 0.09])), 'wasted');
    expect(detectPage(ScreenText(['MISSION FAILED', 'You abandoned Lucia.'], [[0.3, 0.4, 0.4, 0.08], [0.35, 0.5, 0.3, 0.03]])), 'failed');
    expect(detectPage(one('The controller is disconnected.', [0.3, 0.45, 0.4, 0.03])), isNull); // not the alert's words
    expect(detectPage(one('Controller disconnected', [0.3, 0.45, 0.4, 0.03])), 'alert');
    // Brief chosen: its tab in pink.
    final tabs = ScreenText(['JASON & LUCIA', 'MAP', 'BRIEF', 'PROGRESS'], [[0.35, 0.03, 0.08, 0.02], [0.47, 0.03, 0.03, 0.02], [0.52, 0.03, 0.04, 0.02], [0.58, 0.03, 0.06, 0.02]],
        [[0, 0xE0E5E8, 0], [0, 0xEEEDF3, 0], [0, 0xF095BC, 0], [0, 0xEEEDF4, 0]]);
    expect(detectPage(tabs), 'brief');
    expect(isPink(0xD794B5), isTrue);
    expect(isPink(0xE3E6ED), isFalse);
  });

  test('a page stays through one odd read and ends after two', () {
    final t = PageTracker();
    expect(t.feed(s['vm-map-start']!), isTrue);
    expect(t.page, 'map');
    expect(t.feed(s['gf-tip']!), isFalse);
    expect(t.page, 'map');
    expect(t.feed(s['gf-tip']!), isTrue);
    expect(t.page, isNull);
  });

  test('a page\'s lines go in place, tabs and buttons can stay English, big words get the title font', () {
    const ar = {'MAP': 'الخريطة', 'RECENTER': 'إعادة التوسيط', 'KEY LENTO KAHUNA': 'كي لينتو كاهونا', 'WASTED': 'انتهيت', 'You died.': 'متّ.'};
    ({String text, String? marked})? tr(String e) => ar[e] == null ? null : (text: ar[e]!, marked: null);
    final map = s['vm-map-keys-shops']!;
    final all = pageItems(map, 'map', tr);
    expect(all.map((i) => i['text']), containsAll(['الخريطة', 'إعادة التوسيط', 'كي لينتو كاهونا'])); // "MАР" read in Cyrillic still found
    expect(all.every((i) => i['kind'] == 'page'), isTrue);
    final some = pageItems(map, 'map', tr, off: {'tabs', 'buttons'});
    expect(some.map((i) => i['text']), ['كي لينتو كاهونا']);
    final w = pageItems(const ScreenText(['WASTED', 'You died.'], [[0.35, 0.4, 0.3, 0.1], [0.4, 0.55, 0.2, 0.03]]), 'wasted', tr, titleFont: 'amiri', bodyFont: 'cairo');
    expect([for (final i in w) (i['font'], i['role'])], [('amiri', 'title'), ('cairo', null)]);
    expect(w.first['text'], 'انتهى أمرك');
    expect(w.first['below'], isNull); // its reason line has Arabic
    final w2 = pageItems(const ScreenText(['WASTED', 'Shot by police.'], [[0.35, 0.4, 0.3, 0.1], [0.4, 0.53, 0.2, 0.03]]), 'wasted', tr);
    expect(w2.first['below'], closeTo(0.56, 0.001)); // no Arabic for the reason: under it
  });

  test('tab bars and button lists are told from page text', () {
    expect(lineRole('BRIEF', [0.52, 0.03, 0.04, 0.02]), 'tabs');
    expect(lineRole('SET DESTINATION', [0.8, 0.9, 0.12, 0.02]), 'buttons');
    expect(lineRole('Waterside souvenir store selling', [0.55, 0.55, 0.2, 0.02]), 'text');
  });
}
