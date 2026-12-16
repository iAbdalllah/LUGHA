/// "Game style" display: what kind of game text a read line is, so the TV can draw its Arabic in a matching style
/// (a subtitle with the speaker in the game's colour, an objective in a frame, a copy of a hint box, a label beside a
/// button prompt), and the game's colours as the TV wants them.
library;

/// The kinds the TV knows: 'subtitle', 'objective', 'box', 'prompt', 'message', 'plain'.
///
/// [box]: the English as [x, y, w, h] (fractions of the screen, origin top-left). [tone]: the colours the reader
/// sampled, [background, text, solid plate 1/0, speaker name] (0xRRGGBB, -1 unknown). [dialogueArea]: the line came
/// from the subtitle reading area.
///
/// [scene]: where the package says the line appears; 'social' lines are the phone's messages and posts ('message').
String elementKind({required String english, required List<double> box, List<int>? tone, required bool dialogueArea, String? speaker, String? scene}) {
  if (scene == 'social') return 'message';
  final words = english.trim().split(RegExp(r'\s+')).where((w) => w.isNotEmpty).toList();
  final letters = english.replaceAll(RegExp('[^A-Za-z]'), '');
  final upper = letters.replaceAll(RegExp('[^A-Z]'), '').length;
  final cx = box[0] + box[2] / 2, bottom = box[1] + box[3];
  // "Tip: …" in the hint card at the top left is not somebody called Tip.
  if (speaker != null && (dialogueArea || box[1] > 0.6)) return 'subtitle';
  // "RECENTER", "TAKE AMMO PACK (0/3)", "REMOVE DESTINATION": a short all-capitals label next to a button.
  if (letters.length >= 3 && upper * 10 >= letters.length * 9 && words.length <= 5) return 'prompt';
  // Centred in the game's subtitle band (80–93.5% of the height): spoken, even when the speaker's name was not read (a
  // short line then looked like an objective) or the picture behind it was plain enough to pass for a box.
  final cy = box[1] + box[3] / 2;
  if (dialogueArea && cy > 0.8 && cy < 0.935 && (cx - 0.5).abs() < 0.2) return 'subtitle';
  // A hint, card or menu box: the game drew a solid plate behind the text.
  if (tone != null && tone.length > 2 && tone[2] == 1 && tone[0] >= 0) return 'box';
  // "Get in Brian's truck", "Follow Brian": a short line low and centred, outside the subtitle band.
  if (bottom > 0.9 && (cx - 0.5).abs() < 0.2 && words.length <= 9) return 'objective';
  if (dialogueArea && box[1] > 0.6) return 'subtitle';
  return 'plain';
}

/// One letter or digit on its own in the subtitle area (the small map's "N", a letter on a sign): never a subtitle,
/// and it must not stretch the box of one.
bool isSpeck(String line) => line.replaceAll(RegExp(r'[^A-Za-z0-9]'), '').length < 2;

/// A subtitle area's lines without what was caught beside the subtitle (a button label, a sign): when some lines are
/// centred, only those over the middle of the screen. [lines] are positions in [boxes].
List<int> centredLines(List<int> lines, List<List<double>> boxes) {
  bool mid(int n) => (boxes[n][0] + boxes[n][2] / 2 - 0.5).abs() < 0.2;
  final m = lines.where(mid).toList();
  return m.isEmpty ? lines : m;
}

/// 0xRRGGBB → "#RRGGBB"; null for unknown (-1).
String? hexColor(int? c) => c == null || c < 0 ? null : '#${c.toRadixString(16).padLeft(6, '0').toUpperCase()}';

/// The game-style fields of one TV item, from the first line's sampled colours.
Map<String, Object> gameFields(String kind, List<int>? tone) => {
      'kind': kind,
      if (tone != null && tone.isNotEmpty && hexColor(tone[0]) != null) 'bg': hexColor(tone[0])!,
      if (tone != null && tone.length > 1 && hexColor(tone[1]) != null) 'fg': hexColor(tone[1])!,
      if (tone != null && tone.length > 2) 'solid': tone[2] == 1,
      if (tone != null && tone.length > 3 && hexColor(tone[3]) != null) 'name_color': hexColor(tone[3])!,
    };
