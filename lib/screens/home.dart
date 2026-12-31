import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../device.dart';
import '../theme.dart';
import 'settings.dart';
import 'setup.dart';
import 'showcase.dart';

class HomeScreen extends StatelessWidget {
  const HomeScreen(this.device, {super.key});

  final Device device;

  @override
  Widget build(BuildContext context) {
    final t = Theme.of(context).textTheme;
    final c = Theme.of(context).colorScheme;
    final p = device.prefs!;
    final h = device.history;
    return Scaffold(
      appBar: AppBar(
        title: const Text('Keyless'),
        actions: [
          IconButton(
            tooltip: 'How it works',
            icon: const Icon(Icons.auto_awesome_outlined),
            onPressed: () => Navigator.push(context, MaterialPageRoute<void>(builder: (_) => const ShowcaseScreen())),
          ),
          IconButton(
            tooltip: 'Settings',
            icon: const Icon(Icons.tune_rounded),
            onPressed: () => Navigator.push(context, MaterialPageRoute<void>(builder: (_) => SettingsScreen(device))),
          ),
          const SizedBox(width: 8),
        ],
      ),
      body: SafeArea(
        child: CustomScrollView(
          keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
          slivers: [
            SliverPadding(
              padding: const EdgeInsets.symmetric(horizontal: gutter),
              sliver: SliverList.list(
                children: [
                  const SizedBox(height: 8),
                  if (!device.status.ready) ...[
                    Text('Keyless needs your help to work.', style: t.titleMedium),
                    const SizedBox(height: 12),
                    SetupSteps(device, onlyMissing: true),
                  ] else
                    Panel(
                      children: [
                        SwitchListTile(
                          contentPadding: const EdgeInsets.fromLTRB(16, 6, 12, 6),
                          title: Text(p.enabled ? 'The mic button is on' : 'The mic button is off', style: t.titleMedium),
                          subtitle: Text(
                            p.enabled ? 'It shows whenever your keyboard is open.' : 'Switch it on to dictate.',
                            style: t.bodyMedium!.copyWith(color: c.onSurfaceVariant),
                          ),
                          value: p.enabled,
                          onChanged: (v) => device.set('enabled', v),
                        ),
                      ],
                    ),
                  const Heading('Try it'),
                  const _TryIt(),
                  Heading(
                    'Recent',
                    trailing: h.isEmpty ? null : TextButton(onPressed: () => _clear(context), child: const Text('Clear')),
                  ),
                  if (h.isEmpty)
                    Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 4),
                      child: Text(
                        p.keepHistory ? 'What you dictate shows up here, so you can copy it again.' : 'Keeping recent dictations is switched off.',
                        style: t.bodyMedium!.copyWith(color: c.onSurfaceVariant),
                      ),
                    ),
                ],
              ),
            ),
            SliverPadding(
              padding: const EdgeInsets.fromLTRB(gutter, 0, gutter, 32),
              sliver: SliverList.separated(
                itemCount: h.length,
                separatorBuilder: (_, _) => const Divider(),
                itemBuilder: (context, i) => _Entry(h[i], device, key: ValueKey(h[i].id)),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _clear(BuildContext context) async {
    final yes = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Clear recent dictations?'),
        content: const Text('They are only on this phone, so this can\'t be undone.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Cancel')),
          TextButton(onPressed: () => Navigator.pop(context, true), child: const Text('Clear')),
        ],
      ),
    );
    if (yes ?? false) await device.clearHistory();
  }
}

class _TryIt extends StatefulWidget {
  const _TryIt();

  @override
  State<_TryIt> createState() => _TryItState();
}

class _TryItState extends State<_TryIt> {
  final _text = TextEditingController();

  @override
  void dispose() {
    _text.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      TextField(
        controller: _text,
        minLines: 3,
        maxLines: 8,
        textCapitalization: TextCapitalization.sentences,
        decoration: InputDecoration(
          hintText: 'Tap here, then tap the mic button above your keyboard and talk.',
          hintMaxLines: 3,
          suffixIcon: ValueListenableBuilder(
            valueListenable: _text,
            builder: (_, v, _) => v.text.isEmpty
                ? const SizedBox.shrink()
                : IconButton(tooltip: 'Clear', icon: const Icon(Icons.close_rounded, size: 20), onPressed: _text.clear),
          ),
        ),
      ),
      Padding(
        padding: const EdgeInsets.fromLTRB(4, 10, 4, 0),
        child: Text(
          'You can also hold the button while you talk, or drag it out of the way.',
          style: Theme.of(context).textTheme.bodySmall!.copyWith(color: Theme.of(context).colorScheme.onSurfaceVariant),
        ),
      ),
    ],
  );
}

class _Entry extends StatelessWidget {
  const _Entry(this.d, this.device, {super.key});

  final Dictation d;
  final Device device;

  @override
  Widget build(BuildContext context) {
    final t = Theme.of(context).textTheme;
    final c = Theme.of(context).colorScheme;
    return Dismissible(
      key: ValueKey(d.id),
      background: ColoredBox(color: c.outlineVariant),
      onDismissed: (_) => device.removeHistory(d.id),
      child: InkWell(
        onTap: () => Clipboard.setData(ClipboardData(text: d.text)),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 14),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(d.text, style: t.bodyLarge, maxLines: 6, overflow: TextOverflow.ellipsis),
                    const SizedBox(height: 4),
                    Text(
                      [_when(context, d.at), if (d.app.isNotEmpty) d.app].join(', '),
                      style: t.bodySmall!.copyWith(color: c.onSurfaceVariant),
                    ),
                  ],
                ),
              ),
              Padding(
                padding: const EdgeInsets.only(left: 12, top: 2),
                child: Icon(Icons.copy_rounded, size: 18, color: c.onSurfaceVariant, semanticLabel: 'Copy'),
              ),
            ],
          ),
        ),
      ),
    );
  }

  static String _when(BuildContext context, DateTime at) {
    final l = MaterialLocalizations.of(context);
    final time = l.formatTimeOfDay(TimeOfDay.fromDateTime(at), alwaysUse24HourFormat: MediaQuery.alwaysUse24HourFormatOf(context));
    final now = DateTime.now();
    final days = DateTime(now.year, now.month, now.day).difference(DateTime(at.year, at.month, at.day)).inHours / 24;
    return switch (days.round()) {
      0 => time,
      1 => 'Yesterday $time',
      _ => '${l.formatShortMonthDay(at)} $time',
    };
  }
}
