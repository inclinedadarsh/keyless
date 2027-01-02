//! Keyless's speech engine: TinyASR behind a small surface the Android app can call.

use std::sync::Arc;

use tinyasr::lid::Mode;
use tinyasr::{Event, Models, Options, SAMPLE_RATE, Session, Transcription, Vad, VadState, Word};

#[cfg(target_os = "android")]
mod android;
pub mod grammar;

/// How strongly the user's own words are preferred (tinyasr's default is 1.3).
const WORD_SCORE: f32 = 1.5;
/// tinyasr drops phrases past this many.
const MAX_WORDS: usize = 64;
const VAD_CHUNK: usize = 512;
const VOICE: (f32, f32) = (0.5, 0.35);
const SOFT_VOICE: (f32, f32) = (0.10, 0.06);
const MIN_SPEECH: usize = SAMPLE_RATE as usize / 5;
const ENDING: usize = SAMPLE_RATE as usize * 6 / 10;
const MISSED_AFTER: f32 = 0.5;
const SENTENCE_ENDS: [char; 9] = ['!', '?', '。', '！', '？', '।', '።', '։', '؟'];
const BLIP_GAP: usize = SAMPLE_RATE as usize * 3 / 10;
const SHORT: usize = SAMPLE_RATE as usize * 4;
const REST: usize = SAMPLE_RATE as usize * 3 / 10;

pub struct Engine {
    models: Arc<Models>,
    vad: Arc<Vad>,
}

impl Engine {
    pub fn load(asr: &str, vad: &str, para: Option<&str>, threads: usize) -> Result<Engine, String> {
        let mut m = Models::load_file(asr, vad).map_err(|e| format!("cannot load the speech model: {e}"))?;
        // Paragraphs are a nicety: dictation must work without them.
        if let Some(p) = para {
            let _ = m.set_para_file(Some(p.as_ref()));
        }
        m.set_threads(threads.max(1));
        let vad = Vad::from_onnx(&std::fs::read(vad).map_err(|e| e.to_string())?)?;
        Ok(Engine { models: Arc::new(m), vad: Arc::new(vad) })
    }

    pub fn langs(&self) -> Vec<String> {
        self.models.langs().into_iter().map(String::from).collect()
    }

    pub fn dictate(&self, lang: &str, words: &[String], beam: usize, live: bool) -> Result<Dictation, String> {
        let models = Arc::clone(&self.models);
        // SAFETY: `models` lives on the heap and is only ever read. The Arc kept in `Dictation` outlives both
        // borrowers, which are declared, and so dropped, before it.
        let m: &'static Models = unsafe { &*Arc::as_ptr(&models) };
        let words: Vec<&str> = words.iter().map(|w| w.trim()).filter(|w| !w.is_empty()).take(MAX_WORDS).collect();
        let mut full = Transcription::new(m, lang, beam)?;
        full.set_context_phrases(&words, WORD_SCORE);
        let careful = Careful {
            models: m,
            lang: lang.to_string(),
            words: words.iter().map(|w| w.to_string()).collect(),
            beam,
            audio: Vec::new(),
            from: 0,
            covered: 0,
            draft: Vec::new(),
        };
        let live = if live {
            let start = std::time::Instant::now();
            let clock: Box<dyn Fn() -> f64 + Send> = Box::new(move || start.elapsed().as_secs_f64());
            // Cheap while a sentence is open: this text is only looked at.
            let mut s = Session::new(m, lang, Options { clock: Some(clock), beam, low_cpu: true, ..Default::default() })?;
            s.set_context_phrases(&words, WORD_SCORE);
            Some(s)
        } else {
            None
        };
        Ok(Dictation {
            careful: live.is_some().then_some(careful),
            full,
            live,
            words: Vec::new(),
            shown: Vec::new(),
            open: Vec::new(),
            unheard: Vec::new(),
            samples: 0,
            pause: Pause::new(voice_levels(lang)),
            vad: Arc::clone(&self.vad),
            _models: models,
        })
    }
}

