// Game screens (pages) recognised from a whole-screen read of the PS5 picture: the pause menu, map, Brief, stats,
// settings, weapon wheel, Wasted/Busted, mission failed and others. Each page can be translated or left alone, and
// while one is open the reading areas (made for play) stay quiet.
//
// Pages are told apart by the words they show (the map's button list, the stats' row names, the tab bar), which the
// reader gets right even when it misreads a letter or two. Tuned on GTA VI launch screenshots.

import 'game_style.dart' show hexColor;
import 'matching.dart' show glyphParts;

/// One page the player can switch on or off.
class GamePage {
  const GamePage(this.id, this.title, this.note);
  final String id;
  final String title;
  final String note;
}

/// The pages, in the order the settings list them. 'tabs' and 'buttons' are parts of every page (its tab bar and its
/// button list), not pages of their own.
const gamePages = [
  GamePage('pause', 'Pause menu', 'The first pause page: Map, Game, Store, Help, Photo Studio, Settings.'),
  GamePage('map', 'Map', 'The map: mission and place cards, the list of places, place names.'),
  GamePage('brief', 'Brief', 'The Brief tab: what was said, help texts and goals so far.'),
  GamePage('people', 'Jason & Lucia', 'The Jason & Lucia tab: each one\'s profile and condition.'),
  GamePage('progress', 'Progress and stats', 'The Progress tab\'s cards and the stats pages.'),
  GamePage('help', 'Help pages', 'The Help pages: the basics, inventory, vehicles and more.'),
  GamePage('settings', 'Settings', 'Settings: controls, display, sound and the rest.'),
  GamePage('game', 'Save and load', 'The Game page: save, load and new game.'),
  GamePage('shop', 'Shops and wardrobe', 'Clothes shops and the wardrobe: item names, prices and buttons.'),
  GamePage('wheel', 'Weapon wheel', 'The weapon and item wheel: its tabs and the chosen weapon.'),
  GamePage('photo', 'Photo mode', 'The photo mode panel: its settings and what they do.'),
  GamePage('wasted', 'Wasted and Busted', 'The big word when you die or are caught, and the reason under it.'),
  GamePage('failed', 'Mission failed', 'The mission failed screen: why, and its buttons.'),
  GamePage('alert', 'Game alerts', 'Game messages such as "controller disconnected".'),
  GamePage('tabs', 'Tab names', 'The row of tabs at the top of each page.'),
  GamePage('buttons', 'Buttons', 'The button list on each page, each word beside its button.'),
];

/// Pages whose big words use the title font (and the rest of their text the reason-and-buttons font).
const bigScreens = {'wasted', 'failed'};

/// A whole-screen read: lines with their boxes (fractions of the frame, origin top-left) and colours.
class ScreenText {
  const ScreenText(this.lines, this.boxes, [this.tones = const []]);
  final List<String> lines;
  final List<List<double>> boxes;

  /// Per line [background, text colour, solid plate 1/0, …] as 0xRRGGBB (-1 unknown), when the reader sampled them.
  final List<List<int>> tones;
}

/// Cyrillic and Greek letters the reader returns for Latin ones that look the same ("MАР") back to Latin, case kept.
String latin(String s) {
  const m = {
    'А': 'A', 'В': 'B', 'Е': 'E', 'К': 'K', 'М': 'M', 'Н': 'H', 'О': 'O', 'Р': 'P', 'С': 'C', 'Т': 'T', 'Х': 'X', 'У': 'Y', 'І': 'I',
    'а': 'a', 'е': 'e', 'о': 'o', 'р': 'p', 'с': 'c', 'х': 'x', 'у': 'y', 'і': 'i', 'Α': 'A', 'Β': 'B', 'Ε': 'E', 'Κ': 'K', 'Μ': 'M', 'Ο': 'O', 'Ρ': 'P', 'Τ': 'T',
  };
  return s.split('').map((c) => m[c] ?? c).join();
}

