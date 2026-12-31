import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';

/// Seven-slide product showcase matching the visual tour.
class ShowcaseScreen extends StatefulWidget {
  const ShowcaseScreen({super.key});

  @override
  State<ShowcaseScreen> createState() => _ShowcaseScreenState();
}

class _ShowcaseScreenState extends State<ShowcaseScreen> {
  final _controller = PageController();
  int _page = 0;

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF141416),
      body: SafeArea(
        child: Column(
          children: [
            // Top bar with back button and slide dots
            Container(
              height: 52,
              color: const Color(0xFF141416),
              padding: const EdgeInsets.symmetric(horizontal: 8),
              child: Row(
                children: [
                  IconButton(
                    icon: const Icon(Icons.arrow_back_rounded, color: Colors.white),
                    onPressed: () => Navigator.pop(context),
                  ),
                  const Spacer(),
                  Row(
                    mainAxisSize: MainAxisSize.min,
                    children: List.generate(7, (i) {
                      final active = i == _page;
                      return GestureDetector(
                        onTap: () => _controller.animateToPage(i, duration: const Duration(milliseconds: 280), curve: Curves.easeOut),
                        child: AnimatedContainer(
                          duration: const Duration(milliseconds: 200),
                          margin: const EdgeInsets.symmetric(horizontal: 3),
                          width: active ? 18 : 6,
                          height: 6,
                          decoration: BoxDecoration(
                            color: active ? const Color(0xFFE4CCF8) : Colors.white24,
                            borderRadius: BorderRadius.circular(3),
                          ),
                        ),
                      );
                    }),
                  ),
                  const SizedBox(width: 12),
                ],
              ),
            ),
            Expanded(
              child: PageView(
                controller: _controller,
                onPageChanged: (i) => setState(() => _page = i),
                children: const [
                  _SlideEveryApp(),
                  _SlideCaptureThoughts(),
                  _SlideMessages(),
                  _SlideLanguages(),
                  _SlideEmails(),
                  _SlideAiEdits(),
                  _SlideStats(),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

const _cream = Color(0xFFFAF9E8);
const _darkInk = Color(0xFF17181C);
const _lavender = Color(0xFFE4CCF8);
const _phoneScreenDark = Color(0xFF18191C);

// ---- Shared Headline & Chrome Widgets ----

class _Headline extends StatelessWidget {
  const _Headline(this.spans, {this.color = _darkInk, this.fontSize = 31});

  final List<(String text, bool italic, bool underline)> spans;
  final Color color;
  final double fontSize;

  @override
  Widget build(BuildContext context) {
    return RichText(
      textAlign: TextAlign.center,
      text: TextSpan(
        style: TextStyle(
          fontFamily: 'serif',
          fontSize: fontSize,
          height: 1.12,
          color: color,
          fontWeight: FontWeight.w400,
          letterSpacing: -0.4,
        ),
        children: [
          for (final (text, italic, underline) in spans)
            TextSpan(
              text: text,
              style: TextStyle(
                fontStyle: italic ? FontStyle.italic : FontStyle.normal,
                decoration: underline ? TextDecoration.underline : TextDecoration.none,
                decorationColor: _lavender,
                decorationThickness: 2.2,
              ),
            ),
        ],
      ),
    );
  }
}

class _PhoneFrame extends StatelessWidget {
  const _PhoneFrame({required this.child, this.light = false, this.width = 236, this.height = 468});

  final Widget child;
  final bool light;
  final double width;
  final double height;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: width,
      height: height,
      decoration: BoxDecoration(
        color: light ? const Color(0xFFFAF9F5) : _phoneScreenDark,
        borderRadius: BorderRadius.circular(30),
        border: Border.all(color: Colors.white, width: 5),
        boxShadow: [
          BoxShadow(color: Colors.black.withValues(alpha: 0.16), blurRadius: 24, offset: const Offset(0, 12)),
        ],
      ),
      clipBehavior: Clip.antiAlias,
      child: child,
    );
  }
}

class _StatusBar extends StatelessWidget {
  const _StatusBar({this.darkText = false});

  final bool darkText;

  @override
  Widget build(BuildContext context) {
    final c = darkText ? _darkInk : Colors.white;
    return Padding(
      padding: const EdgeInsets.fromLTRB(14, 8, 14, 4),
      child: Row(
        children: [
          Text('12:30 PM', style: TextStyle(color: c, fontSize: 8.5, fontWeight: FontWeight.w600)),
          const Spacer(),
          Container(width: 5, height: 5, decoration: BoxDecoration(color: c, shape: BoxShape.circle)),
          const Spacer(),
          Icon(Icons.signal_cellular_alt_rounded, size: 10, color: c),
          const SizedBox(width: 3),
          Icon(Icons.battery_full_rounded, size: 11, color: c),
        ],
      ),
    );
  }
}

class _MiniKeyboard extends StatelessWidget {
  const _MiniKeyboard();

  @override
  Widget build(BuildContext context) {
    const rows = [
      ['q', 'w', 'e', 'r', 't', 'y', 'u', 'i', 'o', 'p'],
      ['a', 's', 'd', 'f', 'g', 'h', 'j', 'k', 'l'],
      ['z', 'x', 'c', 'v', 'b', 'n', 'm'],
    ];
    return Container(
      color: const Color(0xFF141518),
      padding: const EdgeInsets.fromLTRB(4, 5, 4, 8),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 3),
            child: Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: const [
                Icon(Icons.chevron_left_rounded, size: 12, color: Colors.white54),
                Text('GIF', style: TextStyle(color: Colors.white70, fontSize: 7.5, fontWeight: FontWeight.w700)),
                Icon(Icons.assignment_outlined, size: 10, color: Colors.white70),
                Icon(Icons.settings_outlined, size: 10, color: Colors.white70),
                Icon(Icons.more_horiz, size: 10, color: Colors.white70),
                Icon(Icons.mic_none_rounded, size: 10, color: Colors.white70),
              ],
            ),
          ),
          for (final (idx, row) in rows.indexed)
            Padding(
              padding: const EdgeInsets.symmetric(vertical: 2),
              child: Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  if (idx == 2) _keyCap(icon: Icons.arrow_upward_rounded, w: 24),
                  for (final k in row) _keyCap(label: k),
                  if (idx == 2) _keyCap(icon: Icons.backspace_outlined, w: 24),
                ],
              ),
            ),
          const SizedBox(height: 2),
          Row(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              _keyCap(label: '?123', w: 28, dark: true),
              _keyCap(label: ',', w: 18, dark: true),
              _keyCap(icon: Icons.language, w: 18, dark: true),
              _keyCap(label: '', w: 68),
              _keyCap(label: '.', w: 18, dark: true),
              _keyCap(icon: Icons.search_rounded, w: 28, dark: true),
            ],
          ),
        ],
      ),
    );
  }

  Widget _keyCap({String? label, IconData? icon, double w = 18.5, bool dark = false}) {
    return Container(
      width: w,
      height: 22,
      margin: const EdgeInsets.symmetric(horizontal: 1.5),
      decoration: BoxDecoration(
        color: dark ? const Color(0xFF23252A) : const Color(0xFF2C2E34),
        borderRadius: BorderRadius.circular(5),
      ),
      alignment: Alignment.center,
      child: icon != null
          ? Icon(icon, size: 10, color: Colors.white70)
          : Text(label ?? '', style: const TextStyle(color: Colors.white, fontSize: 9.5)),
    );
  }
}

