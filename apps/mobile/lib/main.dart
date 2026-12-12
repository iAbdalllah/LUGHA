import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_localizations/flutter_localizations.dart';

import 'l10n.dart';
import 'screens/account_screen.dart';
import 'screens/home_screen.dart';
import 'screens/library_screen.dart';
import 'screens/play_screen.dart';
import 'screens/sign_in_screen.dart';
import 'screens/tv_screen.dart';
import 'state.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  // The bundled Aref Ruqaa font's licence, in the app's licence list.
  LicenseRegistry.addLicense(() async* {
    yield LicenseEntryWithLineBreaks(['Aref Ruqaa'], await rootBundle.loadString('assets/licenses/OFL-ArefRuqaa.txt'));
  });
  runApp(LughaApp(app: AppState()..init()));
}

const amber = Color(0xFFE9B44C);

class LughaApp extends StatelessWidget {
  const LughaApp({super.key, required this.app});
  final AppState app;

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: app,
      builder: (context, _) => MaterialApp(
        title: 'LUGHA',
        debugShowCheckedModeBanner: false,
        locale: Locale(L.lang),
        supportedLocales: const [Locale('ar'), Locale('en')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        themeMode: app.light ? ThemeMode.light : ThemeMode.dark,
        theme: ThemeData(
          brightness: Brightness.light,
          colorScheme: ColorScheme.fromSeed(seedColor: amber, brightness: Brightness.light, surface: const Color(0xFFFBF8F2)),
          scaffoldBackgroundColor: const Color(0xFFF4F1EA),
        ),
        darkTheme: ThemeData(
          brightness: Brightness.dark,
          colorScheme: ColorScheme.fromSeed(seedColor: amber, brightness: Brightness.dark, surface: const Color(0xFF16181D)),
          scaffoldBackgroundColor: const Color(0xFF0E0F12),
          fontFamily: null,
        ),
        home: app.signedIn ? Shell(app: app) : SignInScreen(app: app),
      ),
    );
  }
}

class Shell extends StatefulWidget {
  const Shell({super.key, required this.app});
  final AppState app;
  @override
  State<Shell> createState() => _ShellState();
}

class _ShellState extends State<Shell> {
  int _tab = 0;

  @override
  void initState() {
    super.initState();
    widget.app.addListener(_onApp);
  }

  @override
  void dispose() {
    widget.app.removeListener(_onApp);
    super.dispose();
  }

  void _onApp() {
    if (widget.app.deviceLimitReached && _tab != 4) setState(() => _tab = 4); // show Account (its devices) so a slot can be freed
  }

  @override
  Widget build(BuildContext context) {
    final app = widget.app;
    final pages = [
      HomeScreen(app: app, open: (i) => setState(() => _tab = i)),
      LibraryScreen(app: app), PlayScreen(app: app), TvScreen(app: app), AccountScreen(app: app),
    ];
    return Scaffold(
      body: SafeArea(child: pages[_tab]),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _tab,
        onDestinationSelected: (i) => setState(() => _tab = i),
        destinations: [
          NavigationDestination(icon: const Icon(Icons.home_outlined), selectedIcon: const Icon(Icons.home), label: L.t('Home')),
          NavigationDestination(icon: const Icon(Icons.library_books_outlined), label: L.t('Library')),
          NavigationDestination(icon: const Icon(Icons.sports_esports_outlined), label: L.t('PS5')),
          NavigationDestination(icon: const Icon(Icons.tv_outlined), label: L.t('TV')),
          NavigationDestination(icon: const Icon(Icons.person_outline), label: L.t('Account')),
        ],
      ),
    );
  }
}