/// Letters only, lower case, the reader's usual swaps undone ("МАР" in Cyrillic, "PR05RESS", "$hipment").
String norm(String s) {
  const swap = {
    'а': 'a', 'в': 'b', 'е': 'e', 'к': 'k', 'м': 'm', 'н': 'h', 'о': 'o', 'р': 'p', 'с': 'c', 'т': 't', 'у': 'y', 'х': 'x', 'і': 'i',
    '0': 'o', '1': 'l', '5': 's', '\$': 's', '|': 'l', '€': 'e', '£': 'e',
  };
  final b = StringBuffer();
  for (final ch in s.toLowerCase().split('')) {
    final c = swap[ch] ?? ch;
    if (RegExp(r'[a-z]').hasMatch(c)) {
      b.write(c);
    } else if (c == ' ' || c == '&' || c == '-' || c == '/') {
      b.write(' ');
    }
  }
  return b.toString().replaceAll(RegExp(r'\s+'), ' ').trim();
}

int _dist(String a, String b) {
  if (a == b) return 0;
  var prev = List<int>.generate(b.length + 1, (i) => i);
  for (var i = 1; i <= a.length; i++) {
    final cur = [i, ...List<int>.filled(b.length, 0)];
    for (var j = 1; j <= b.length; j++) {
      cur[j] = [prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (a[i - 1] == b[j - 1] ? 0 : 1)].reduce((x, y) => x < y ? x : y);
    }
    prev = cur;
  }
  return prev[b.length];
}

/// [line] says [cue] (both normalised), allowing a letter wrong in every four or five.
bool says(String line, String cue) {
  if (line.contains(cue)) return true;
  final allow = cue.length ~/ 5;
  if (allow == 0) return false;
  if ((line.length - cue.length).abs() <= allow && _dist(line, cue) <= allow) return true;
  // The cue inside a longer line: compare it with the same number of words.
  final lw = line.split(' '), cw = cue.split(' ').length;
  for (var i = 0; i + cw <= lw.length; i++) {
    final part = lw.sublist(i, i + cw).join(' ');
    if ((part.length - cue.length).abs() <= allow && _dist(part, cue) <= allow) return true;
  }
  return false;
}

/// The game's pink (the chosen tab, the map's selection).
bool isPink(int rgb) {
  if (rgb < 0) return false;
  final r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
  return r > 170 && b > 100 && r - g > 45;
}

class _Line {
  _Line(this.n, this.text, this.box, this.ink);
  final int n;
  final String text;
  final List<double> box;
  final int ink;
  double get x => box[0];
  double get y => box[1];
  double get cx => box[0] + box[2] / 2;
  double get cy => box[1] + box[3] / 2;
}