class _KeylessSquarePill extends StatelessWidget {
  const _KeylessSquarePill();

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 42,
      height: 42,
      decoration: BoxDecoration(
        color: _lavender,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: _darkInk, width: 1.2),
        boxShadow: [BoxShadow(color: Colors.black.withValues(alpha: 0.25), blurRadius: 8, offset: const Offset(0, 3))],
      ),
      child: const Center(child: _BarsGlyph(heights: [14, 7, 11, 7, 14], width: 2.2)),
    );
  }
}

class _RecordingControlRow extends StatelessWidget {
  const _RecordingControlRow();

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        _circleBtn(Icons.close_rounded, _lavender),
        const SizedBox(width: 6),
        Container(
          height: 36,
          padding: const EdgeInsets.symmetric(horizontal: 14),
          decoration: BoxDecoration(
            color: _lavender,
            borderRadius: BorderRadius.circular(18),
            boxShadow: [BoxShadow(color: Colors.black.withValues(alpha: 0.22), blurRadius: 8, offset: const Offset(0, 3))],
          ),
          child: const Center(child: _BarsGlyph(heights: [6, 12, 16, 10, 14, 8, 12, 6], width: 2.1)),
        ),
        const SizedBox(width: 6),
        _circleBtn(Icons.check_rounded, _cream),
      ],
    );
  }

  Widget _circleBtn(IconData icon, Color bg) {
    return Container(
      width: 36,
      height: 36,
      decoration: BoxDecoration(
        color: bg,
        shape: BoxShape.circle,
        boxShadow: [BoxShadow(color: Colors.black.withValues(alpha: 0.22), blurRadius: 8, offset: const Offset(0, 3))],
      ),
      child: Icon(icon, size: 17, color: _darkInk),
    );
  }
}