/// One recording. `full` writes the text that is kept, sentence by sentence while the person is still speaking, so
/// little is left to do at the end. `live` only feeds the preview.
pub struct Dictation {
    careful: Option<Careful>,
    full: Transcription<'static>,
    live: Option<Session<'static>>,
    words: Vec<Word>,
    shown: Vec<Word>,
    open: Vec<Word>,
    unheard: Vec<f32>,
    samples: usize,
    pause: Pause,
    vad: Arc<Vad>,
    _models: Arc<Models>,
}

struct Careful {
    models: &'static Models,
    lang: String,
    words: Vec<String>,
    beam: usize,
    audio: Vec<f32>,
    from: usize,
    covered: usize,
    draft: Vec<Word>,
}

impl Careful {
    fn hear(&mut self, pcm: &[f32], finished: &[Word], quiet: usize, behind: bool) {
        self.audio.extend_from_slice(pcm);
        let done = finished.last().map_or(0.0, |w| w.end);
        self.draft.retain(|w| w.start >= done);
        let from = ((done * SAMPLE_RATE as f32) as usize).min(self.from + self.audio.len());
        if from > self.from {
            self.audio.drain(..from - self.from);
            self.from = from;
        }
        let heard = self.from + self.audio.len();
        let resting = quiet >= REST && self.covered < heard.saturating_sub(quiet) + REST;
        if behind || !resting {
            return;
        }
        self.decode(done);
        self.covered = heard;
    }

    fn decode(&mut self, done: f32) {
        let Ok(mut again) = Transcription::new(self.models, &self.lang, self.beam) else { return };
        let words: Vec<&str> = self.words.iter().map(String::as_str).collect();
        again.set_context_phrases(&words, WORD_SCORE);
        again.push(&self.audio);
        again.push(&[0.0; ENDING]);
        again.finish();
        let offset = self.from as f32 / SAMPLE_RATE as f32;
        self.draft.clear();
        while let Some(ws) = again.next() {
            self.draft.extend(ws.into_iter().map(|mut w| {
                w.start += offset;
                w.end += offset;
                w
            }).filter(|w| w.start >= done));
        }
    }
}

fn voice_levels(lang: &str) -> (f32, f32) {
    if lang.split('-').next() == Some("ar") { SOFT_VOICE } else { VOICE }
}

#[derive(Default)]
struct Pause {
    on: f32,
    off: f32,
    state: VadState,
    waiting: Vec<f32>,
    voiced: bool,
    burst: usize,
    gap: usize,
    spoken: usize,
    quiet: usize,
}

impl Pause {
    fn new((on, off): (f32, f32)) -> Pause {
        Pause { on, off, ..Pause::default() }
    }

    fn hear(&mut self, vad: &Vad, pcm: &[f32]) {
        self.waiting.extend_from_slice(pcm);
        let whole = self.waiting.len() / VAD_CHUNK * VAD_CHUNK;
        let ready: Vec<f32> = self.waiting.drain(..whole).collect();
        for chunk in ready.chunks_exact(VAD_CHUNK) {
            let p = vad.chunk(&mut self.state, chunk);
            self.note(p);
        }
    }

    fn note(&mut self, p: f32) {
        self.voiced = p > self.on || (self.voiced && p > self.off);
        if self.voiced {
            self.burst += VAD_CHUNK;
            self.spoken += VAD_CHUNK;
            self.gap = 0;
            if self.burst >= MIN_SPEECH {
                self.quiet = 0;
            }
        } else {
            self.gap += VAD_CHUNK;
            self.quiet += VAD_CHUNK;
        }
        if self.gap > BLIP_GAP {
            self.burst = 0;
            if self.spoken < MIN_SPEECH {
                self.spoken = 0;
            }
        }
    }

    fn seconds(&self) -> f32 {
        self.quiet as f32 / SAMPLE_RATE as f32
    }
}

impl Dictation {
    /// Hears more audio (16 kHz mono).
    pub fn push(&mut self, pcm: &[f32]) {
        self.hear(pcm, false);
    }

    pub fn push_behind(&mut self, pcm: &[f32]) {
        self.hear(pcm, true);
    }