/// Which page [s] shows, or null during play.
String? detectPage(ScreenText s) {
  final ls = [
    for (var n = 0; n < s.lines.length; n++)
      if (n < s.boxes.length) _Line(n, norm(s.lines[n]), s.boxes[n], n < s.tones.length && s.tones[n].length > 1 ? s.tones[n][1] : -1),
  ].where((l) => l.text.isNotEmpty).toList();
  if (ls.isEmpty) return null;
  int count(Iterable<String> cues, [bool Function(_Line)? where]) =>
      cues.where((c) => ls.any((l) => (where == null || where(l)) && says(l.text, c))).length;
  bool alone(String cue, {double minH = 0.05}) =>
      ls.any((l) => l.box[3] >= minH && l.cx > 0.25 && l.cx < 0.75 && _dist(l.text, cue) <= cue.length ~/ 5);

  // Big words over the picture: nothing else on screen reads like them.
  if (alone('wasted') || alone('busted')) return 'wasted';
  if (ls.any((l) => says(l.text, 'mission failed'))) return 'failed';
  if (ls.any((l) => ['controller disconnected', 'reconnect the controller', 'reconnect your controller', 'wireless controller'].any((c) => says(l.text, c)))) {
    return 'alert';
  }

  bool top(_Line l) => l.y < 0.12;
  if (ls.any((l) => top(l) && l.text == 'settings') && count(['control scheme', 'controller', 'gameplay', 'display', 'camera', 'audio'], top) >= 2) {
    return 'settings';
  }
  if (count(['save game', 'load game', 'new game']) >= 2) return 'game';
  // Pages titled in the top-left corner: "GAME / LOAD", "PROGRESS / STATS", "HELP".
  final corner = ls.where((l) => top(l) && l.x < 0.1).map((l) => l.text).join(' ');
  if (corner.startsWith('game') && (corner.contains('load') || corner.contains('save'))) return 'game';
  if (corner.startsWith('progress')) return 'progress';
  if (corner.startsWith('help')) return 'help';
  // The first pause page: its six items, one under the other on the left.
  bool left(_Line l) => l.x < 0.4;
  if (count(['map', 'game', 'store', 'help', 'photo studio', 'settings'].map((c) => c), left) >= 4 &&
      ls.where((l) => left(l) && ['map', 'game', 'store', 'help', 'photo studio', 'settings'].any((c) => l.text.endsWith(c))).length >= 4) {
    return 'pause';
  }
  if (count(['hide ui', 'save photo', 'reset camera', 'restore default']) >= 2) return 'photo';
  if (count(['weapons', 'items'], top) == 2 || ls.any((l) => l.text == 'in hand' && l.cx > 0.3 && l.cx < 0.7)) return 'wheel';
  if (count(['wardrobe', 'outfits in trunk', 'buy an outfit', 'buy wear', 'will remove outfit heat']) >= 1) return 'shop';

  // The tabbed pages (Jason & Lucia, Map, Brief, Progress): the tab bar along the top, the chosen tab in pink.
  final tabWords = ['jason lucia', 'map', 'brief', 'progress'];
  final tabs = ls.where((l) => top(l) && tabWords.any((w) => says(l.text, w))).toList();
  final mapButtons = count(['recenter', 'set destination', 'add marker', 'd view']);
  if (count(['criminal profile', 'pocket cash', 'body shape', 'nutrition', 'calories', 'body fat', 'well rested']) >= 2) return 'people';
  if (tabs.length >= 2 || tabs.any((l) => tabWords.where((w) => says(l.text, w)).length >= 2)) {
    for (final t in tabs.where((t) => isPink(t.ink))) {
      if (says(t.text, 'brief')) return 'brief';
      if (says(t.text, 'progress')) return 'progress';
      if (says(t.text, 'map')) return 'map';
      if (says(t.text, 'jason lucia')) return 'people';
    }
    if (mapButtons >= 1) return 'map';
    // A mission card or place names with the tab bar and no colours to go by: the map (Brief and Progress need the colour).
    return 'map';
  }
  if (mapButtons >= 2) return 'map';
  return null;
}

/// What a line on a page is: its tab bar ('tabs'), its button list ('buttons') or the page itself ('text').
String lineRole(String text, List<double> box) {
  final t = norm(text);
  if (box[1] < 0.12 && ['jason lucia', 'map', 'brief', 'progress', 'weapons', 'items', 'control scheme', 'controller', 'gameplay', 'display', 'camera', 'audio',
        'general', 'jason', 'lucia', 'basics', 'inventory', 'vehicles', 'wanted heat', 'combat movemen']
      .any((w) => says(t, w))) {
    return 'tabs';
  }
  const buttons = ['recenter', 'd view', 'add marker', 'set destination', 'exit', 'back', 'select', 'zoom', 'move', 'angle', 'hide ui', 'reset camera', 'restore default',
      'save photo', 'wear', 'buy wear', 'remove from trunk', 'continue', 'retry', 'skip', 'quit', 'confirm', 'cancel', 'delete', 'load', 'overwrite'];
  if (box[0] > 0.6 && box[1] > 0.45 && t.split(' ').length <= 4 && buttons.any((w) => says(t, w))) return 'buttons';
  return 'text';
}