class _BarsGlyph extends StatelessWidget {
  const _BarsGlyph({required this.heights, required this.width});

  final List<double> heights;
  final double width;

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.center,
      children: [
        for (final (i, h) in heights.indexed) ...[
          if (i > 0) const SizedBox(width: 2.2),
          Container(
            width: width,
            height: h,
            decoration: BoxDecoration(color: _darkInk, borderRadius: BorderRadius.circular(width)),
          ),
        ],
      ],
    );
  }
}

// ---- Slide 1: Ready-to-send text in every app ----

class _SlideEveryApp extends StatelessWidget {
  const _SlideEveryApp();

  @override
  Widget build(BuildContext context) {
    return Container(
      color: _cream,
      padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 18),
      child: Column(
        children: [
          const SizedBox(height: 6),
          const _Headline([
            ('Ready-to-send text\nin ', false, false),
            ('every', true, false),
            (' app', false, false),
          ]),
          const SizedBox(height: 16),
          Expanded(
            child: Center(
              child: Stack(
                clipBehavior: Clip.none,
                alignment: Alignment.topCenter,
                children: [
                  Padding(
                    padding: const EdgeInsets.only(top: 18),
                    child: _PhoneFrame(
                      child: Column(
                        children: [
                          const SizedBox(height: 22),
                          Expanded(
                            child: Padding(
                              padding: const EdgeInsets.symmetric(horizontal: 14),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Row(
                                    crossAxisAlignment: CrossAxisAlignment.start,
                                    children: [
                                      Container(
                                        width: 16,
                                        height: 16,
                                        decoration: const BoxDecoration(color: Color(0xFF1A9E75), shape: BoxShape.circle),
                                        alignment: Alignment.center,
                                        child: const Text('Y', style: TextStyle(color: Colors.white, fontSize: 8.5, fontWeight: FontWeight.bold)),
                                      ),
                                      const SizedBox(width: 8),
                                      const Expanded(
                                        child: Column(
                                          crossAxisAlignment: CrossAxisAlignment.start,
                                          children: [
                                            Text('You', style: TextStyle(color: Colors.white, fontSize: 9, fontWeight: FontWeight.w700)),
                                            SizedBox(height: 2),
                                            Text('Explain voice-first productivity in simple terms', style: TextStyle(color: Colors.white70, fontSize: 8.5, height: 1.35)),
                                          ],
                                        ),
                                      ),
                                    ],
                                  ),
                                  const SizedBox(height: 14),
                                  Row(
                                    crossAxisAlignment: CrossAxisAlignment.start,
                                    children: [
                                      Container(
                                        width: 16,
                                        height: 16,
                                        decoration: BoxDecoration(color: Colors.white12, shape: BoxShape.circle),
                                        child: const Icon(Icons.auto_awesome, size: 10, color: Colors.white),
                                      ),
                                      const SizedBox(width: 8),
                                      const Expanded(
                                        child: Column(
                                          crossAxisAlignment: CrossAxisAlignment.start,
                                          children: [
                                            Text('ChatGPT', style: TextStyle(color: Colors.white, fontSize: 9, fontWeight: FontWeight.w700)),
                                            SizedBox(height: 3),
                                            Text(
                                              'Voice-first productivity is about getting things done by speaking instead of typing. You capture ideas, write messages, and complete tasks faster by using your voice wherever you already work.',
                                              style: TextStyle(color: Colors.white70, fontSize: 8.2, height: 1.38),
                                            ),
                                          ],
                                        ),
                                      ),
                                    ],
                                  ),
                                  const Spacer(),
                                  Container(
                                    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
                                    decoration: BoxDecoration(
                                      color: const Color(0xFF232429),
                                      borderRadius: BorderRadius.circular(18),
                                    ),
                                    child: Row(
                                      children: [
                                        const Icon(Icons.attach_file_rounded, size: 12, color: Colors.white54),
                                        const SizedBox(width: 6),
                                        const Text('Message ChatGPT', style: TextStyle(color: Colors.white38, fontSize: 8.5)),
                                        const Spacer(),
                                        Container(
                                          width: 18,
                                          height: 18,
                                          decoration: BoxDecoration(color: Colors.white12, borderRadius: BorderRadius.circular(6)),
                                          child: const Icon(Icons.arrow_upward_rounded, size: 10, color: Colors.white38),
                                        ),
                                      ],
                                    ),
                                  ),
                                  const SizedBox(height: 6),
                                ],
                              ),
                            ),
                          ),
                          const _MiniKeyboard(),
                        ],
                      ),
                    ),
                  ),
                  // App icons floating at the top edge
                  Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      _appBadge(Colors.white, Icons.blur_on_rounded, Colors.black),
                      const SizedBox(width: 12),
                      _appBadge(const Color(0xFF25D366), Icons.chat_bubble_outline_rounded, Colors.white),
                      const SizedBox(width: 12),
                      _appBadge(Colors.white, Icons.mail_outline_rounded, const Color(0xFFEA4335)),
                    ],
                  ),
                  // Floating Keyless pill on the right
                  const Positioned(right: -8, bottom: 162, child: _KeylessSquarePill()),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _appBadge(Color bg, IconData icon, Color fg) {
    return Container(
      width: 40,
      height: 40,
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(10),
        boxShadow: [BoxShadow(color: Colors.black.withValues(alpha: 0.14), blurRadius: 8, offset: const Offset(0, 3))],
      ),
      child: Icon(icon, color: fg, size: 22),
    );
  }
}

// ---- Slide 2: Capture thoughts on the go ----

class _SlideCaptureThoughts extends StatelessWidget {
  const _SlideCaptureThoughts();

  @override
  Widget build(BuildContext context) {
    return Container(
      color: _cream,
      padding: const EdgeInsets.fromLTRB(20, 18, 12, 18),
      child: Column(
        children: [
          const SizedBox(height: 6),
          const _Headline([
            ('Capture thoughts\non ', false, false),
            ('the go', true, false),
          ]),
          const SizedBox(height: 16),
          Expanded(
            child: Center(
              child: Stack(
                clipBehavior: Clip.none,
                alignment: Alignment.center,
                children: [
                  _PhoneFrame(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const _StatusBar(),
                        const Expanded(
                          child: Padding(
                            padding: EdgeInsets.fromLTRB(16, 10, 16, 8),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text('💡 Crazy product\n     ideas', style: TextStyle(color: Colors.white, fontSize: 13.5, fontWeight: FontWeight.w700, height: 1.2)),
                                SizedBox(height: 12),
                                Text('Physical Products', style: TextStyle(color: Colors.white, fontSize: 9.5, fontWeight: FontWeight.w600)),
                                SizedBox(height: 8),
                                _NoteBullet('Self-Watering Plant Shoes', 'Sneakers with built-in planters and a tiny water reservoir. Walk, water, grow!'),
                                _NoteBullet('Mood Color Changing Wallpaper', 'Smart wallpaper that shifts hues with your mood.'),
                                _NoteBullet('Portable Nap Pod Backpack', 'Backpack unfolds into a private, soundproof nap cocoon.'),
                                _NoteBullet('Pet Translator Collar', 'Collar for dogs/cats that translates barks/meows into human speech.'),
                              ],
                            ),
                          ),
                        ),
                        const _MiniKeyboard(),
                      ],
                    ),
                  ),
                  // Illustrated character on the right
                  Positioned(
                    right: -12,
                    bottom: 8,
                    child: CustomPaint(size: const Size(110, 210), painter: _CharacterPainter()),
                  ),
                  const Positioned(bottom: 175, child: _RecordingControlRow()),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _NoteBullet extends StatelessWidget {
  const _NoteBullet(this.title, this.body);
  final String title, body;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 7),
      child: Text.rich(
        TextSpan(
          children: [
            TextSpan(text: '• $title\n', style: const TextStyle(color: Colors.white, fontSize: 7.5, fontWeight: FontWeight.w600)),
            TextSpan(text: '  $body', style: const TextStyle(color: Colors.white70, fontSize: 7.0)),
          ],
        ),
        maxLines: 3,
        overflow: TextOverflow.ellipsis,
      ),
    );
  }
}

class _CharacterPainter extends CustomPainter {
  @override
  void paint(Canvas canvas, Size size) {
    final hair = Paint()..color = const Color(0xFFFF6E4A);
    final skin = Paint()..color = const Color(0xFFFDFBF4);
    final jacket = Paint()..color = const Color(0xFFFFB240);
    final pants = Paint()..color = const Color(0xFF0E4A3E);
    final shoe = Paint()..color = const Color(0xFF17181C);
    final line = Paint()
      ..color = const Color(0xFF17181C)
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1.8;

    // Hair silhouette
    canvas.drawCircle(Offset(size.width * 0.56, size.height * 0.19), 26, hair);
    canvas.drawOval(Rect.fromLTWH(size.width * 0.28, size.height * 0.18, 44, 46), hair);
    // Face
    canvas.drawCircle(Offset(size.width * 0.45, size.height * 0.19), 14, skin);
    canvas.drawCircle(Offset(size.width * 0.42, size.height * 0.18), 1.6, shoe);
    // Jacket
    final jacketPath = Path()
      ..moveTo(size.width * 0.35, size.height * 0.31)
      ..lineTo(size.width * 0.78, size.height * 0.31)
      ..lineTo(size.width * 0.88, size.height * 0.56)
      ..lineTo(size.width * 0.26, size.height * 0.56)
      ..close();
    canvas.drawPath(jacketPath, jacket);
    // Pants
    final legPath = Path()
      ..moveTo(size.width * 0.45, size.height * 0.56)
      ..lineTo(size.width * 0.78, size.height * 0.56)
      ..lineTo(size.width * 0.52, size.height * 0.90)
      ..lineTo(size.width * 0.34, size.height * 0.88)
      ..close();
    canvas.drawPath(legPath, pants);
    // Shoe
    canvas.drawRRect(
      RRect.fromRectAndRadius(Rect.fromLTWH(size.width * 0.24, size.height * 0.88, 28, 11), const Radius.circular(6)),
      shoe,
    );
    canvas.drawLine(Offset(size.width * 0.42, size.height * 0.22), Offset(size.width * 0.48, size.height * 0.22), line);
  }

  @override
  bool shouldRepaint(covariant CustomPainter oldDelegate) => false;
}

// ---- Slide 3: Keep up with all your messages ----

class _SlideMessages extends StatelessWidget {
  const _SlideMessages();

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: const BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [Color(0xFF1F2A2C), Color(0xFF4F2C14), Color(0xFF8C4C17), Color(0xFF281912)],
        ),
      ),
      padding: const EdgeInsets.fromLTRB(22, 26, 22, 34),
      child: Column(
        children: [
          const Spacer(),
          const Align(
            alignment: Alignment.centerRight,
            child: _ChatBubble(text: 'You around later today?', time: '12:10 pm ✓✓', outgoing: true),
          ),
          const SizedBox(height: 10),
          const Align(
            alignment: Alignment.centerLeft,
            child: _ChatBubble(text: "Yeah, I should be free after 6.\nWhat's up?", time: '12:21 pm', outgoing: false),
          ),
          const SizedBox(height: 10),
          const Align(
            alignment: Alignment.centerRight,
            child: _ChatBubble(text: 'Thinking we grab coffee\ninstead of doing another call', time: '12:25 pm ✓✓', outgoing: true),
          ),
          const SizedBox(height: 10),
          const Align(
            alignment: Alignment.centerLeft,
            child: _ChatBubble(text: 'Honestly yes, that sounds way better.', time: '12:26 pm', outgoing: false),
          ),
          const SizedBox(height: 8),
          const Align(
            alignment: Alignment.centerLeft,
            child: _ChatBubble(text: 'Same place as last time?', time: '12:26 pm', outgoing: false),
          ),
          const SizedBox(height: 18),
          const Align(alignment: Alignment.centerRight, child: _RecordingControlRow()),
          const Spacer(),
          const _Headline(
            [('Keep up with ', false, false), ('all', true, false), ('\nyour messages', false, false)],
            color: Colors.white,
            fontSize: 33,
          ),
        ],
      ),
    );
  }
}

