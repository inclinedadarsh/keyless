import 'package:material_ui/material_ui.dart';

import '../device.dart';
import '../theme.dart';
import 'languages.dart';
import 'showcase.dart';
import 'words.dart';

class SettingsScreen extends StatelessWidget {
  const SettingsScreen(this.device, {super.key});

  final Device device;

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Settings')),
    body: ListenableBuilder(
      listenable: device,
      builder: (context, _) {
        final p = device.prefs!;
        void open(Widget w) => Navigator.push(context, MaterialPageRoute<void>(builder: (_) => w));
        return ListView(
          padding: EdgeInsets.fromLTRB(gutter, 0, gutter, 32 + MediaQuery.paddingOf(context).bottom),
          children: [
            const Heading('Speech'),
            Panel(
              children: [
                _Row('Languages', device.languageNames, onTap: () => open(LanguagesScreen(device))),
                _Row(
                  'Your words',
                  p.words.isEmpty ? 'Names and terms Keyless should know' : p.words.join(', '),
                  onTap: () => open(WordsScreen(device)),
                ),
                _Toggle('Remove "um" and "uh"', 'In English', p.removeFillers, (v) => device.set('removeFillers', v)),
              ],
            ),
            const Heading('Mic button'),
            Panel(
              children: [
                _Size(p.bubbleScale, (v) => device.set('bubbleScale', v)),
                _Toggle('Show words as you speak', 'Uses a little more battery', p.livePreview, (v) => device.set('livePreview', v)),
                _Toggle('Vibrate on tap', null, p.haptics, (v) => device.set('haptics', v)),
              ],
            ),
            const Heading('Privacy'),
            Panel(
              children: [
                _Toggle('Keep recent dictations', 'The last 300, only on this phone', p.keepHistory, (v) => device.set('keepHistory', v)),
              ],
            ),
            const Heading('About'),
            Panel(
              children: [
                _Row(
                  'How Keyless works',
                  'See what you can do with voice dictation',
                  onTap: () => open(const ShowcaseScreen()),
                ),
                _Row(
                  'Keyless ${p.version}',
                  'Licences, and speech recognition by TinyASR',
                  onTap: () => showLicensePage(context: context, applicationName: 'Keyless', applicationVersion: p.version),
                ),
              ],
            ),
          ],
        );
      },
    ),
  );
}

const _pad = EdgeInsets.fromLTRB(16, 4, 12, 4);

class _Row extends StatelessWidget {
  const _Row(this.title, this.body, {required this.onTap});

  final String title, body;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => ListTile(
    contentPadding: _pad,
    title: Text(title, style: Theme.of(context).textTheme.titleMedium),
    subtitle: Text(body, maxLines: 1, overflow: TextOverflow.ellipsis),
    trailing: const Icon(Icons.chevron_right_rounded),
    onTap: onTap,
  );
}

class _Toggle extends StatelessWidget {
  const _Toggle(this.title, this.body, this.value, this.onChanged);

  final String title;
  final String? body;
  final bool value;
  final ValueChanged<bool> onChanged;

  @override
  Widget build(BuildContext context) => SwitchListTile(
    contentPadding: _pad,
    title: Text(title, style: Theme.of(context).textTheme.titleMedium),
    subtitle: body == null ? null : Text(body!),
    value: value,
    onChanged: onChanged,
  );
}

class _Size extends StatefulWidget {
  const _Size(this.value, this.onChanged);

  final double value;
  final ValueChanged<double> onChanged;

  @override
  State<_Size> createState() => _SizeState();
}

class _SizeState extends State<_Size> {
  double? _dragged;

  @override
  Widget build(BuildContext context) {
    final v = _dragged ?? widget.value;
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('Size', style: Theme.of(context).textTheme.titleMedium),
          Row(
            children: [
              Expanded(
                child: Slider(
                  padding: const EdgeInsets.symmetric(vertical: 20, horizontal: 8),
                  min: .7,
                  max: 1.4,
                  divisions: 7,
                  value: v.clamp(.7, 1.4),
                  semanticFormatterCallback: (v) => '${(v * 100).round()}%',
                  onChanged: (v) => setState(() => _dragged = v),
                  onChangeEnd: (v) {
                    widget.onChanged(v);
                  },
                ),
              ),
              SizedBox(
                width: 78,
                height: 74,
                child: Center(
                  child: Container(
                    width: 52 * v,
                    height: 52 * v,
                    decoration: BoxDecoration(
                      color: const Color(0xFF17181C),
                      shape: BoxShape.circle,
                      border: Border.all(color: const Color(0x33FFFFFF)),
                    ),
                    child: Icon(Icons.mic_none_rounded, color: Colors.white, size: 26 * v),
                  ),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