/// Keeps the page steady: a page shows at once, and ends only after two reads without it (a frame with a
/// half-drawn menu doesn't drop it).
class PageTracker {
  String? page;
  int _misses = 0;

  /// Feeds one read; true when [page] changed.
  bool feed(ScreenText s) {
    final p = detectPage(s);
    if (p != null) {
      _misses = 0;
      if (p == page) return false;
      page = p;
      return true;
    }
    if (page == null) return false;
    if (++_misses < 2) return false;
    page = null;
    return true;
  }

  void reset() {
    page = null;
    _misses = 0;
  }
}

/// The big word's Arabic, as a player would say it: "WASTED" → «انتهى أمرك», "BUSTED" → «قُبض عليك»; null for others.
String? bigWord(String english) => switch (norm(latin(english))) {
      'wasted' => 'انتهى أمرك',
      'busted' => 'قُبض عليك',
      _ => null,
    };

/// Where the big word's Arabic starts when a line right under the English big word has no Arabic of its own (it
/// would hide that English): under that line. Null: straight under the big word.
double? _belowTitle(ScreenText s, int title, ({String text, String? marked})? Function(String) translate) {
  final t = s.boxes[title];
  double? below;
  for (var i = 0; i < s.lines.length && i < s.boxes.length; i++) {
    final b = s.boxes[i];
    final under = b[1] >= t[1] + t[3] - 0.005 && b[1] < t[1] + t[3] + t[3] * 0.9;
    final across = b[0] < t[0] + t[2] && b[0] + b[2] > t[0];
    if (i != title && under && across && translate(latin(s.lines[i].trim())) == null) below = b[1] + b[3];
  }
  return below;
}

