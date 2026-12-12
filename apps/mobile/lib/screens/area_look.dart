// One reading area's text look and line behaviour, with a live sample. The same options reach the TV (AreaStyle).
import 'package:flutter/material.dart';

import '../display.dart';
import '../l10n.dart';

Color _c(String hex) => Color(int.parse('FF${hex.substring(1)}', radix: 16));

/// A sample of the area's Arabic as the TV draws it, over a game-like picture, beside the English it replaces.
class AreaSample extends StatelessWidget {
  const AreaSample({super.key, required this.area, required this.plate, required this.plateOpacity});
  final ReadingArea area;

  /// The general box colour and opacity (used when the area sets none).
  final String plate;
  final double plateOpacity;

  @override
  Widget build(BuildContext context) {
    final a = area;
    final look = a.look == 'auto' ? 'box' : a.look;
    return AspectRatio(
      aspectRatio: 16 / 9,
      child: LayoutBuilder(builder: (context, box) {
        // Zoomed in 2× around the area, so the sample reads on a phone. Fractions of the picture → of the preview.
        const zoom = 2.0;
        final cx = a.x + a.w / 2, cy = a.y + a.h / 2;
        double zx(double f) => (f - cx) * zoom + 0.5;
        double zy(double f) => (f - cy) * zoom + 0.5;
        final k = box.maxHeight * zoom / 1080; // the player's px values are for a 1080p picture
        final px = a.sizePx != null ? a.sizePx! * k : (a.matchGame ? 30 * k : 32 * k * a.font);
        final plateC = _c(a.bg ?? (look == 'card' ? '#14161B' : plate));
        final opacity = a.opacity ?? (look == 'card' ? 0.91 : plateOpacity);
        final light = plateC.computeLuminance() > 0.5;
        final fg = a.fg != null ? _c(a.fg!) : (look == 'box' && light ? const Color(0xFF121217) : Colors.white);
        final family = a.typeface.isEmpty ? null : a.typeface;
        TextStyle style(Color colour, {Paint? fill}) => TextStyle(
              fontFamily: family,
              fontSize: px,
              height: a.spacing,
              fontWeight: a.bold ? FontWeight.w600 : FontWeight.w400,
              color: fill == null ? colour : null,
              foreground: fill,
              shadows: [
                if (a.shadow) Shadow(blurRadius: px * 0.16, offset: Offset(px * 0.05, px * 0.07), color: Colors.black87),
                if (look == 'subtitle' && !a.shadow) Shadow(blurRadius: px * 0.18, color: Colors.black),
              ],
            );
        const sample = 'هذا نص تجريبي لمعاينة شكل الترجمة';
        final keyword = a.keys ? const Color(0xFFFFA24A) : fg;
        Widget text(Color colour, {Paint? fill, bool spans = true}) => Text.rich(
              TextSpan(children: [
                TextSpan(text: 'هذا نص ', style: style(colour, fill: fill)),
                TextSpan(text: 'تجريبي', style: style(spans ? keyword : colour, fill: fill)),
                TextSpan(text: sample.substring('هذا نص تجريبي'.length), style: style(colour, fill: fill)),
              ]),
              textAlign: switch (a.align) { 'right' => TextAlign.right, 'left' => TextAlign.left, _ => TextAlign.center },
              textDirection: TextDirection.rtl,
            );
        final body = look == 'outline' && a.strokeW > 0
            ? Stack(children: [
                text(Colors.transparent,
                    spans: false,
                    fill: Paint()
                      ..style = PaintingStyle.stroke
                      ..strokeWidth = a.strokeW * 2 * (px / 30).clamp(0.6, 3)
                      ..strokeJoin = StrokeJoin.round
                      ..color = _c(a.stroke)),
                text(fg),
              ])
            : text(fg);
        final pad = a.pad != null ? a.pad! * k : px * 0.28 * a.boxH;
        final card = Container(
          padding: EdgeInsets.symmetric(horizontal: a.pad != null ? a.pad! * 1.6 * k : px * 0.5, vertical: pad),
          decoration: look == 'box' || look == 'card'
              ? BoxDecoration(
                  color: plateC.withValues(alpha: opacity),
                  borderRadius: BorderRadius.circular(a.radius != null ? a.radius! * k : px * (look == 'card' ? 0.22 : 0.3)),
                  border: Border(right: a.accent != null ? BorderSide(color: _c(a.accent!), width: (px * 0.14).clamp(3, 12)) : BorderSide.none),
                )
              : null,
          child: body,
        );
        // Where it goes: over the reading area's bottom line, or the custom box.
        final custom = a.place == 'custom';
        final left = zx(custom ? a.tx : a.x) * box.maxWidth, width = (custom ? a.tw : a.w) * zoom * box.maxWidth;
        final bottom = (1 - zy(custom ? a.ty + a.th : a.y + a.h)) * box.maxHeight;
        return ClipRRect(
          borderRadius: BorderRadius.circular(8),
          child: Stack(children: [
            // A dusky game-like picture, so outlines, shadows and box opacity read as they would on the TV.
            const Positioned.fill(
              child: DecoratedBox(
                decoration: BoxDecoration(
                  gradient: LinearGradient(begin: Alignment.topCenter, end: Alignment.bottomCenter, colors: [Color(0xFF5B7FA6), Color(0xFFE59A6B), Color(0xFF3A2C3A)]),
                ),
              ),
            ),
            Positioned(
              left: zx(a.x) * box.maxWidth, top: zy(a.y) * box.maxHeight, width: a.w * zoom * box.maxWidth, height: a.h * zoom * box.maxHeight,
              child: DecoratedBox(decoration: BoxDecoration(border: Border.all(color: Colors.amber.withValues(alpha: 0.7), width: 1.2))),
            ),
            Positioned(
              left: left, width: width, bottom: bottom.clamp(0, box.maxHeight),
              child: Align(
                alignment: switch (a.align) { 'right' => Alignment.bottomRight, 'left' => Alignment.bottomLeft, _ => Alignment.bottomCenter },
                child: ConstrainedBox(constraints: BoxConstraints(minWidth: a.minBox ? width * 0.9 : 0), child: card),
              ),
            ),
          ]),
        );
      }),
    );
  }
}

