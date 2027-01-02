import 'package:material_ui/material_ui.dart';

import '../device.dart';
import '../theme.dart';

/// Says what the accessibility access is for, and opens Android's settings only once the person agrees. Google Play
/// asks for this, on a screen of its own.
Future<void> askAccessibility(BuildContext context, Device device) async {
  final agreed = await Navigator.push(
    context,
    MaterialPageRoute<bool>(fullscreenDialog: true, builder: (_) => const DisclosureScreen()),
  );
  if (agreed ?? false) await device.openAccessibility();
}

class DisclosureScreen extends StatelessWidget {
  const DisclosureScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final t = Theme.of(context).textTheme;
    final c = Theme.of(context).colorScheme;
    return Scaffold(
      body: SafeArea(
        child: Column(
          children: [
            Expanded(
              child: ListView(
                padding: const EdgeInsets.fromLTRB(gutter, 40, gutter, 24),
                children: [
                  Text('How Keyless uses accessibility', style: t.headlineSmall),
                  const SizedBox(height: 12),
                  Text(
                    'Keyless uses Android\'s AccessibilityService API to type what you say into other apps. With it, Keyless:',
                    style: t.bodyLarge!.copyWith(color: c.onSurfaceVariant),
                  ),
                  const SizedBox(height: 24),
                  const Panel(
                    children: [
                      _Use(
                        Icons.keyboard_alt_outlined,
                        'Sees when your keyboard is open, or a text box is on screen',
                        'To show the mic button, or the bar at the edge. It also checks what kind of field you are in, to stay away from passwords and numbers.',
                      ),
                      _Use(
                        Icons.text_fields_rounded,
                        'Reads the text in the field you dictate into',
                        'To get spaces and capitals right and put your words at the cursor. This text is not kept.',
                      ),
                      _Use(
                        Icons.edit_outlined,
                        'Types for you',
                        'Only what you dictated, after you tap the mic button or use the bar at the edge of the screen, and talk.',
                      ),
                      _Use(
                        Icons.spellcheck_rounded,
                        'Looks again at what it typed',
                        'To learn the words you correct, until you send the text or close the keyboard.',
                      ),
                      _Use(
                        Icons.apps_rounded,
                        'Sees which app you are typing in',
                        'To show its name beside your recent dictations. You can switch those off in Settings.',
                      ),
                    ],
                  ),
                  const SizedBox(height: 24),
                  Text(
                    'All of this stays on your phone. Keyless does not collect it or share it with anyone.',
                    style: t.bodyLarge,
                  ),
                ],
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(gutter, 8, gutter, 16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('Agree')),
                  const SizedBox(height: 4),
                  TextButton(
                    style: TextButton.styleFrom(minimumSize: const Size(64, 48)),
                    onPressed: () => Navigator.pop(context, false),
                    child: const Text('Not now'),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _Use extends StatelessWidget {
  const _Use(this.icon, this.title, this.body);

  final IconData icon;
  final String title, body;

  @override
  Widget build(BuildContext context) {
    final t = Theme.of(context).textTheme;
    final c = Theme.of(context).colorScheme;
    return Padding(
      padding: const EdgeInsets.all(16),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, size: 24, color: c.onSurface),
          const SizedBox(width: 14),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title, style: t.titleMedium),
                const SizedBox(height: 4),
                Text(body, style: t.bodyMedium!.copyWith(color: c.onSurfaceVariant)),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
