use std::cell::RefCell;

use harper_core::linting::{LintGroup, LintKind, Linter};
use harper_core::spell::FstDictionary;
use harper_core::{Dialect, Document};

const LONGEST: usize = 5000;
const MAY_REPEAT: [&str; 2] = ["had had", "that that"];
const TOO_EAGER: [&str; 2] = ["SpellCheck", "CompoundNouns"];

thread_local! {
    static RULES: RefCell<Option<LintGroup>> = const { RefCell::new(None) };
}

pub fn fix(text: &str) -> String {
    if text.len() > LONGEST || !text.contains(' ') {
        return text.to_owned();
    }
    RULES.with_borrow_mut(|rules| {
        let rules = rules.get_or_insert_with(|| {
            let mut rules = LintGroup::new_curated(FstDictionary::curated(), Dialect::American);
            TOO_EAGER.iter().for_each(|name| rules.config.set_rule_enabled(name, false));
            rules
        });
        let once = pass(rules, text);
        if once == text { once } else { pass(rules, &once) }
    })
}

fn pass(rules: &mut LintGroup, text: &str) -> String {
    let doc = Document::new_plain_english(text, &FstDictionary::curated());
    let mut chars: Vec<char> = text.chars().collect();
    let mut lints = rules.lint(&doc);
    lints.retain(|l| {
        use LintKind::*;
        let wanted = matches!(l.lint_kind, Agreement | Grammar | Repetition | WordChoice | Usage | Miscellaneous | Eggcorn);
        let said: String = chars[l.span.start..l.span.end].iter().collect::<String>().to_lowercase();
        wanted && !MAY_REPEAT.contains(&said.as_str()) && !l.suggestions.is_empty() && !is_name(&chars, l.span.start, l.span.end)
    });
    lints.sort_by_key(|l| (std::cmp::Reverse(l.span.start), l.priority));
    let mut from = chars.len() + 1;
    for l in lints {
        if l.span.end < from {
            from = l.span.start;
            l.suggestions[0].apply(l.span, &mut chars);
        }
    }
    chars.into_iter().collect()
}

fn is_name(text: &[char], from: usize, to: usize) -> bool {
    let opens = text[..from].iter().rev().find(|c| !c.is_whitespace()).is_none_or(|c| ".?!".contains(*c));
    text[from..to].iter().enumerate().any(|(i, c)| {
        let alone = text[from..to].get(i + 1).is_none_or(|n| !n.is_alphanumeric()) && (i == 0 || text[from + i - 1] == ' ');
        c.is_ascii_digit() || (c.is_uppercase() && !(opens && i == 0) && !(*c == 'I' && alone))
    })
}

#[cfg(test)]
mod tests {
    use super::fix;

    #[test]
    fn grammar_mistakes_are_fixed() {
        for (said, fixed) in [
            ("He don't like the new design.", "He doesn't like the new design."),
            ("She have a apple on the desk.", "She has an apple on the desk."),
            ("I should of told you about it.", "I should have told you about it."),
            ("I has two questions.", "I have two questions."),
            ("How how does it work?", "How does it work?"),
            ("Tell them it must work in a Orca terminal.", "Tell them it must work in an Orca terminal."),
            ("He is better then me.", "He is better than me."),
        ] {
            assert_eq!(fix(said), fixed);
        }
    }

    #[test]
    fn correct_text_and_names_stay_as_they_are() {
        for said in [
            "", "Hi", "ok", "I work in Nexdash and look for flats on Kleinanzeigen.", "Run the tests and rebase the branch onto main.",
            "Install it over the same keyless app.", "It lets you talk while you walk.", "Their office is over there, and they're closed.",
            "Bump it to version 0.9.2 and open the APK on the S23.", "I had had enough, and that that was fine.",
            "Could you send me the report by Friday?", "The café is «open», isn't it? 👍",
        ] {
            assert_eq!(fix(said), said);
        }
    }

    #[test]
    fn a_very_long_text_is_left_alone() {
        let long = "He don't know. ".repeat(500);
        assert_eq!(fix(&long), long);
    }
}