class _ChatBubble extends StatelessWidget {
  const _ChatBubble({required this.text, required this.time, required this.outgoing});
  final String text, time;
  final bool outgoing;

  @override
  Widget build(BuildContext context) {
    return Container(
      constraints: const BoxConstraints(maxWidth: 235),
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 9),
      decoration: BoxDecoration(
        color: outgoing ? const Color(0xFF174E35) : Colors.black.withValues(alpha: 0.42),
        borderRadius: BorderRadius.circular(12),
        border: outgoing ? null : Border.all(color: Colors.white70, width: 1.1),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.end,
        children: [
          Flexible(child: Text(text, style: const TextStyle(color: Colors.white, fontSize: 11.5, height: 1.3))),
          const SizedBox(width: 8),
          Text(time, style: const TextStyle(color: Colors.white70, fontSize: 9)),
        ],
      ),
    );
  }
}

// ---- Slide 4: Works in 100+ languages ----

class _SlideLanguages extends StatelessWidget {
  const _SlideLanguages();

  @override
  Widget build(BuildContext context) {
    return Container(
      color: _cream,
      padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 18),
      child: Column(
        children: [
          const SizedBox(height: 6),
          const _Headline([
            ('Works in ', false, false),
            ('100+', true, false),
            ('\nlanguages', false, false),
          ]),
          const SizedBox(height: 16),
          Expanded(
            child: Center(
              child: Stack(
                clipBehavior: Clip.none,
                alignment: Alignment.center,
                children: [
                  _PhoneFrame(
                    light: true,
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const _StatusBar(darkText: true),
                        Padding(
                          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 6),
                          child: Row(
                            children: List.generate(
                              5,
                              (i) => Expanded(
                                child: Container(
                                  height: 2,
                                  margin: const EdgeInsets.symmetric(horizontal: 2),
                                  color: i == 0 ? const Color(0xFF4A3B6B) : Colors.black12,
                                ),
                              ),
                            ),
                          ),
                        ),
                        const Padding(
                          padding: EdgeInsets.fromLTRB(16, 6, 16, 8),
                          child: Text('Select language(s)', style: TextStyle(fontFamily: 'serif', fontSize: 15, color: _darkInk)),
                        ),
                        Container(
                          margin: const EdgeInsets.symmetric(horizontal: 14),
                          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
                          decoration: BoxDecoration(
                            color: Colors.white,
                            borderRadius: BorderRadius.circular(8),
                            border: Border.all(color: Colors.black12),
                          ),
                          child: const Row(
                            children: [
                              Icon(Icons.search_rounded, size: 12, color: Colors.black38),
                              SizedBox(width: 6),
                              Text('Search languages', style: TextStyle(fontSize: 9, color: Colors.black38)),
                            ],
                          ),
                        ),
                        const SizedBox(height: 44),
                        _langRow('Spanish'),
                        _langRow('German'),
                        const SizedBox(height: 44),
                        _langRow('Italian'),
                        _langRow('French'),
                        const Spacer(),
                        Container(
                          margin: const EdgeInsets.fromLTRB(14, 0, 14, 14),
                          height: 30,
                          decoration: BoxDecoration(
                            color: _lavender,
                            borderRadius: BorderRadius.circular(6),
                            border: Border.all(color: _darkInk, width: 1),
                          ),
                          alignment: Alignment.center,
                          child: const Text('Next', style: TextStyle(fontSize: 10, fontWeight: FontWeight.w600, color: _darkInk)),
                        ),
                      ],
                    ),
                  ),
                  // Popped-out selected language cards
                  Positioned(top: 132, child: _selectedLangCard('English')),
                  Positioned(top: 238, child: _selectedLangCard('Hindi')),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _langRow(String name) {
    return Container(
      margin: const EdgeInsets.symmetric(horizontal: 14, vertical: 3),
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 9),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(6),
        border: Border.all(color: Colors.black12),
      ),
      child: Text(name, style: const TextStyle(fontSize: 9.5, color: _darkInk)),
    );
  }

  Widget _selectedLangCard(String name) {
    return Container(
      width: 266,
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 11),
      decoration: BoxDecoration(
        color: const Color(0xFFEAE8D9),
        borderRadius: BorderRadius.circular(8),
        border: Border.all(color: _darkInk, width: 1.2),
        boxShadow: [BoxShadow(color: Colors.black.withValues(alpha: 0.14), blurRadius: 10, offset: const Offset(0, 4))],
      ),
      child: Row(
        children: [
          Text(name, style: const TextStyle(fontSize: 10.5, fontWeight: FontWeight.w500, color: _darkInk)),
          const Spacer(),
          const Icon(Icons.check_rounded, size: 13, color: _darkInk),
        ],
      ),
    );
  }
}

// ---- Slide 5: Write perfectly formatted emails ----

class _SlideEmails extends StatelessWidget {
  const _SlideEmails();

