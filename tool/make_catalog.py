#!/usr/bin/env python3
"""Writes android/app/src/main/assets/packs.json, the language packs Keyless can download.

usage: make_catalog.py langs.tsv        (from: cargo run --release --example langs -- silero_vad.onnx *.tzf)
Sizes and checksums come from the pinned Hugging Face revision, so a download is always the file checked here."""
import json, os, sys, urllib.request

REPO, REV = "TelegramMessenger/TinyASR", "92e3cd22052e233b2eec70f91f5fafb6ceda338b"
BUNDLED = {"en", "en-ru-uk"}
# A code several packs have is taken from the pack that is not listed here.
SKIP = {("en-ru-uk", "en"), ("en-es-it-pt", "en"), ("en-fa", "en"), ("en-km", "en"), ("uz", "en"), ("en-fa", "fa"), ("gu-bn-pa-si-or-as", "bn")}
NAMES = {
 "am": ("Amharic", "አማርኛ"), "ar": ("Arabic", "العربية"), "ar-EG": ("Arabic (Egypt)", "العربية"), "ar-Levantine": ("Arabic (Levant)", "العربية"),
 "ar-Gulf": ("Arabic (Gulf)", "العربية"), "ar-IQ": ("Arabic (Iraq)", "العربية"), "ar-MA": ("Arabic (Morocco)", "العربية"), "ar-DZ": ("Arabic (Algeria)", "العربية"),
 "ar-TN": ("Arabic (Tunisia)", "العربية"), "ar-LY": ("Arabic (Libya)", "العربية"), "ar-SD": ("Arabic (Sudan)", "العربية"), "ar-YE": ("Arabic (Yemen)", "العربية"),
 "ar-MR": ("Arabic (Mauritania)", "العربية"), "be": ("Belarusian", "Беларуская"), "bg": ("Bulgarian", "Български"), "sr": ("Serbian (Cyrillic)", "Српски"),
 "sr_latn": ("Serbian (Latin)", "Srpski"), "hr": ("Croatian", "Hrvatski"), "bs": ("Bosnian", "Bosanski"), "sl": ("Slovenian", "Slovenščina"), "mk": ("Macedonian", "Македонски"),
 "bn": ("Bengali", "বাংলা"), "el": ("Greek", "Ελληνικά"), "en": ("English", "English"), "es": ("Spanish", "Español"), "it": ("Italian", "Italiano"), "pt": ("Portuguese", "Português"),
 "fa": ("Persian", "فارسی"), "km": ("Khmer", "ខ្មែរ"), "ru": ("Russian", "Русский"), "uk": ("Ukrainian", "Українська"), "fr": ("French", "Français"), "de": ("German", "Deutsch"),
 "gu": ("Gujarati", "ગુજરાતી"), "pa": ("Punjabi", "ਪੰਜਾਬੀ"), "si": ("Sinhala", "සිංහල"), "or": ("Odia", "ଓଡ଼ିଆ"), "as": ("Assamese", "অসমীয়া"), "he": ("Hebrew", "עברית"),
 "hi": ("Hindi", "हिन्दी, English words in English"), "hi-Deva": ("Hindi (Devanagari only)", "हिन्दी"), "mr": ("Marathi", "मराठी, English words in English"),
 "mr-Deva": ("Marathi (Devanagari only)", "मराठी"), "ur": ("Urdu", "اردو"), "hu": ("Hungarian", "Magyar"), "fi": ("Finnish", "Suomi"), "et": ("Estonian", "Eesti"),
 "id": ("Indonesian", "Bahasa Indonesia"), "ms": ("Malay", "Bahasa Melayu"), "ja": ("Japanese", "日本語"), "ja-Hira": ("Japanese (Hiragana)", "ひらがな"), "ja-Kana": ("Japanese (Katakana)", "カタカナ"),
 "ka": ("Georgian", "ქართული"), "hy": ("Armenian", "Հայերեն"), "kk": ("Kazakh", "Қазақша"), "ky": ("Kyrgyz", "Кыргызча"), "ko": ("Korean", "한국어"),
 "ku-Kurmanji": ("Kurdish (Kurmanji)", "Kurmancî"), "ku-Sorani": ("Kurdish (Sorani)", "سۆرانی"), "lt": ("Lithuanian", "Lietuvių"), "lv": ("Latvian", "Latviešu"),
 "mn": ("Mongolian", "Монгол"), "my": ("Burmese", "မြန်မာ"), "nl": ("Dutch", "Nederlands"), "sv": ("Swedish", "Svenska"), "no-Bokmål": ("Norwegian (Bokmål)", "Norsk bokmål"),
 "no-Nynorsk": ("Norwegian (Nynorsk)", "Norsk nynorsk"), "da": ("Danish", "Dansk"), "is": ("Icelandic", "Íslenska"), "af": ("Afrikaans", "Afrikaans"), "pl": ("Polish", "Polski"),
 "cs": ("Czech", "Čeština"), "sk": ("Slovak", "Slovenčina"), "ro": ("Romanian", "Română"), "sq": ("Albanian", "Shqip"), "ta": ("Tamil", "தமிழ்"), "te": ("Telugu", "తెలుగు"),
 "kn": ("Kannada", "ಕನ್ನಡ"), "ml": ("Malayalam", "മലയാളം"), "tg": ("Tajik", "Тоҷикӣ"), "th": ("Thai", "ไทย"), "lo": ("Lao", "ລາວ"), "tk": ("Turkmen", "Türkmençe"),
 "tr": ("Turkish", "Türkçe"), "az": ("Azerbaijani", "Azərbaycanca"), "tt": ("Tatar", "Татарча"), "ba": ("Bashkir", "Башҡортса"), "uz-Latn": ("Uzbek (Latin)", "Oʻzbekcha"),
 "uz-Latin-Russian": ("Uzbek (Latin, Russian words in Russian)", "Oʻzbekcha"), "uz-Cyrl": ("Uzbek (Cyrillic)", "Ўзбекча"), "vi": ("Vietnamese", "Tiếng Việt"), "yue": ("Cantonese", "粵語"),
 "zh-Hans": ("Chinese (Simplified)", "简体中文"), "zh-Hant": ("Chinese (Traditional)", "繁體中文"),
}
files = {f["path"]: f for f in json.load(urllib.request.urlopen(f"https://huggingface.co/api/models/{REPO}/tree/{REV}/models"))}
packs, seen = [], set()
for line in open(sys.argv[1], encoding="utf-8"):
    pack, codes = line.rstrip("\n").split("\t")
    f = files[f"models/{pack}.tzf.gz"]
    langs = []
    for c in codes.split(","):
        if (pack, c) in SKIP: continue
        assert c not in seen, c
        seen.add(c)
        langs.append({"code": c, "name": NAMES[c][0], "native": NAMES[c][1]})
    if langs:
        packs.append({"id": pack, "bytes": f["size"], "sha256": f["lfs"]["oid"], "bundled": pack in BUNDLED, "languages": langs})
assert seen == set(NAMES), seen ^ set(NAMES)
out = os.path.join(os.path.dirname(__file__), "../android/app/src/main/assets/packs.json")
os.makedirs(os.path.dirname(out), exist_ok=True)
json.dump({"base": f"https://huggingface.co/{REPO}/resolve/{REV}/models/", "packs": packs}, open(out, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print(len(packs), "packs", len(seen), "languages")
