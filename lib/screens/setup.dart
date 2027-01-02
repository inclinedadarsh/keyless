import 'package:material_ui/material_ui.dart';

import '../device.dart';
import '../theme.dart';
import 'disclosure.dart';

/// The permissions, one after the other, each with its reason.
class SetupScreen extends StatelessWidget {
  const SetupScreen(this.device, {super.key});

  final Device device;

  @override
  Widget build(BuildContext context) {
    final t = Theme.of(context).textTheme;
    final c = Theme.of(context).colorScheme;
    final s = device.status;
    return Scaffold(
      body: SafeArea(
        child: Column(
          children: [
            Expanded(
              child: ListView(
                padding: const EdgeInsets.fromLTRB(gutter, 40, gutter, 24),
                children: [
                  Text('Speak instead\nof typing.', style: t.displaySmall),
                  const SizedBox(height: 12),
                  Text(
                    'Keyless adds a mic button above your keyboard, in every app. Your speech is turned into text on this phone and is never sent anywhere.',
                    style: t.bodyLarge!.copyWith(color: c.onSurfaceVariant),
                  ),
                  const SizedBox(height: 32),
                  SetupSteps(device),
                ],
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(gutter, 8, gutter, 16),
              child: SizedBox(
                width: double.infinity,
                child: FilledButton(
                  onPressed: s.microphone && s.accessibility ? () => device.set('setupDone', true) : null,
                  child: const Text('Start using Keyless'),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// Also shown on the home screen when something was switched off later.
class SetupSteps extends StatelessWidget {
  const SetupSteps(this.device, {super.key, this.onlyMissing = false});

  final Device device;
  final bool onlyMissing;

  @override
  Widget build(BuildContext context) {
    final s = device.status;
    final stuck = s.accessibility && !s.running;
    return Panel(
      children: [
        if (!onlyMissing || !s.microphone)
          _Step(
            icon: Icons.mic_none_rounded,
            title: 'Microphone',
            body: 'Used only while you dictate.',
            done: s.microphone,
            action: 'Allow',
            onTap: device.askMicrophone,
          ),
        if (!onlyMissing || !s.accessibility || stuck)
          _Step(
            icon: Icons.keyboard_alt_outlined,
            title: 'Accessibility',
            body: stuck
                ? 'It is switched on, but Android has stopped it. Switch Keyless off and on again.'
                : 'Lets Keyless notice your keyboard opening, show its button, and type for you. It reads the text in the field you type into, and looks at it again after typing to learn the words you correct. With the keyboard closed and a text box on screen, pull the small bar at the edge inward to dictate. It stays away from passwords.',
            done: s.accessibility && !stuck,
            action: 'Open settings',
            // Switched on but stopped: they have agreed already.
            onTap: stuck ? device.openAccessibility : () => askAccessibility(context, device),
            extra: s.accessibility ? null : _Greyed(device),
          ),
        if (!onlyMissing)
          _Step(
            icon: Icons.battery_charging_full_rounded,
            title: 'Keep it running (optional)',
            body: 'Some phones stop apps to save battery. To leave Keyless on, find it in the list and choose "Don\'t optimise".',
            done: s.battery,
            action: 'Open settings',
            onTap: device.openBattery,
          ),
      ],
    );
  }
}

class _Step extends StatelessWidget {
  const _Step({required this.icon, required this.title, required this.body, required this.done, required this.action, required this.onTap, this.extra});

  final IconData icon;
  final String title, body, action;
  final bool done;
  final VoidCallback onTap;
  final Widget? extra;

  @override
  Widget build(BuildContext context) {
    final t = Theme.of(context).textTheme;
    final c = Theme.of(context).colorScheme;
    return Padding(
      padding: const EdgeInsets.all(16),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, size: 24, color: done ? c.onSurfaceVariant : c.onSurface),
          const SizedBox(width: 14),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title, style: t.titleMedium),
                const SizedBox(height: 4),
                Text(body, style: t.bodyMedium!.copyWith(color: c.onSurfaceVariant)),
                if (!done) ...[
                  const SizedBox(height: 12),
                  FilledButton(onPressed: onTap, child: Text(action)),
                  ?extra,
                ],
              ],
            ),
          ),
          if (done)
            Padding(
              padding: const EdgeInsets.only(left: 12),
              child: Icon(Icons.check_circle_rounded, color: c.primary, semanticLabel: 'Done'),
            ),
        ],
      ),
    );
  }
}

/// Android 13 and later block accessibility for apps that did not come from a store.
class _Greyed extends StatelessWidget {
  const _Greyed(this.device);

  final Device device;

  @override
  Widget build(BuildContext context) => TextButton(
    style: TextButton.styleFrom(padding: const EdgeInsets.symmetric(vertical: 12), alignment: Alignment.centerLeft),
    onPressed: () => showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      isScrollControlled: true,
      builder: (context) {
        final t = Theme.of(context).textTheme;
        return SafeArea(
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(gutter, 0, gutter, 20),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text('If Android says "Restricted setting"', style: t.headlineSmall),
                const SizedBox(height: 12),
                Text(
                  'Android does this to apps that were not installed from a store.\n\n'
                  '1. Try to switch Keyless on once, so that Android shows its message.\n'
                  '2. Open Keyless\'s app info with the button below.\n'
                  '3. Tap the three dots at the top right, then "Allow restricted settings".\n'
                  '4. Come back and switch Keyless on.',
                  style: t.bodyLarge,
                ),
                const SizedBox(height: 20),
                FilledButton(
                  onPressed: () {
                    Navigator.pop(context);
                    device.openAppInfo();
                  },
                  child: const Text('Open app info'),
                ),
              ],
            ),
          ),
        );
      },
    ),
    child: Text('Can\'t switch it on?', style: TextStyle(color: Theme.of(context).colorScheme.secondary)),
  );
}