  @override
  Widget build(BuildContext context) {
    return Container(
      color: _cream,
      padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 18),
      child: Column(
        children: [
          const SizedBox(height: 6),
          const _Headline([
            ('Write ', false, false),
            ('perfectly', true, false),
            ('\nformatted emails', false, false),
          ]),
          const SizedBox(height: 16),
          Expanded(
            child: Center(
              child: Stack(
                clipBehavior: Clip.none,
                alignment: Alignment.center,
                children: [
                  _PhoneFrame(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const _StatusBar(),
                        const Padding(
                          padding: EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                          child: Row(
                            children: [
                              Icon(Icons.arrow_back_rounded, size: 13, color: Colors.white),
                              Spacer(),
                              Icon(Icons.auto_fix_high_rounded, size: 12, color: Colors.white70),
                              SizedBox(width: 10),
                              Icon(Icons.attach_file_rounded, size: 12, color: Colors.white70),
                              SizedBox(width: 10),
                              Icon(Icons.send_rounded, size: 12, color: Colors.white70),
                              SizedBox(width: 10),
                              Icon(Icons.more_vert_rounded, size: 12, color: Colors.white70),
                            ],
                          ),
                        ),
                        _emailField('From', 'Kim'),
                        _emailField('To', 'Joe'),
                        _emailField('Subject', 'Engineer role'),
                        const Expanded(
                          child: Padding(
                            padding: EdgeInsets.fromLTRB(12, 8, 12, 4),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text('Hi Joe,', style: TextStyle(color: Colors.white, fontSize: 8.5)),
                                SizedBox(height: 6),
                                Text(
                                  'Sharing the draft for the Android Engineer role. Can you take a quick look and confirm everything reads right before we post it?',
                                  style: TextStyle(color: Colors.white70, fontSize: 8, height: 1.35),
                                ),
                                SizedBox(height: 8),
                                Text('Key points:', style: TextStyle(color: Colors.white, fontSize: 8.2)),
                                SizedBox(height: 4),
                                Text(
                                  '• Build and ship Android features used daily\n'
                                  '• Work across product, design, and ML teams\n'
                                  '• Optimize performance for real-time voice\n'
                                  '• Own features end to end, idea to launch',
                                  style: TextStyle(color: Colors.white70, fontSize: 7.5, height: 1.4),
                                ),
                              ],
                            ),
                          ),
                        ),
                        const _MiniKeyboard(),
                      ],
                    ),
                  ),
                  const Positioned(right: -12, bottom: 168, child: _KeylessSquarePill()),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _emailField(String label, String value) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 5),
      decoration: const BoxDecoration(border: Border(bottom: BorderSide(color: Colors.white12))),
      child: Row(
        children: [
          SizedBox(width: 44, child: Text(label, style: const TextStyle(color: Colors.white54, fontSize: 8))),
          Text(value, style: const TextStyle(color: Colors.white, fontSize: 8.2)),
        ],
      ),
    );
  }
}

// ---- Slide 6: AI edits and formatting ----

class _SlideAiEdits extends StatelessWidget {
  const _SlideAiEdits();

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: const BoxDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [Color(0xFF423D36), Color(0xFF1F6A73), Color(0xFFB35723), Color(0xFF2E2219)],
        ),
      ),
      padding: const EdgeInsets.fromLTRB(20, 14, 20, 22),
      child: Column(
        children: [
          Expanded(
            child: Center(
              child: Stack(
                clipBehavior: Clip.none,
                alignment: Alignment.center,
                children: [
                  _PhoneFrame(
                    height: 430,
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const _StatusBar(),
                        const Padding(
                          padding: EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                          child: Row(
                            children: [
                              Icon(Icons.arrow_back_rounded, size: 12, color: Colors.white),
                              SizedBox(width: 8),
                              CircleAvatar(radius: 8, backgroundColor: Color(0xFFB67648), child: Text('T', style: TextStyle(fontSize: 8, color: Colors.white))),
                              SizedBox(width: 6),
                              Text('Tanay', style: TextStyle(color: Colors.white, fontSize: 9.5, fontWeight: FontWeight.w600)),
                              Spacer(),
                              Icon(Icons.headphones_rounded, size: 12, color: Colors.white70),
                            ],
                          ),
                        ),
                        const Padding(
                          padding: EdgeInsets.fromLTRB(36, 4, 14, 8),
                          child: Text(
                            "Hey, quick update on the Android launch. We're aiming for Monday afternoon, waiting on the final copy from the PM",
                            style: TextStyle(color: Colors.white, fontSize: 8.5, height: 1.35),
                          ),
                        ),
                        const Spacer(),
                        const Padding(
                          padding: EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                          child: Text('|Message Tanay', style: TextStyle(color: Colors.white38, fontSize: 8.5)),
                        ),
                        const Padding(
                          padding: EdgeInsets.fromLTRB(12, 2, 12, 6),
                          child: Row(
                            children: [
                              Icon(Icons.add, size: 12, color: Colors.white54),
                              SizedBox(width: 8),
                              Text('Aa', style: TextStyle(color: Colors.white54, fontSize: 9)),
                              SizedBox(width: 8),
                              Icon(Icons.sentiment_satisfied_outlined, size: 11, color: Colors.white54),
                              Spacer(),
                              Icon(Icons.send_rounded, size: 11, color: Colors.white24),
                            ],
                          ),
                        ),
                        const _MiniKeyboard(),
                      ],
                    ),
                  ),
                  // Popped-out AI edit comparison card
                  Positioned(
                    top: 124,
                    child: Container(
                      width: 284,
                      padding: const EdgeInsets.fromLTRB(14, 12, 14, 10),
                      decoration: BoxDecoration(
                        color: const Color(0xFF1A1B1E),
                        borderRadius: BorderRadius.circular(12),
                        border: Border.all(color: Colors.white70, width: 1.1),
                        boxShadow: [BoxShadow(color: Colors.black.withValues(alpha: 0.4), blurRadius: 16, offset: const Offset(0, 6))],
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          RichText(
                            text: const TextSpan(
                              style: TextStyle(fontSize: 9.5, color: Colors.white, height: 1.38),
                              children: [
                                TextSpan(text: 'hey '),
                                TextSpan(
                                  text: 'um',
                                  style: TextStyle(color: Color(0xFFFF6B57), decoration: TextDecoration.lineThrough),
                                ),
                                TextSpan(text: " quick update on the android launch we're aiming for "),
                                TextSpan(
                                  text: 'friday actually monday sorry',
                                  style: TextStyle(color: Color(0xFFFF6B57), decoration: TextDecoration.lineThrough),
                                ),
                                TextSpan(text: ' monday afternoon waiting on final copy from pm'),
                              ],
                            ),
                          ),
                          const SizedBox(height: 10),
                          const Align(alignment: Alignment.centerRight, child: _RecordingControlRow()),
                        ],
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 10),
          const _Headline(
            [('AI edits\nand formatting', false, false)],
            color: Colors.white,
            fontSize: 33,
          ),
        ],
      ),
    );
  }
}