    fn hear(&mut self, pcm: &[f32], behind: bool) {
        self.samples += pcm.len();
        self.pause.hear(&self.vad, pcm);
        self.full.push(pcm);
        while let Some(ws) = self.full.next() {
            self.words.extend(ws);
        }
        if let Some(s) = &mut self.live {
            self.unheard.extend_from_slice(pcm);
            if !behind {
                let events = s.push(&self.unheard);
                self.unheard.clear();
                self.show(events);
            }
        }
        if let Some(careful) = &mut self.careful {
            careful.hear(pcm, &self.words, self.pause.quiet, behind);
        }
    }

    fn show(&mut self, events: Vec<Event>) {
        for e in events {
            match e {
                Event::Commit(ws) => {
                    self.shown.extend(ws);
                    self.open.clear();
                }
                Event::Replace(ws) => self.shown = ws,
                Event::Partial { open, tail } => {
                    self.open = open;
                    self.open.extend(tail);
                }
                Event::Eou { .. } => {}
            }
        }
    }

    /// What has been heard so far, for display only.
    pub fn preview(&self) -> String {
        let draft = self.careful.as_ref().map_or(&[][..], |c| &c.draft);
        let sure: Vec<Word> = self.words.iter().chain(draft).cloned().collect();
        let covered = self.careful.as_ref().map_or(0.0, |c| c.covered as f32 / SAMPLE_RATE as f32);
        text(caption(&sure, self.shown.iter().chain(&self.open).filter(|w| w.start >= covered)))
    }

    /// Ends the recording and returns the whole text.
    pub fn finish(mut self) -> String {
        if self.samples < SHORT && !self.unheard.is_empty() {
            self.hear(&[], false);
        }
        if let Some(careful) = &mut self.careful
            && careful.covered + self.pause.quiet >= self.samples + REST
            && self.pause.spoken >= MIN_SPEECH
            && !careful.draft.is_empty()
        {
            self.words.append(&mut careful.draft);
            self.shown.append(&mut self.open);
            return text(with_missed_ending(&self.words, &self.shown));
        }
        self.full.push(&[0.0; ENDING]);
        self.finish_at(f32::INFINITY)
    }

    pub fn finish_at(mut self, seconds: f32) -> String {
        self.full.finish();
        while let Some(ws) = self.full.next() {
            self.words.extend(ws);
        }
        self.shown.append(&mut self.open);
        if self.pause.spoken < MIN_SPEECH {
            self.shown.clear();
        }
        text(with_missed_ending(&self.words, &self.shown).filter(|w| w.start < seconds))
    }

    pub fn quiet(&self) -> f32 {
        self.pause.seconds()
    }

    pub fn spoken(&self) -> f32 {
        self.pause.spoken as f32 / SAMPLE_RATE as f32
    }

    pub fn seconds(&self) -> f32 {
        self.samples as f32 / SAMPLE_RATE as f32
    }
}

fn with_missed_ending<'a>(full: &'a [Word], live: &'a [Word]) -> impl Iterator<Item = &'a Word> {
    let from = full.last().map_or(0.0, |w| w.end + MISSED_AFTER);
    full.iter().chain(live.iter().filter(move |w| w.start >= from))
}

fn caption<'a>(full: &'a [Word], live: impl Iterator<Item = &'a Word>) -> impl Iterator<Item = &'a Word> {
    let from = full.last().map_or(0.0, |w| w.end);
    full.iter().chain(live.filter(move |w| w.start >= from))
}

fn text<'a>(words: impl IntoIterator<Item = &'a Word>) -> String {
    let mut out = String::new();
    append(words, &mut out);
    without_stray_marks(out.trim())
}

