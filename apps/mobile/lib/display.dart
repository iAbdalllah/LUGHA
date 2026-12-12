import 'dart:async';

/// How subtitles look and behave on the TV, and the reader's timing — the same options as the Mac and PC apps.
/// A box to read from, as fractions of the picture (origin top-left). Only text inside enabled boxes is read.
class ReadingArea {
  const ReadingArea(this.name, this.x, this.y, this.w, this.h,
      {this.enabled = true,
      this.place = 'auto',
      this.tx = 0.1,
      this.ty = 0.76,
      this.tw = 0.8,
      this.th = 0.06,
      this.valign = 'bottom',
      this.look = 'auto',
      this.align = 'center',
      this.font = 1,
      this.boxW = 1,
      this.boxH = 1,
      this.accent,
      this.typeface = '',
      this.fg,
      this.keys = true,
      this.bg,
      this.opacity,
      this.pad,
      this.radius,
      this.sizePx,
      this.matchGame = false,
      this.bold = true,
      this.spacing = 1.1,
      this.stroke = '#000000',
      this.strokeW = 1.2,
      this.shadow = false,
      this.minBox = false,
      this.early = false,
      this.stack = false,
      this.sure = false,
      this.fadeMs});
  final String name;
  final double x, y, w, h;
  final bool enabled;

  // ---- How this area's translation looks and where it goes (sent to the TV; same keys on every app) ----
  /// 'auto' (the general rules), 'over' / 'below' / 'above' the English, or 'custom' = inside tx, ty, tw, th.
  final String place;
  final double tx, ty, tw, th;

  /// Inside the custom box: 'top', 'center' or 'bottom'.
  final String valign;

  /// 'auto', 'subtitle' (text on the picture), 'box' (the general plate colour) or 'card' (dark, accent edge).
  final String look;

  /// 'center', 'right' or 'left'.
  final String align;

  /// Text size, box width and box height (padding); 1 = like the game's text.
  final double font, boxW, boxH;

  /// Accent edge colour (#RRGGBB) or null.
  final String? accent;

  // ---- Text look (all optional: null / the default keeps the look the TV picked before these existed) ----
  /// Arabic font id, as on the TV and the Mac: '' (the app's), naskh, kufi, cairo, tajawal, amiri.
  final String typeface;

  /// Text colour #RRGGBB (null: readable on its box), and whether the game's keyword colours are kept.
  final String? fg;
  final bool keys;

  /// Box colour #RRGGBB (null: the general plate colour), its opacity 0–1 (null: the general one), inner padding and
  /// corner rounding in px at 1080p (null: from the text size).
  final String? bg;
  final double? opacity, pad, radius;

  /// Text size in px at 1080p (null: [font] × the usual size). [matchGame]: as tall as the game's own text instead.
  final double? sizePx;
  final bool matchGame;
  final bool bold;

  /// Line spacing (1 = tight).
  final double spacing;

  /// Outline colour and thickness (px at 1080p) for text on the picture ('subtitle' and 'outline' looks); a soft shadow.
  final String stroke;
  final double strokeW;
  final bool shadow;

  // ---- How lines appear ----
  /// The box is at least as big as the game's text, so the English never shows around it.
  final bool minBox;

  /// A plain box goes over the English as soon as it appears, before its translation is found.
  final bool early;

  /// Lines stack up from the bottom (a new one pushes the earlier ones up) instead of replacing them.
  final bool stack;

  /// Only sure matches: a line read loosely (a few letters off) shows nothing rather than a guess.
  final bool sure;

  /// Fade-in for this area in ms (null: the general one).
  final int? fadeMs;

  /// Drawn by its own rules on the TV (not the general subtitle block).
  bool get designed => place != 'auto' || look != 'auto';