/// The text look and line behaviour controls for one area.
class AreaLook extends StatelessWidget {
  const AreaLook({super.key, required this.area, required this.onChanged, required this.plate, required this.plateOpacity});
  final ReadingArea area;
  final ValueChanged<ReadingArea> onChanged;
  final String plate;
  final double plateOpacity;

  static const fonts = [('', 'App font'), ('naskh', 'Noto Naskh'), ('kufi', 'Noto Kufi'), ('cairo', 'Cairo'), ('tajawal', 'Tajawal'), ('amiri', 'Amiri'), ('ruqaa', 'Aref Ruqaa')];

  @override
  Widget build(BuildContext context) {
    final a = area;
    final t = Theme.of(context).textTheme;
    Widget label(String s) => Padding(padding: const EdgeInsets.only(top: 10, bottom: 2), child: Text(L.t(s), style: t.labelLarge));
    Widget toggle(String s, bool v, ReadingArea Function(bool) set, {String? help}) => SwitchListTile(
          contentPadding: EdgeInsets.zero,
          dense: true,
          title: Text(L.t(s)),
          subtitle: help == null ? null : Text(L.t(help)),
          value: v,
          onChanged: (n) => onChanged(set(n)),
        );
    // A slider with an "automatic" state (null): the value shows greyed and the reset chip brings automatic back.
    Widget slider(String s, double? v, double auto, double min, double max, String Function(double) shown, ReadingArea Function(double?) set, {int? divisions}) =>
        Row(children: [
          SizedBox(width: 110, child: Text(L.t(s))),
          Expanded(
            child: Opacity(
              opacity: v == null ? 0.45 : 1,
              child: Slider(value: (v ?? auto).clamp(min, max), min: min, max: max, divisions: divisions, onChanged: (n) => onChanged(set(n))),
            ),
          ),
          SizedBox(
            width: 62,
            child: v == null
                ? Text(L.t('Auto'), style: t.bodySmall)
                : InkWell(onTap: () => onChanged(set(null)), child: Text('${shown(v)} ↺', textDirection: TextDirection.ltr, style: t.bodySmall)),
          ),
        ]);
    Widget swatches(String s, String? current, List<String?> options, ReadingArea Function(String?) set) => Row(children: [
          SizedBox(width: 110, child: Text(L.t(s))),
          Expanded(
            child: Wrap(spacing: 6, runSpacing: 6, children: [
              for (final hex in options)
                GestureDetector(
                  onTap: () => onChanged(set(hex)),
                  child: Container(
                    width: 26, height: 26,
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      color: hex == null ? Colors.transparent : _c(hex),
                      border: Border.all(color: current == hex ? Theme.of(context).colorScheme.primary : Colors.grey, width: current == hex ? 3 : 1),
                    ),
                    child: hex == null ? const Icon(Icons.auto_awesome, size: 14, color: Colors.grey) : null,
                  ),
                ),
            ]),
          ),
        ]);
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      const SizedBox(height: 8),
      AreaSample(area: a, plate: plate, plateOpacity: plateOpacity),
      label('Text look'),
      Row(children: [
        SizedBox(width: 110, child: Text(L.t('Font'))),
        Expanded(
          child: DropdownButton<String>(
            isExpanded: true,
            value: a.typeface,
            items: [
              for (final (id, name) in fonts)
                DropdownMenuItem(value: id, child: Text(id.isEmpty ? L.t(name) : '$name — نص عربي', style: TextStyle(fontFamily: id.isEmpty ? null : id))),
            ],
            onChanged: (v) => onChanged(a.copyWith(typeface: v ?? '')),
          ),
        ),
      ]),
      toggle('Bold', a.bold, (v) => a.copyWith(bold: v)),
      toggle("Match the game's text size", a.matchGame, (v) => a.copyWith(matchGame: v, clearSizePx: v)),
      if (!a.matchGame)
        slider('Size (px at 1080p)', a.sizePx, 32 * a.font, 12, 80, (v) => '${v.round()} px', (v) => v == null ? a.copyWith(clearSizePx: true) : a.copyWith(sizePx: v.roundToDouble())),
      slider('Line spacing', a.spacing == 1.1 ? null : a.spacing, 1.1, 0.8, 2.2, (v) => v.toStringAsFixed(2), (v) => a.copyWith(spacing: v ?? 1.1)),
      swatches('Text colour', a.fg, const [null, '#FFFFFF', '#FFE45C', '#E9B44C', '#7FD3FF', '#121217'], (v) => v == null ? a.copyWith(clearFg: true) : a.copyWith(fg: v)),
      toggle('Colour keywords like the game', a.keys, (v) => a.copyWith(keys: v)),
      label('Box'),
      swatches('Box colour', a.bg, const [null, '#000000', '#14161B', '#1B2440', '#FFFFFF', '#E9B44C'], (v) => v == null ? a.copyWith(clearBg: true) : a.copyWith(bg: v)),
      slider('Box opacity', a.opacity, plateOpacity, 0, 1, (v) => v.toStringAsFixed(2), (v) => v == null ? a.copyWith(clearOpacity: true) : a.copyWith(opacity: v)),
      slider('Padding', a.pad, 10, 0, 40, (v) => '${v.round()}', (v) => v == null ? a.copyWith(clearPad: true) : a.copyWith(pad: v.roundToDouble())),
      slider('Corner rounding', a.radius, 10, 0, 40, (v) => '${v.round()}', (v) => v == null ? a.copyWith(clearRadius: true) : a.copyWith(radius: v.roundToDouble())),
      label('Outline and shadow'),
      Text(L.t('The outline is drawn on the "Outlined, like the game" look.'), style: t.bodySmall),
      swatches('Outline colour', a.stroke, const ['#000000', '#1B1030', '#FFFFFF', '#E9B44C'], (v) => a.copyWith(stroke: v ?? '#000000')),
      slider('Outline thickness', a.strokeW == 1.2 ? null : a.strokeW, 1.2, 0, 6, (v) => v.toStringAsFixed(1), (v) => a.copyWith(strokeW: v ?? 1.2)),
      toggle('Text shadow', a.shadow, (v) => a.copyWith(shadow: v)),
      label('How lines appear'),
      toggle("Box at least as big as the game's text", a.minBox, (v) => a.copyWith(minBox: v), help: 'The English never shows around the Arabic.'),
      toggle('Box straight away', a.early, (v) => a.copyWith(early: v), help: 'A box covers the English as soon as it appears, even before its translation is found.'),
      toggle('Lines stack up from the bottom', a.stack, (v) => a.copyWith(stack: v), help: 'Earlier lines stay above the newest one instead of being replaced.'),
      toggle('Only sure matches', a.sure, (v) => a.copyWith(sure: v), help: 'A line read with a few letters off shows nothing rather than a guess.'),
      Row(children: [
        SizedBox(width: 110, child: Text(L.t('Fade in'))),
        Expanded(
          child: DropdownButton<int>(
            isExpanded: true,
            value: a.fadeMs ?? -1,
            items: [
              DropdownMenuItem(value: -1, child: Text(L.t('Like the general setting'))),
              DropdownMenuItem(value: 0, child: Text(L.t('Off'))),
              for (final ms in const [150, 300, 600]) DropdownMenuItem(value: ms, child: Text('$ms ${L.t('ms')}')),
            ],
            onChanged: (v) => onChanged(v == null || v < 0 ? a.copyWith(clearFadeMs: true) : a.copyWith(fadeMs: v)),
          ),
        ),
      ]),
      const SizedBox(height: 8),
      OutlinedButton.icon(onPressed: () => onChanged(a.resetLook()), icon: const Icon(Icons.restart_alt), label: Text(L.t('Reset to defaults'))),
    ]);
  }
}