fn without_stray_marks(text: &str) -> String {
    let mut out = String::with_capacity(text.len());
    let (mut quoted, mut dropped) = (false, false);
    for c in text.chars() {
        let last = out.chars().next_back();
        let after_end = last.is_some_and(|l| l == '.' || SENTENCE_ENDS.contains(&l));
        let opens = c == '\'' && last.is_none_or(char::is_whitespace);
        let stray_quote = c == '\'' && after_end && !quoted;
        let second_stop = c == '.' && (dropped || last.is_some_and(|l| SENTENCE_ENDS.contains(&l)));
        dropped = stray_quote;
        if !stray_quote && !second_stop {
            quoted = opens || (quoted && !(c == '\'' && after_end));
            out.push(c);
        }
    }
    out
}

/// Words with their spaces. A line break stands alone: no spaces around it.
fn append<'a>(ws: impl IntoIterator<Item = &'a Word>, out: &mut String) {
    for w in ws {
        let broken = w.text.starts_with('\n') || out.ends_with('\n');
        if !out.is_empty() && !w.join && !broken {
            out.push(' ');
        }
        out.push_str(&w.text);
    }
}

/// Which of `candidates` is spoken, or None when nothing was said.
pub struct Detector(tinyasr::lid::Model);

impl Detector {
    pub fn load(model: &str, vad: &str, threads: usize) -> Result<Detector, String> {
        let mut m = tinyasr::lid::Model::from_file(model).map_err(|e| format!("cannot load the language detector: {e}"))?;
        let vad = std::fs::read(vad).map_err(|e| e.to_string())?;
        m.set_vad(&vad)?;
        m.set_threads(threads.max(1));
        Ok(Detector(m))
    }

    pub fn detect(&self, pcm: &[f32], candidates: &[&str], current: &str) -> Option<(String, f32, f32)> {
        let m = &self.0;
        let speech = m.speech(pcm);
        let speech = speech.as_deref().unwrap_or(pcm);
        if speech.is_empty() {
            return None;
        }
        let probs = m.restrict(&m.predict_parallel(speech, Mode::Fast), candidates);
        let of = |code: &str| m.languages().iter().zip(&probs).filter(|(l, _)| same_spoken_language(l, code)).map(|(_, &p)| p).reduce(f32::max);
        let (lang, p) = candidates.iter().filter_map(|c| Some((*c, of(c)?))).reduce(|a, b| if b.1 > a.1 { b } else { a })?;
        let rival = if same_spoken_language(lang, current) { 0.0 } else { of(current).unwrap_or(0.0) };
        Some((lang.to_string(), p, p / (p + rival).max(f32::MIN_POSITIVE)))
    }
}

