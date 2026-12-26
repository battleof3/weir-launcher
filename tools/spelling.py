#!/usr/bin/env python3
"""Lists British spellings in the repository (names of files included), outside the exceptions kept on purpose.

    tools/spelling.py                # every word found, with its American form; exit status 1 when there is any
    tools/spelling.py docs tools     # only these paths
    tools/spelling.py --exceptions   # what the exceptions below let pass, to see whether each is still needed

Names are taken apart (favouriteRow, max_colour), so identifiers are checked like text. Only tracked and new, not ignored files are
read. What stays British and why: docs/DECISIONS.md, "American spelling"; the list below must say the same.
"""
import collections, fnmatch, functools, os, re, subprocess, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# (path pattern, regular expression for the word or None for the whole file, why). The words are tried on the line, not on the part.
EXCEPTIONS = [
    ("app/src/main/kotlin/dev/cleanroom/launcher/data/Db.kt", r'FAVORITES = "favourites"', "the table's name on every device"),
    ("app/src/test/kotlin/dev/cleanroom/launcher/data/StoredNamesTest.kt", r"FROM favourites", "the same table, read past the launcher's code"),
    ("tools/*", r"(?i)\b(from|into|table|table if exists) favourites", "the same table, filled by the test tools"),
    ("app/src/main/res/values-en-rGB/*.xml", r">[^<]*<", "the texts for phones set to British English"),
    ("app/src/main/kotlin/dev/cleanroom/launcher/search/CuratedPages.kt", r'", "[^"]*"', "search words: a page is found by either spelling"),
    ("app/src/main/assets/settings_index/settings_index.json", None, "Android's own texts and keywords"),
    ("app/src/test/kotlin/dev/cleanroom/launcher/SpellingTest.kt", None, "the words this test looks for"),
    ("tools/spelling.py", None, "the words this check looks for"),
    ("docs/CREDITS.md", r"open-meteo\.com/en/licence", "an address"),
    ("docs/DECISIONS.md", r"table `favourites`|`(optimisation|colour|aeroplane|onCancelled|isResizeable)`", "named in \"American spelling\""),
    ("docs/history/QUESTIONS-answered-r1-r14.md", r'"their usual Latin romanisation"', "quoted from the specification"),
    ("docs/history/worker-notes/r7-look.md", r"`favourites_hint` kept", "tells that the old name was kept then"),
    ("docs/history/DECISIONS-r1-r14.md", r'"(optimisation|colour|aeroplane)"|`favourites`', "the spelling itself is the subject"),
    ("docs/history/STATUS-r1-r14.md", r'"Colour"', "the spelling itself is the subject"),
    ("docs/history/worker-notes/r8-search.md", r'"(optimisation|Colour)"', "the spelling itself is the subject"),
    ("docs/screenshots/*.txt", None, "raw logs"),
    ("docs/history/worker-notes/*.txt", None, "raw measurements"),
]

