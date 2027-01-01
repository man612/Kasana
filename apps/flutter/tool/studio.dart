import 'package:material_ui/material_ui.dart';
import 'package:widgetbook/widgetbook.dart';
import 'package:lajur/book.dart';
import 'package:lajur/components.dart';
import 'package:lajur/pipit.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await StudioArt.load();
  final book = Book(
    accounts: const [
      Account('BCA Utama', 6713500, 0),
      Account('Mandiri Gold', 734500, 1),
    ],
  );
  Widget frame(Widget child) => MaterialApp(
    debugShowCheckedModeBanner: false,
    home: Scaffold(body: child),
    theme: ThemeData(
      brightness: Brightness.dark,
      fontFamily: 'Inter',
      scaffoldBackgroundColor: bg,
      colorScheme: const ColorScheme.dark(primary: corn, surface: panel),
    ),
  );
  runApp(
    Widgetbook.material(
      themeMode: .dark,
      initialRoute: '/?path=lajur/design-studio',
      home: frame(DesignStudio(book)),
      directories: [
        WidgetbookComponent(
          name: 'LAJUR',
          useCases: [
            WidgetbookUseCase(
              name: 'Design Studio',
              builder: (c) {
                final hidden = c.knobs.boolean(label: 'Kunci privasi');
                final single = c.knobs.boolean(label: 'Satu rekening');
                return frame(
                  DesignStudio(
                    single ? Book(accounts: [book.accounts.first]) : book,
                    key: ValueKey((hidden, single)),
                    hidden: hidden,
                  ),
                );
              },
            ),
            WidgetbookUseCase(
              name: 'Dompet',
              builder: (c) {
                final bank = c.knobs.int.slider(
                  label: 'Rekening',
                  min: 0,
                  max: 1,
                  divisions: 1,
                );
                return frame(
                  Center(
                    child: Container(
                      constraints: const BoxConstraints(maxWidth: 420),
                      color: blue,
                      padding: const EdgeInsets.all(16),
                      child: DesignScope(
                        preset: const DesignPreset(),
                        child: WalletView(
                          book: book,
                          bank: bank,
                          hidden: c.knobs.boolean(label: 'Privasi'),
                          select: (_) {},
                          open: () {},
                        ),
                      ),
                    ),
                  ),
                );
              },
            ),
            WidgetbookUseCase(
              name: 'Navigasi',
              builder: (c) => frame(
                Center(
                  child: ConstrainedBox(
                    constraints: const BoxConstraints(maxWidth: 490),
                    child: DesignScope(
                      preset: DesignPreset(
                        light: c.knobs.boolean(label: 'Aksen putih'),
                        motion: c.knobs.int.slider(
                          label: 'Gerak (ms)',
                          initialValue: 340,
                          min: 180,
                          max: 540,
                        ),
                      ),
                      child: Dock(
                        c.knobs.int.slider(
                          label: 'Tab',
                          min: 0,
                          max: 3,
                          divisions: 3,
                        ),
                        (_) {},
                        () {},
                        0,
                        glassOn: false,
                      ),
                    ),
                  ),
                ),
              ),
            ),
            WidgetbookUseCase(
              name: 'Catat dan periksa',
              builder: (c) {
                final mascot = c.knobs.boolean(
                  label: 'Pipit',
                  initialValue: true,
                );
                return frame(
                  Builder(
                    builder: (inner) => Center(
                      child: Padding(
                        padding: const EdgeInsets.all(20),
                        child: primary(
                          'Coba formulir & struk',
                          () => showModalBottomSheet<void>(
                            context: inner,
                            isScrollControlled: true,
                            useSafeArea: true,
                            backgroundColor: Colors.transparent,
                            builder: (_) => DesignScope(
                              preset: const DesignPreset(),
                              child: EntrySheet(
                                book: book,
                                initialBank: 0,
                                showPipit: mascot,
                                preview: true,
                                submit: (_) async {},
                              ),
                            ),
                          ),
                        ),
                      ),
                    ),
                  ),
                );
              },
            ),
          ],
        ),
      ],
    ),
  );
}