  ReadingArea copyWith({String? name, double? x, double? y, double? w, double? h, bool? enabled, String? place, double? tx, double? ty, double? tw, double? th,
          String? valign, String? look, String? align, double? font, double? boxW, double? boxH, String? accent, bool clearAccent = false,
          String? typeface, String? fg, bool clearFg = false, bool? keys, String? bg, bool clearBg = false, double? opacity, bool clearOpacity = false,
          double? pad, bool clearPad = false, double? radius, bool clearRadius = false, double? sizePx, bool clearSizePx = false, bool? matchGame,
          bool? bold, double? spacing, String? stroke, double? strokeW, bool? shadow, bool? minBox, bool? early, bool? stack, bool? sure,
          int? fadeMs, bool clearFadeMs = false}) =>
      ReadingArea(name ?? this.name, x ?? this.x, y ?? this.y, w ?? this.w, h ?? this.h,
          enabled: enabled ?? this.enabled,
          place: place ?? this.place,
          tx: tx ?? this.tx,
          ty: ty ?? this.ty,
          tw: tw ?? this.tw,
          th: th ?? this.th,
          valign: valign ?? this.valign,
          look: look ?? this.look,
          align: align ?? this.align,
          font: font ?? this.font,
          boxW: boxW ?? this.boxW,
          boxH: boxH ?? this.boxH,
          accent: clearAccent ? null : (accent ?? this.accent),
          typeface: typeface ?? this.typeface,
          fg: clearFg ? null : (fg ?? this.fg),
          keys: keys ?? this.keys,
          bg: clearBg ? null : (bg ?? this.bg),
          opacity: clearOpacity ? null : (opacity ?? this.opacity),
          pad: clearPad ? null : (pad ?? this.pad),
          radius: clearRadius ? null : (radius ?? this.radius),
          sizePx: clearSizePx ? null : (sizePx ?? this.sizePx),
          matchGame: matchGame ?? this.matchGame,
          bold: bold ?? this.bold,
          spacing: spacing ?? this.spacing,
          stroke: stroke ?? this.stroke,
          strokeW: strokeW ?? this.strokeW,
          shadow: shadow ?? this.shadow,
          minBox: minBox ?? this.minBox,
          early: early ?? this.early,
          stack: stack ?? this.stack,
          sure: sure ?? this.sure,
          fadeMs: clearFadeMs ? null : (fadeMs ?? this.fadeMs));

  /// The same area (place and reading box kept) with every look and behaviour option back to its default.
  ReadingArea resetLook() => ReadingArea(name, x, y, w, h, enabled: enabled, place: place, tx: tx, ty: ty, tw: tw, th: th, valign: valign);

  /// The look options only (to send and save); defaults left out.
  Map<String, dynamic> _look() => {
        if (typeface.isNotEmpty) 'typeface': typeface, 'fg': ?fg, if (!keys) 'keys': false, 'bg': ?bg, 'opacity': ?opacity,
        'pad': ?pad, 'radius': ?radius, 'size_px': ?sizePx, if (matchGame) 'match_game': true, if (!bold) 'bold': false,
        if (spacing != 1.1) 'spacing': spacing, if (stroke != '#000000') 'stroke': stroke, if (strokeW != 1.2) 'stroke_w': strokeW,
        if (shadow) 'shadow': true, if (minBox) 'min_box': true, if (early) 'early': true, if (stack) 'stack': true, 'fade_ms': ?fadeMs,
      };

  Map<String, dynamic> toJson() => {
        'name': name, 'x': x, 'y': y, 'w': w, 'h': h, 'enabled': enabled, 'place': place, 'tx': tx, 'ty': ty, 'tw': tw, 'th': th,
        'valign': valign, 'look': look, 'align': align, 'font': font, 'box_w': boxW, 'box_h': boxH, 'accent': ?accent,
        ..._look(), if (sure) 'sure': true,
      };

  /// The design as the TV reads it (`area` on a sub.show item).
  Map<String, dynamic> tvStyle() => {
        'name': name, 'place': place, 'valign': valign, 'look': look, 'align': align, 'font': font, 'box_w': boxW, 'box_h': boxH,
        // The reading area itself, so the TV can size and anchor the card steadily.
        'rx': x, 'ry': y, 'rw': w, 'rh': h,
        if (place == 'custom') ...{'tx': tx, 'ty': ty, 'tw': tw, 'th': th},
        'accent': ?accent,
        ..._look(),
      };

  static ReadingArea fromJson(Map<String, dynamic> j) {
    double f(String k, double d) => ((j[k] as num?)?.toDouble() ?? d).clamp(0.0, 1.0);
    double g(String k, double d, double lo, double hi) => ((j[k] as num?)?.toDouble() ?? d).clamp(lo, hi);
    String o(String k, Set<String> allowed, String d) => allowed.contains(j[k]) ? j[k] as String : d;
    return ReadingArea(j['name'] as String? ?? '', f('x', 0.1), f('y', 0.8), f('w', 0.8), f('h', 0.12),
        enabled: j['enabled'] as bool? ?? true,
        place: o('place', {'auto', 'over', 'below', 'above', 'custom'}, 'auto'),
        tx: f('tx', 0.1),
        ty: f('ty', 0.76),
        tw: f('tw', 0.8),
        th: f('th', 0.06),
        valign: o('valign', {'top', 'center', 'bottom'}, 'bottom'),
        look: o('look', {'auto', 'subtitle', 'outline', 'box', 'card'}, 'auto'),
        align: o('align', {'center', 'right', 'left'}, 'center'),
        font: g('font', 1, 0.4, 2.5),
        boxW: g('box_w', 1, 0.3, 2.5),
        boxH: g('box_h', 1, 0, 3),
        accent: hex(j['accent']),
        typeface: o('typeface', {'', 'naskh', 'kufi', 'cairo', 'tajawal', 'amiri', 'ruqaa'}, ''),
        fg: hex(j['fg']),
        keys: j['keys'] as bool? ?? true,
        bg: hex(j['bg']),
        opacity: (j['opacity'] as num?)?.toDouble().clamp(0.0, 1.0),
        pad: (j['pad'] as num?)?.toDouble().clamp(0.0, 40.0),
        radius: (j['radius'] as num?)?.toDouble().clamp(0.0, 40.0),
        sizePx: (j['size_px'] as num?)?.toDouble().clamp(12.0, 80.0),
        matchGame: j['match_game'] as bool? ?? false,
        bold: j['bold'] as bool? ?? true,
        spacing: g('spacing', 1.1, 0.8, 2.2),
        stroke: hex(j['stroke']) ?? '#000000',
        strokeW: g('stroke_w', 1.2, 0, 6),
        shadow: j['shadow'] as bool? ?? false,
        minBox: j['min_box'] as bool? ?? false,
        early: j['early'] as bool? ?? false,
        stack: j['stack'] as bool? ?? false,
        sure: j['sure'] as bool? ?? false,
        fadeMs: (j['fade_ms'] as num?)?.toInt().clamp(0, 1500));
  }