/// The TV items for page [page]: each line's Arabic in place of its English (on a plate in the game's colours), the
/// parts of a row split at button icons spread over the row. [translate] gives a line's Arabic (and its keyword
/// colours), or null when the package has none. Lines whose role is in [off] ('tabs', 'buttons') are left alone.
/// On the big screens (Wasted, Mission failed) the tallest line is the title, in [titleFont]; the rest in [bodyFont].
List<Map<String, Object>> pageItems(ScreenText s, String page, ({String text, String? marked})? Function(String english) translate,
    {Set<String> off = const {}, String titleFont = 'ruqaa', String bodyFont = 'tajawal'}) {
  final n = s.lines.length < s.boxes.length ? s.lines.length : s.boxes.length;
  final big = bigScreens.contains(page);
  var title = -1;
  if (big) {
    for (var i = 0; i < n; i++) {
      if (title < 0 || s.boxes[i][3] > s.boxes[title][3]) title = i;
    }
  }
  final items = <Map<String, Object>>[];
  Map<String, Object> look(({String text, String? marked}) t, List<double> b, int lines, int i) {
    final tone = i < s.tones.length ? s.tones[i] : const <int>[];
    return {
      'text': t.text,
      'marked': ?t.marked,
      'x': b[0], 'y': b[1], 'w': b[2], 'h': b[3], 'lines': lines,
      'kind': 'page',
      if (tone.isNotEmpty && hexColor(tone[0]) != null) 'bg': hexColor(tone[0])!,
      if (tone.length > 1 && hexColor(tone[1]) != null) 'fg': hexColor(tone[1])!,
      if (tone.length > 2) 'solid': tone[2] == 1,
    };
  }

  // Prose first: the game keeps a paragraph (or a help page's few paragraphs) as one entry, so its rows are looked up
  // together — all of them, then each paragraph; rows nothing matched go on alone below.
  final done = <int>{};
  if (!big) {
    for (final group in textBlocks(s)) {
      String text(List<List<int>> ps) => ps.expand((r) => r).map((i) => latin(s.lines[i].trim())).join(' ');
      for (final ps in [group, if (group.length > 1) ...group.map((p) => [p])]) {
        final ids = ps.expand((r) => r).toList();
        if (ids.any(done.contains) || ps.fold<int>(0, (a, p) => a + _rows(s, p).length) < 2) continue;
        final t = translate(text(ps));
        if (t == null) continue;
        done.addAll(ids);
        items.add(look(t, _union([for (final i in ids) s.boxes[i]]), ps.fold<int>(0, (a, p) => a + _rows(s, p).length), ids.first));
      }
    }
  }
  for (var i = 0; i < n && items.length < 60; i++) {
    if (done.contains(i)) continue;
    final b = s.boxes[i];
    final role = lineRole(s.lines[i], b);
    if (role != 'text' && off.contains(role)) continue;
    // The whole line first ("JASON & LUCIA": "&" is no button icon), then the parts between button icons.
    final whole = translate(latin(s.lines[i].trim()));
    final parts = whole != null ? [s.lines[i].trim()] : glyphParts(s.lines[i]);
    final total = parts.fold<int>(0, (a, p) => a + p.length + 1);
    var at = 0;
    for (final part in parts.isEmpty ? [s.lines[i].trim()] : parts) {
      // Where this part sits in the row, by its share of the letters.
      final x = b[0] + b[2] * at / (total == 0 ? 1 : total), w = b[2] * (part.length + 1) / (total == 0 ? 1 : total);
      at += part.length + 1;
      final word = i == title ? bigWord(part) : null;
      final t = word != null ? (text: word, marked: null) : parts.length == 1 && whole != null ? whole : translate(latin(part));
      if (t == null) continue;
      final tone = i < s.tones.length ? s.tones[i] : const <int>[];
      items.add({
        'text': t.text,
        'marked': ?t.marked,
        'x': x, 'y': b[1], 'w': parts.length > 1 ? w : b[2], 'h': b[3], 'lines': 1,
        'kind': 'page',
        if (tone.isNotEmpty && hexColor(tone[0]) != null) 'bg': hexColor(tone[0])!,
        if (tone.length > 1 && hexColor(tone[1]) != null) 'fg': hexColor(tone[1])!,
        if (tone.length > 2) 'solid': tone[2] == 1,
        if (big) 'font': i == title ? titleFont : bodyFont,
        if (i == title) 'role': 'title',
        if (i == title) 'below': ?_belowTitle(s, title, translate),
      });
    }
  }
  // Rows of one long entry each found alone (the package matches a part of a long line) bring the same Arabic: once,
  // over all of them.
  final out = <Map<String, Object>>[];
  for (final it in items) {
    // Only rows one under the other, in one column: the same words elsewhere (a title and its list item, a page
    // title and a button) stay apart.
    bool under(Map<String, Object> o) {
      final ox = o['x'] as double, ow = o['w'] as double, oy = o['y'] as double, oh = o['h'] as double;
      final ix = it['x'] as double, iw = it['w'] as double, iy = it['y'] as double, ih = it['h'] as double;
      final row = (oh / (o['lines'] as int)) > ih ? oh / (o['lines'] as int) : ih;
      final aligned = (ox - ix).abs() < 0.02 || (ox + ow - ix - iw).abs() < 0.02;
      final gap = iy > oy ? iy - (oy + oh) : oy - (iy + ih);
      return aligned && gap < row * 2.6;
    }
    final same = it['role'] == null ? out.where((o) => o['role'] == null && o['text'] == it['text'] && under(o)).firstOrNull : null;
    if (same == null) {
      out.add(it);
      continue;
    }
    final u = _union([
      [same['x'] as double, same['y'] as double, same['w'] as double, same['h'] as double],
      [it['x'] as double, it['y'] as double, it['w'] as double, it['h'] as double],
    ]);
    same..['x'] = u[0]..['y'] = u[1]..['w'] = u[2]..['h'] = u[3]..['lines'] = (same['lines'] as int) + (it['lines'] as int);
  }
  return out;
}

