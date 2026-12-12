// Home: the whole set-up at a glance (game, PS5, reading areas, TV) and one button to start translating.
import 'package:flutter/material.dart';

import '../l10n.dart';
import '../state.dart';

class HomeScreen extends StatelessWidget {
  const HomeScreen({super.key, required this.app, required this.open});
  final AppState app;

  /// Opens another tab (1 Library, 2 PS5, 3 TV, 4 Account).
  final ValueChanged<int> open;

  @override
  Widget build(BuildContext context) {
    final t = Theme.of(context).textTheme;
    final cs = Theme.of(context).colorScheme;
    final installed = {for (final p in app.loaded) p.packageId};
    final games = app.library.where((i) => installed.contains(i.package)).map((i) => i.gameTitle).toSet();
    final areas = app.display.areas.where((a) => a.enabled).map((a) => a.name).toList();
    final ps5 = app.ps5;
    final tv = app.tv;
    final ready = ps5 != null && app.loaded.isNotEmpty;

    Widget row(IconData icon, String title, String value, int tab, {bool ok = true}) => ListTile(
          contentPadding: EdgeInsets.zero,
          leading: Icon(icon, color: ok ? cs.primary : Colors.orange),
          title: Text(L.t(title), style: t.labelMedium),
          subtitle: Text(value, style: t.bodyLarge),
          trailing: const Icon(Icons.chevron_left),
          onTap: () => open(tab),
        );

    return ListView(padding: const EdgeInsets.all(16), children: [
      Row(children: [
        Text(L.t('LUGHA'), style: t.headlineMedium?.copyWith(fontWeight: FontWeight.bold)),
        const Spacer(),
        if (app.rpRunning)
          Chip(avatar: const Icon(Icons.circle, size: 10, color: Colors.greenAccent), label: Text(L.t('Translating'))),
      ]),
      const SizedBox(height: 8),
      Text(app.rpRunning ? L.t('Translating') : (ready ? L.t('Ready to translate') : L.t('A few steps before you play')),
          style: t.titleLarge?.copyWith(fontWeight: FontWeight.bold)),
      const SizedBox(height: 8),
      Card(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
          child: Column(children: [
            row(Icons.sports_esports_outlined, 'Game', games.isEmpty ? L.t('No package installed') : games.join('، '), 1, ok: games.isNotEmpty),
            const Divider(height: 1),
            row(Icons.videogame_asset_outlined, 'PS5', ps5 == null ? L.t('Not linked') : ps5.nickname, 2, ok: ps5 != null),
            const Divider(height: 1),
            row(Icons.crop_free, 'Reading areas', areas.isEmpty ? L.t('The usual subtitle band') : areas.join('، '), 2),
            const Divider(height: 1),
            row(Icons.tv_outlined, 'TV', tv == null ? L.t('Not connected') : tv.tv.name, 3, ok: tv != null),
          ]),
        ),
      ),
      const SizedBox(height: 16),
      SizedBox(
        height: 60,
        child: FilledButton.icon(
          key: const Key('home-start'),
          style: FilledButton.styleFrom(
            backgroundColor: app.rpRunning ? Colors.redAccent : cs.primary,
            textStyle: t.titleLarge?.copyWith(fontWeight: FontWeight.bold),
            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(30)),
          ),
          onPressed: !ready ? null : (app.rpRunning ? app.stopRemotePlay : app.startRemotePlay),
          icon: Icon(app.rpRunning ? Icons.stop_rounded : Icons.play_arrow_rounded, size: 30),
          label: Text(app.rpRunning ? L.t('Stop') : L.t('Start translating')),
        ),
      ),
      if (app.rpStatus.isNotEmpty) Padding(padding: const EdgeInsets.only(top: 10), child: Text(app.rpStatus, textAlign: TextAlign.center)),
      if (!ready)
        Padding(
          padding: const EdgeInsets.only(top: 10),
          child: Text(ps5 == null ? L.t('Link your PS5 in the PS5 tab first.') : L.t('Install a game package in the Library first.'),
              textAlign: TextAlign.center, style: const TextStyle(color: Colors.orange)),
        ),
      if (ready && tv == null)
        Padding(
          padding: const EdgeInsets.only(top: 10),
          child: Text(L.t('Connect a LUGHA TV first (TV tab) to see the Arabic on the TV.'), textAlign: TextAlign.center, style: const TextStyle(color: Colors.orange)),
        ),
      if (app.rpRunning) Padding(padding: const EdgeInsets.only(top: 6), child: Text(L.t('Keep this phone on and LUGHA open while you play.'), textAlign: TextAlign.center, style: t.bodySmall)),
      if (app.history.isNotEmpty) ...[
        const SizedBox(height: 16),
        Text(L.t('Recent lines'), style: t.titleMedium),
        for (final (n, l) in app.history.take(8).indexed)
          Card(
            child: Padding(
              padding: const EdgeInsets.all(12),
              child: Opacity(
                opacity: n == 0 ? 1 : 0.8,
                child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                  Text(l.source, textDirection: TextDirection.ltr, style: t.bodySmall),
                  const SizedBox(height: 4),
                  Text('${l.speaker != null ? '${l.speaker}: ' : ''}${l.target ?? ''}', textDirection: TextDirection.rtl, style: n == 0 ? t.titleMedium : t.bodyLarge),
                ]),
              ),
            ),
          ),
      ],
    ]);
  }
}