  static String? hex(Object? v) => v is String && RegExp(r'^#[0-9A-Fa-f]{6}$').hasMatch(v) ? v : null;

  /// Ready-made sets: just the subtitles, the whole picture, or subtitles plus the two kinds of game hints.
  static List<ReadingArea> preset(String kind, String Function(String) t) => switch (kind) {
        'full' => [ReadingArea(t('Full screen'), 0, 0, 1, 1)],
        'game' => [
            // Over the English subtitle on a plate, anchored to its bottom line: steady, and the English is hidden.
            // GTA VI: subtitle lines sit at 85–92% of the height (two lines), centred.
            ReadingArea(t('Subtitles'), 0.12, 0.79, 0.76, 0.145, place: 'over', look: 'box', boxH: 0.8),
            // Under the game's hint box, same left edge and width, as a dark game-style card.
            ReadingArea(t('Instructions (top left)'), 0.01, 0.12, 0.32, 0.36, place: 'below', look: 'card', align: 'left'),
            // The mission hint at the very bottom (95–99%).
            ReadingArea(t('Instructions (bottom)'), 0.18, 0.94, 0.64, 0.06,
                place: 'custom', tx: 0.10, ty: 0.765, tw: 0.80, th: 0.05, look: 'subtitle', font: 0.92, accent: '#FF3FA4'),
          ],
        _ => [ReadingArea(t('Subtitles'), 0.08, 0.72, 0.84, 0.24, place: 'over', look: 'box', boxH: 0.8)],
      };
}

class DisplayPrefs {
  const DisplayPrefs({this.display = 'over', this.plateColor = '#000000', this.history = 'off', this.readHold = true, this.fadeMs = 150, this.stableMs = 0, this.goneAfterMs = 1200, this.areas = const [],
      this.pagesOff = const {}, this.streamHeight = 720, this.screenOff = true, this.screensOff = const {}, this.titleFont = 'ruqaa', this.bodyFont = 'tajawal'});

  /// Game screens left alone (ids from game_pages.dart: 'map', 'brief', 'wasted', … and the parts 'tabs', 'buttons').
  /// The rest are translated in place while open.
  final Set<String> screensOff;

  /// Fonts for the big screens (Wasted, Busted, Mission failed): the big word, and the reason and buttons under it.
  final String titleFont;
  final String bodyFont;

  /// Game pages not translated: the groups a package labels its lines with — 'social' (phone chats and posts),
  /// 'ui' (menus, map and other screens), 'items' (names of items, vehicles and places), 'help' (hints and help).
  /// Dialogue and subtitles are always translated.
  final Set<String> pagesOff;
  static const pages = ['social', 'ui', 'items', 'help'];

  /// The TV's Arabic fonts.
  static const fonts = ['naskh', 'kufi', 'cairo', 'tajawal', 'amiri', 'ruqaa'];

  /// The PS5 picture's height: 720 (lighter on Wi‑Fi) or 1080 (reads small text better).
  final int streamHeight;

  /// Keep reading the PS5 when the phone's screen turns off or another app is open (uses more battery).
  final bool screenOff;

  /// Reading areas for the PS5 reader (empty: the usual subtitle band).
  final List<ReadingArea> areas;

  /// 'game': each kind of text (subtitle, objective, hint box, button prompt) in a style matched to the game's own, in
  /// its colours, next to the English, which stays visible; 'over': the Arabic hides the English; 'above': just above
  /// it, the English stays visible; 'history': nothing over the game, only the history panel.
  final String display;