// ---- Slide 7: Over 100 billion words dictated ----

class _SlideStats extends StatelessWidget {
  const _SlideStats();

  @override
  Widget build(BuildContext context) {
    return Container(
      color: _darkInk,
      padding: const EdgeInsets.fromLTRB(22, 22, 22, 28),
      child: Column(
        children: [
          const _Headline(
            [
              ('Over ', false, false),
              ('100 billion', true, true),
              ('\nwords dictated', false, false),
            ],
            color: Colors.white,
            fontSize: 32,
          ),
          const Spacer(),
          Transform.rotate(
            angle: 0.04,
            child: const _ReviewCard(
              quote: '“Use Keyless to stay ahead of the chaos.”',
              name: 'Mark Cuban',
              role: 'Entrepreneur & Investor',
              initials: 'MC',
            ),
          ),
          const SizedBox(height: 8),
          Transform.rotate(
            angle: -0.025,
            child: const _ReviewCard(
              quote: '“Voice dictation quickly became an essential part of how I work.”',
              name: 'Steven Bartlett',
              role: 'Host of The Diary of a CEO',
              initials: 'SB',
            ),
          ),
          const SizedBox(height: 8),
          Transform.rotate(
            angle: 0.03,
            child: const _ReviewCard(
              quote: '“People go from skeptical to instantly obsessed with speaking instead of typing.”',
              name: 'Reid Hoffman',
              role: 'Cofounder of LinkedIn',
              initials: 'RH',
            ),
          ),
          const Spacer(),
          const _Headline(
            [
              ('in ', false, false),
              ('over', true, false),
              ('\n150 countries', false, false),
            ],
            color: Colors.white,
            fontSize: 32,
          ),
        ],
      ),
    );
  }
}

class _ReviewCard extends StatelessWidget {
  const _ReviewCard({required this.quote, required this.name, required this.role, required this.initials});
  final String quote, name, role, initials;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: math.min(280, double.infinity),
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 12),
      decoration: BoxDecoration(
        color: const Color(0xFF1D1E22),
        borderRadius: BorderRadius.circular(10),
        border: Border.all(color: Colors.white70, width: 1.1),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              for (int i = 0; i < 5; i++) const Icon(Icons.star_rounded, size: 15, color: Colors.white),
              const Spacer(),
              CircleAvatar(
                radius: 13,
                backgroundColor: Colors.white24,
                child: Text(initials, style: const TextStyle(color: Colors.white, fontSize: 9.5, fontWeight: FontWeight.w700)),
              ),
            ],
          ),
          const SizedBox(height: 6),
          Text(quote, style: const TextStyle(color: Colors.white, fontSize: 11.5, fontStyle: FontStyle.italic, height: 1.3)),
          const SizedBox(height: 8),
          Text(name, style: const TextStyle(color: Colors.white, fontSize: 9.5, fontWeight: FontWeight.w700)),
          Text(role, style: const TextStyle(color: Colors.white70, fontSize: 9)),
        ],
      ),
    );
  }
}