List<double> _union(List<List<double>> bs) {
  var l = 1.0, t = 1.0, r = 0.0, b = 0.0;
  for (final x in bs) {
    l = x[0] < l ? x[0] : l;
    t = x[1] < t ? x[1] : t;
    r = x[0] + x[2] > r ? x[0] + x[2] : r;
    b = x[1] + x[3] > b ? x[1] + x[3] : b;
  }
  return [l, t, r - l, b - t];
}

/// The rows of a paragraph (its lines, a row split by an icon counting once).
List<List<int>> _rows(ScreenText s, List<int> para) {
  final rows = <List<int>>[];
  for (final i in para) {
    final b = s.boxes[i];
    final row = rows.where((r) => (s.boxes[r.first][1] + s.boxes[r.first][3] / 2 - (b[1] + b[3] / 2)).abs() < b[3] * 0.5).firstOrNull;
    row == null ? rows.add([i]) : row.add(i);
  }
  return rows;
}

/// Prose on a page, as the game keeps it: groups (one entry) of paragraphs, each paragraph's lines in reading order.
/// A paragraph's rows sit at one left edge with little space between; a row an icon splits is read as two pieces
/// side by side; a group's paragraphs share the edge, a blank line apart. Only text with small letters (no tab bars,
/// titles or lists of short items).
List<List<List<int>>> textBlocks(ScreenText s) {
  final n = s.lines.length < s.boxes.length ? s.lines.length : s.boxes.length;
  final lower = RegExp('[a-z]');
  final ids = [for (var i = 0; i < n; i++) if (lower.hasMatch(s.lines[i]) && lineRole(s.lines[i], s.boxes[i]) == 'text') i];
  // Rows: pieces at one height, close side by side.
  final rows = <List<int>>[];
  for (final i in ids..sort((a, b) => s.boxes[a][1].compareTo(s.boxes[b][1]))) {
    final b = s.boxes[i];
    final row = rows.where((r) {
      final u = _union([for (final j in r) s.boxes[j]]);
      final gap = (b[0] > u[0] ? b[0] - (u[0] + u[2]) : u[0] - (b[0] + b[2]));
      return (u[1] + u[3] / 2 - (b[1] + b[3] / 2)).abs() < b[3] * 0.5 && gap < 0.06;
    }).firstOrNull;
    row == null ? rows.add([i]) : row.add(i);
  }
  for (final r in rows) {
    r.sort((a, b) => s.boxes[a][0].compareTo(s.boxes[b][0]));
  }
  rows.sort((a, b) => _union([for (final j in a) s.boxes[j]])[1].compareTo(_union([for (final j in b) s.boxes[j]])[1]));
  // Paragraphs, then groups.
  final groups = <List<List<int>>>[];
  final lastRow = <List<int>>[];
  final left = <double>[];
  for (final r in rows) {
    final u = _union([for (final j in r) s.boxes[j]]);
    var placed = false;
    for (var g = groups.length - 1; g >= 0 && !placed; g--) {
      final p = _union([for (final j in lastRow[g]) s.boxes[j]]);
      final h = p[3] > u[3] ? p[3] : u[3];
      // The same left edge, or a little right of it (an icon at the row's start); about the same size (an icon in
      // the row makes it read taller).
      final dx = u[0] - left[g];
      if (dx < -0.015 || dx > 0.015 + h * 1.6 || u[3] > p[3] * 1.8 || p[3] > u[3] * 1.8) continue;
      final gap = u[1] - (p[1] + p[3]);
      if (gap < -h * 0.3) continue;
      if (gap < h * 0.8) {
        groups[g].last.addAll(r);
      } else if (gap < h * 2.6 && groups[g].expand((x) => x).length >= 2 && _rows(s, groups[g].expand((x) => x).toList()).length >= 2) {
        groups[g].add([...r]);
      } else {
        continue;
      }
      lastRow[g] = r;
      placed = true;
    }
    if (!placed) {
      groups.add([[...r]]);
      lastRow.add(r);
      left.add(u[0]);
    }
  }
  return groups;
}