# ---------------------------------------------------------------- the words
# Part of a word -> its American form. Found anywhere in a word.
PARTS = {
    "favour": "favor", "colour": "color", "behaviour": "behavior", "neighbour": "neighbor", "honour": "honor", "flavour": "flavor",
    "harbour": "harbor", "labour": "labor", "rumour": "rumor", "vapour": "vapor", "armour": "armor", "endeavour": "endeavor",
    "humour": "humor", "odour": "odor", "parlour": "parlor", "saviour": "savior", "splendour": "splendor", "tumour": "tumor",
    "vigour": "vigor", "rigour": "rigor", "clamour": "clamor", "demeanour": "demeanor", "candour": "candor", "valour": "valor",
    "savour": "savor", "glamour": "glamor", "succour": "succor", "fervour": "fervor", "ardour": "ardor",
    "grey": "gray", "licence": "license", "judgement": "judgment", "acknowledgement": "acknowledgment", "manoeuvr": "maneuver",
    "aluminium": "aluminum", "artefact": "artifact", "sceptic": "skeptic", "aeroplane": "airplane", "anticlockwise": "counterclockwise",
    "pyjama": "pajama", "sulph": "sulf", "jewellery": "jewelry", "catalogue": "catalog", "analogue": "analog",
    "mould": "mold", "plough": "plow", "draught": "draft", "defence": "defense", "offence": "offense", "pretence": "pretense",
    "speciality": "specialty", "orientated": "oriented", "sizeable": "sizable", "likeable": "likable", "useable": "usable",
    "moveable": "movable", "skilful": "skillful", "wilful": "willful", "instalment": "installment", "furore": "furor", "encyclopaed": "encycloped",
    "paediatr": "pediatr", "anaesth": "anesth", "carburett": "carburet", "mollusc": "mollusk", "disc ": "disk ",
}
# A whole word (with an ending) -> its American form.
WHOLE = [(re.compile(p + "$"), r) for p, r in [
    (r"(.*)(cent|met|lit|fib|theat|calib|lust|spect|somb|meag|sab|och)re(s?)", r"\1\2er\3"), (r"(.*)(cent|theat|calib|fib)red", r"\1\2ered"), (r"(.*)centring", r"\1centering"),
    (r"(.*)(cance|labe|trave|mode|signa|leve|channe|tunne|tota|dia|fue|marve|pane|penci|equa|initia|marsha|riva|spira|counse|shove|swive|tria|jewe|drive|grave|parce|unrave|chise)ll(ed|ing|ings|er|ers|or|ors|ous)", r"\1\2l\3"),
    (r"(.*)(anal|paral|catal|dial|hydrol)ys(e|ed|er|ers|ing)", r"\1\2yz\3"),
    (r"(to|after|up|down|for|back|in|out|on|home|sky|north|south|east|west)wards", r"\1ward"),
    (r"(focus|bias)s(ed|es|ing)", r"\1\2"), (r"(benefit|target|format|pivot|combat|credit|edit|limit|visit|profit)t(ed|ing)", None),
    (r"maths", "math"), (r"mum(s?)", r"mom\1"), (r"whilst", "while"), (r"amongst", "among"), (r"amidst", "amid"), (r"kerb(s?)", r"curb\1"), (r"tyre(s?)", r"tire\1"),
    (r"programme(s?)", r"program\1"), (r"cheque(s?)", r"check\1"), (r"storey(s?)", r"story"), (r"cosy", "cozy"), (r"cosier", "cozier"), (r"ageing", "aging"), (r"practis(e|ed|es|ing)", r"practic\1"),
    (r"(learn|burn|spoil|spel|smel|dream|lean|leap)t", None), (r"(fulfil|enrol|distil|instil|enthral)(s?)", r"\1l\2"), (r"(fulfil|enrol|instal|distil)ment(s?)", r"\1lment\2"),
    (r"gaol(s?)", r"jail\1"), (r"tonne(s?)", None), (r"(kilo|milli|centi|nano|micro)?gramme(s?)", r"\1gram\2"), (r"routeing", "routing"), (r"titbit(s?)", r"tidbit\1"),
    (r"yoghurt(s?)", r"yogurt\1"), (r"moult(s|ed|ing)?", r"molt\1"), (r"smoulder(s|ed|ing)?", r"smolder\1"), (r"connexion(s?)", r"connection\1"), (r"disc(s?)", None),
]]
FINE = {"formatted", "formatting", "discs", "disc", "ochre"}  # American too, or both ("disc" for a round shape)
# -ise, -isation: every word but those that are spelled so everywhere.
ISE = re.compile(r"(.+)is(e|ed|es|er|ers|ing|ingly|ation|ations|ational|able)$")
ISE_FINE = re.compile(r"(un|non|pre|re|over|dis|mis|en)?(advert|adv|appr|ar|sunr|moonr|highr|upr|r|compr|comprom|conc|prec|prem|prom|dem|surm|desp|dev|improv|telev"
    r"|superv|rev|v|po|no|ra|pra|appra|bra|bru|cru|gu|disgu|exerc|exc|inc|circumc|franch|merchand|chast|enterpr|surpr|pr|repr|expert|treat|parad"
    r"|w|likew|otherw|clockw|counterclockw|lengthw|edgew|stepw|pairw|cha|lia|mayonna|mala|turquo|torto|porpo|val|an|cer|prom)")
FINE_NOUNS = {"analyses", "emphases", "crises", "oases", "bases"}
WORD = re.compile(r"[A-Z]+(?![a-zÀ-ÿ])|[A-Z]?[a-zß-ÿ]+")


@functools.lru_cache(None)
def american(word):
    """The American form of a lower-case word ("?" when it has to be worked out), or None when the word is fine."""
    w = word.lower()
    if w in FINE or w in FINE_NOUNS:
        return None
    for b, a in PARTS.items():
        if b in w:
            return w.replace(b, a)
    for p, a in WHOLE:
        if p.match(w):
            return p.sub(a, w) if a else "?"
    m = ISE.match(w)
    if m and len(m[1]) > 1 and not ISE_FINE.fullmatch(m[1]):
        return m[1] + "iz" + m[2]
    return None


# ---------------------------------------------------------------- the files
def files(paths):
    out = subprocess.run(["git", "ls-files", "-z", "--cached", "--others", "--exclude-standard", "--", *paths], cwd=ROOT, capture_output=True, text=True, check=True).stdout
    return [f for f in out.split("\0") if f and os.path.isfile(os.path.join(ROOT, f))]


def excused(path, line, start, end):
    for i, (glob, words, _) in enumerate(EXCEPTIONS):
        if fnmatch.fnmatch(path, glob) and (words is None or any(m.start() <= start and end <= m.end() for m in re.finditer(words, line))):
            return i
    return None


def scan(paths):
    """(path, line number or 0 for the file's name, word, American form, index of the exception or None)"""
    for f in files(paths):
        lines = [(0, f)]
        with open(os.path.join(ROOT, f), "rb") as h:
            data = h.read()
        if b"\0" not in data[:8000]:
            lines += enumerate(data.decode("utf-8", "replace").splitlines(), 1)
        for n, line in lines:
            for m in WORD.finditer(line):
                a = american(m[0])
                if a:
                    yield f, n, line, m, a, excused(f, line, m.start(), m.end())


def main(args):
    show = "--exceptions" in args
    paths = [a for a in args if not a.startswith("--")]
    found, let = 0, collections.defaultdict(collections.Counter)
    for f, n, line, m, a, why in scan(paths):
        if why is not None:
            let[why][m[0].lower()] += 1
            continue
        found += 1
        if not show:
            near = line[max(0, m.start() - 30):m.end() + 30].strip()
            print(f"{f}:{n or 'name'}: {m[0]} -> {a}   ...{near}...")
    if show:
        for i, (glob, words, why) in enumerate(EXCEPTIONS):
            print(f"{glob}: {why}\n    {', '.join(f'{w} {c}' for w, c in let[i].most_common(12)) or 'NOTHING: no longer needed'}")
    print(f"{found} British spellings outside the exceptions, {sum(sum(c.values()) for c in let.values())} within them", file=sys.stderr)
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