fn same_spoken_language(a: &str, b: &str) -> bool {
    let base = |s: &str| s.split('-').next().unwrap_or("").to_ascii_lowercase();
    a.eq_ignore_ascii_case(b) || (base(a) == base(b) && (!a.contains('-') || !b.contains('-')))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn w(text: &str, join: bool) -> Word {
        Word { text: text.into(), start: 0.0, end: 0.0, join }
    }

    const TALK: f32 = 0.9;
    const HUSH: f32 = 0.1;

    fn quiet_after(steps: &[(f32, f32)]) -> f32 {
        quiet_after_in("en", steps)
    }

    fn quiet_after_in(lang: &str, steps: &[(f32, f32)]) -> f32 {
        let mut pause = Pause::new(voice_levels(lang));
        for &(probability, seconds) in steps {
            for _ in 0..(seconds * SAMPLE_RATE as f32) as usize / VAD_CHUNK {
                pause.note(probability);
            }
        }
        pause.seconds()
    }

    fn said(words: &[(&str, f32)]) -> Vec<Word> {
        words.iter().map(|&(text, start)| Word { start, end: start + 0.3, ..w(text, false) }).collect()
    }

    #[test]
    fn a_short_sentence_on_screen_is_not_lost_at_the_end() {
        let live = said(&[("Send", 0.4), ("it.", 0.8), ("Thanks.", 2.5)]);
        assert_eq!(text(with_missed_ending(&[], &live)), "Send it. Thanks.");
        assert_eq!(text(with_missed_ending(&said(&[("Sent", 0.4), ("it.", 0.8)]), &live)), "Sent it. Thanks.");
        assert_eq!(text(with_missed_ending(&said(&[("Sent", 0.4), ("it.", 0.8), ("Thank", 2.4)]), &live)), "Sent it. Thank");
    }

    #[test]
    fn spoken_languages_and_their_codes() {
        assert!(same_spoken_language("hi", "hi-Deva") && same_spoken_language("ku-Sorani", "ku") && same_spoken_language("en", "EN"));
        assert!(!same_spoken_language("ku-Sorani", "ku-Kurmanji") && !same_spoken_language("hi", "mr-Deva"));
    }

    #[test]
    fn quiet_counts_from_the_last_word() {
        assert!((quiet_after(&[(TALK, 1.0), (HUSH, 3.1)]) - 3.0).abs() < 0.15);
        assert_eq!(quiet_after(&[(TALK, 1.0), (HUSH, 2.5), (TALK, 0.3)]), 0.0);
        assert!(quiet_after(&[(TALK, 1.0), (HUSH, 2.5), (TALK, 0.3), (HUSH, 1.0)]) < 1.1);
    }

    #[test]
    fn quiet_counts_from_the_start_when_nobody_speaks() {
        assert!(quiet_after(&[(HUSH, 3.1)]) > 3.0);
    }

    #[test]
    fn a_click_does_not_restart_the_count() {
        assert!(quiet_after(&[(HUSH, 1.1), (TALK, 0.07)].repeat(3)) > 3.0);
        assert!(quiet_after(&[(TALK, 1.0), (HUSH, 2.0), (TALK, 0.07), (HUSH, 1.1)]) > 3.0);
    }

    #[test]
    fn soft_arabic_is_speech() {
        for lang in ["ar", "ar-EG"] {
            assert_eq!(quiet_after_in(lang, &[(TALK, 1.0), (0.04, 0.5), (0.2, 5.0)]), 0.0);
            assert!(quiet_after_in(lang, &[(0.2, 1.0), (0.03, 3.1)]) > 2.9);
        }
        assert!(quiet_after(&[(TALK, 1.0), (0.2, 5.0)]) > 4.0);
    }

    #[test]
    fn a_word_that_fades_is_still_a_word() {
        assert_eq!(quiet_after(&[(TALK, 1.0), (0.4, 3.0)]), 0.0);
    }

    #[test]
    fn spaces_and_breaks() {
        let mut s = String::new();
        append(&[w("Hello,", false), w("world.", false), w("\n\n", true), w("Next", false), w("one", false)], &mut s);
        assert_eq!(s, "Hello, world.\n\nNext one");
        s.clear();
        append(&[w("你", false), w("好", true)], &mut s);
        assert_eq!(s, "你好");
    }

    #[test]
    fn a_finished_sentence_is_corrected_while_the_next_one_is_spoken() {
        let full = said(&[("Ask", 0.2), ("Nexdash.", 0.6)]);
        let live = said(&[("Ask", 0.2), ("next", 0.5), ("dash.", 0.8), ("Then", 1.8), ("go", 2.1)]);
        assert_eq!(text(caption(&full, live.iter())), "Ask Nexdash. Then go");
        assert_eq!(text(caption(&[], live.iter())), "Ask next dash. Then go");
    }

    #[test]
    fn stray_marks_after_a_sentence_are_dropped() {
        for (heard, written) in [
            ("അവസാനിച്ചു.'", "അവസാനിച്ചു."),
            ("അവസാനിച്ചു.'.", "അവസാനിച്ചു."),
            ("ఉంది.' అది కూడా.'.", "ఉంది. అది కూడా."),
            ("しやすくなります。.", "しやすくなります。"),
            ("አሉ።.", "አሉ።"),
            ("փողոցները։.", "փողոցները։"),
        ] {
            assert_eq!(text(&said(&[(heard, 0.2)])), written);
        }
    }

    #[test]
    fn marks_that_belong_to_the_text_stay() {
        for written in ["He said 'go.' Then left.", "'Go!' 'No.'", "the dogs' bowl. It's 5 o'clock.", "Wait...", "v1.2.3", "Really?!"] {
            assert_eq!(text(&said(&[(written, 0.2)])), written);
        }
    }
}