  /// Colour of the text boxes and the history panel on the TV, #RRGGBB.
  final String plateColor;

  /// The history panel's side: history-only display always shows it (right unless left was chosen).
  String get historySide => display == 'history' && history == 'off' ? 'right' : history;

  /// Side panel with the recent dialogue on the TV: 'off', 'left' or 'right'.
  final String history;

  /// Keep a replaced line up (dimmed, above the new one) until it could be read.
  final bool readHold;
  final int fadeMs;

  /// Look a line up only once the text held this long (avoids half-drawn lines).
  final int stableMs;

  /// Clear the TV after the English has been gone this long.
  final int goneAfterMs;

  DisplayPrefs copyWith({String? display, String? plateColor, String? history, bool? readHold, int? fadeMs, int? stableMs, int? goneAfterMs, List<ReadingArea>? areas,
          Set<String>? pagesOff, int? streamHeight, bool? screenOff, Set<String>? screensOff, String? titleFont, String? bodyFont}) => DisplayPrefs(
        screensOff: screensOff ?? this.screensOff,
        titleFont: titleFont ?? this.titleFont,
        bodyFont: bodyFont ?? this.bodyFont,
        pagesOff: pagesOff ?? this.pagesOff,
        streamHeight: streamHeight ?? this.streamHeight,
        screenOff: screenOff ?? this.screenOff,
        areas: areas ?? this.areas,
        plateColor: plateColor ?? this.plateColor,
        display: display ?? this.display,
        history: history ?? this.history,
        readHold: readHold ?? this.readHold,
        fadeMs: fadeMs ?? this.fadeMs,
        stableMs: stableMs ?? this.stableMs,
        goneAfterMs: goneAfterMs ?? this.goneAfterMs,
      );

  Map<String, dynamic> toJson() => {'display': display, 'plate_color': plateColor, 'history': history, 'read_hold': readHold, 'fade_ms': fadeMs, 'stable_ms': stableMs, 'gone_after_ms': goneAfterMs,
        'areas': [for (final a in areas) a.toJson()], 'pages_off': pagesOff.toList(), 'stream_height': streamHeight, 'screen_off': screenOff,
        'screens_off': screensOff.toList(), 'title_font': titleFont, 'body_font': bodyFont};

  factory DisplayPrefs.fromJson(Map<String, dynamic> j) {
    int ms(String k, int def, int lo, int hi) => ((j[k] as num?)?.toInt() ?? def).clamp(lo, hi);
    return DisplayPrefs(
      display: const ['game', 'above', 'history'].contains(j['display']) ? j['display'] as String : 'over',
      plateColor: RegExp(r'^#[0-9A-Fa-f]{6}$').hasMatch(j['plate_color'] as String? ?? '') ? j['plate_color'] as String : '#000000',
      history: const ['left', 'right'].contains(j['history']) ? j['history'] as String : 'off',
      readHold: j['read_hold'] as bool? ?? true,
      fadeMs: ms('fade_ms', 150, 0, 1000),
      stableMs: ms('stable_ms', 0, 0, 1000),
      goneAfterMs: ms('gone_after_ms', 1200, 100, 3000),
      areas: [for (final a in (j['areas'] as List? ?? const [])) ReadingArea.fromJson(a as Map<String, dynamic>)],
      pagesOff: {for (final p in (j['pages_off'] as List? ?? const [])) if (pages.contains(p)) p as String},
      streamHeight: j['stream_height'] == 1080 ? 1080 : 720,
      screenOff: j['screen_off'] as bool? ?? true,
      screensOff: {for (final p in (j['screens_off'] as List? ?? const [])) if (p is String) p},
      titleFont: fonts.contains(j['title_font']) ? j['title_font'] as String : 'ruqaa',
      bodyFont: fonts.contains(j['body_font']) ? j['body_font'] as String : 'tajawal',
    );
  }

  /// The keys LUGHA TV reads from style.set.
  Map<String, dynamic> tvStyle() => {'display': display, 'history': historySide, 'plate_color': plateColor, 'fade_ms': fadeMs, 'read_hold': readHold};
}

/// Passes text on only after it stayed the same for [hold] (zero: at once). A different text restarts the wait.
class StableGate {
  StableGate(this.onStable);
  final void Function(List<String> lines) onStable;
  Duration hold = Duration.zero;
  Timer? _timer;
  String? _pending;

  void feed(List<String> lines) {
    final text = lines.join(' ').trim();
    if (hold == Duration.zero) {
      onStable(lines);
      return;
    }
    if (text == _pending) return; // already waiting on this text
    _pending = text;
    _timer?.cancel();
    _timer = Timer(hold, () {
      _pending = null;
      onStable(lines);
    });
  }

  void cancel() {
    _timer?.cancel();
    _pending = null;
  }
}
