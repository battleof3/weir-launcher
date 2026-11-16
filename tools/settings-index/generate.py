#!/usr/bin/env python3
"""Generate the device-settings search index from the AOSP Settings app SOURCE.

Usage:  python3 -I tools/settings-index/generate.py <aosp-settings-checkout> <output-dir>
            [--lib <SettingsLib res/values dir>] [--framework <core/res/res/values dir>]
The Settings app references strings that live in SettingsLib (packages/SettingsLib/res/values, repo
platform/frameworks/base) and in the framework (@*android:string/...). Pass those directories (a sparse checkout of
frameworks/base at the same tag is enough) so the titles resolve; without them those items are dropped.
Writes <output-dir>/settings_index.json (compact JSON, UTF-8) and prints stats.
Only published AOSP source (Apache-2.0) is read: res/xml, res/values*/strings.xml (default language),
res-product/values/strings.xml, AndroidManifest.xml and src/**/*.java. Nothing is taken from a device.

OUTPUT SCHEMA (version 1)
{
  "v": 1,
  "source": {"repo": str, "tag": str, "commit": str},   // taken from `git` metadata of the checkout when
                                                       // available, else from the defaults below
  "screens": [ {"id": int,            // index into this array (== position)
                "title": str,         // title of the opened screen (PreferenceScreen title, else activity label)
                "action": str|null,   // public android.settings.* action that opens it (no <data> required)
                "component": str|null,// "pkg/fully.qualified.Class" exported activity that opens it
                "dev": bool} ],       // true when the screen is the developer options screen
  "items":   [ {"t": str,            // title (raw, default language)
                "k": str,            // preference key to highlight: the item's own key when the item is on
                                     // the opened screen, else the key of the link preference (on the
                                     // opened screen's side) that leads towards the item's screen
                "sc": int,           // id of the screen to open (see screens[])
                "w": str,            // OPTIONAL raw settings:keywords text (split at whitespace by the app)
                "s": str,            // OPTIONAL fixed summary text (never a "%s"-style formatted value)
                "st": str,           // OPTIONAL title of the item's own screen; present ONLY when it differs
                                     // from screens[sc].title. Subtitle shown = st if present else
                                     // screens[sc].title
                "d": 1} ]            // OPTIONAL: item lives on the developer options screen or below it
}
Open rule for the app: use screens[sc].action if non-null (resolve with CATEGORY_DEFAULT), otherwise
screens[sc].component. Always add both highlight extras with key "k" (spec 07 section 3.3). If both action and
component exist, the action is preferred and the component is a fallback. Items with "d" (and screens
with dev) only show while developer options are enabled. Items are unique by lowercase(title)+lowercase(summary).

HEURISTICS (documented limits, see README.md)
1. Fragment <-> XML: every src/**/*.java file is scanned for `R.xml.<name>`; each hit is attributed to the
   innermost enclosing class that is not a *Provider/*Controller/*Helper-like helper (brace tracking on a
   comment/string stripped copy). Both "pkg.Outer" and "pkg.Outer$Inner" names are recorded. A fragment may
   own several XML files (union of items).
2. Screen graph: edges come from android:fragment on any preference element (fragment -> target
   fragment, with the link's key), and from <intent android:targetClass/android:action> children (resolved
   through the manifest to the activity's fragment). <include settings:content="@xml/x"/> is inlined.
3. Entry points: manifest activities and activity-aliases that are exported (exported="true", or no attribute and
   an intent-filter present), carry the com.android.settings.FRAGMENT_CLASS meta-data (directly, via an
   alias' targetActivity, or the android.settings.SETTINGS action -> TopLevelSettings), have no
   android:permission, and are not data-only (every filter needing a <data> element). A public action is any
   android.settings.* action in a filter without <data>. Best entry per fragment: has action > exported
   `Settings$...Activity`-style component.
4. Items: any preference element with android:key and a resolvable android:title; skipped when
   settings:searchable="false", settings:isPreferenceVisible="false", decorative class (PreferenceCategory,
   LayoutPreference, Illustration*, *Footer*, *Banner*, *Intro*, *Header*, ActionButtons*, Spacer*), title over 70
   chars, or the title contains a format placeholder. Summary kept only if android:summary is a literal or a
   resolvable @string without format placeholders.
5. Opening screen: the item's own screen when it has an entry; else BFS up the link graph at most 3 levels to the
   nearest ancestor with an entry (ties: ancestor with an action first); highlight key = link key on that path.
6. Dedupe on lowercase title+summary preferring the direct entry (level 0), then fewer levels, then own key.
7. Not modelled: runtime availability (PreferenceController.isAvailable), NonIndexableKeys overrides,
   product/overlay flavours (the "default" product string is used), SettingsLib strings (@string refs that live
   outside this repository are unresolvable and drop the item), localisation.
"""
import json
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict, deque

ANDROID = "{http://schemas.android.com/apk/res/android}"
SETTINGS = "{http://schemas.android.com/apk/res-auto}"
PKG_DEFAULT = "com.android.settings"
FRAG_META = "com.android.settings.FRAGMENT_CLASS"
MAX_TITLE = 70
MAX_LEVELS = 3
DEV_FRAGMENT = "com.android.settings.development.DevelopmentSettingsDashboardFragment"
DEV_XML = "development_settings"
TOP_FRAGMENT = "com.android.settings.homepage.TopLevelSettings"

DECORATIVE = re.compile(
    r"(^|\.)(PreferenceCategory|PreferenceScreen|LayoutPreference)$|Illustration|Footer|Banner|Intro|Header|"
    r"ActionButtons|Spacer|PreferenceCategory", re.I)
HELPER_CLASS = re.compile(r"(Provider|Controller|Helper|Callback|Listener|Adapter|Holder|Dialog)$")
FORMAT_RE = re.compile(r"%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[a-zA-Z%]|\$\{|\{\d+\}")

stats = defaultdict(int)


def log(k, n=1):
    stats[k] += n


# ----------------------------------------------------------------------------- strings
def clean_string(el):
    text = "".join(el.itertext()).strip()
    if len(text) >= 2 and text[0] == '"' and text[-1] == '"':
        text = text[1:-1]
    text = re.sub(r"\\u([0-9a-fA-F]{4})", lambda m: chr(int(m.group(1), 16)), text)
    text = text.replace("\\n", "\n").replace("\\'", "'").replace('\\"', '"').replace("\\@", "@").replace("\\?", "?")
    text = re.sub(r"\s+", " ", text).strip()
    return text


def load_strings(root, extra_dirs=(), prefix=""):
    strings = {}
    prio = {}
    files = []
    dirs = [os.path.join(root, d) for d in ("res/values", "res-product/values")] if root else []
    for full in dirs + list(extra_dirs):
        if os.path.isdir(full):
            files += [os.path.join(full, f) for f in sorted(os.listdir(full)) if f.endswith(".xml")]
    for f in files:
        try:
            tree = ET.parse(f)
        except ET.ParseError:
            continue
        for el in tree.getroot().iter("string"):
            name = el.get("name")
            product = el.get("product")
            p = 3 if product in (None, "default") else 1
            if product == "default":
                p = 4
            if name not in prio or p > prio[name]:
                prio[name] = p
                strings[prefix + name] = clean_string(el)
    return strings


def resolve(val, strings, depth=0):
    """Resolve a literal or @string/x reference. Returns str or None when unresolvable."""
    if val is None:
        return None
    v = val.strip()
    m = re.match(r"@\*?(android:)?string/(\w+)$", v)
    if m:
        if depth > 5:
            return None
        s = strings.get(("android:" if m.group(1) else "") + m.group(2))
        if s is not None and s.startswith("@"):
            return resolve(s, strings, depth + 1)
        return s
    if v.startswith("@") or v.startswith("?"):
        return None
    return v


# ----------------------------------------------------------------------------- java scan
def strip_java(src):
    out = []
    i, n = 0, len(src)
    while i < n:
        c = src[i]
        if src.startswith("//", i):
            j = src.find("\n", i)
            j = n if j < 0 else j
            i = j
        elif src.startswith("/*", i):
            j = src.find("*/", i + 2)
            j = n if j < 0 else j + 2
            out.append(re.sub(r"[^\n]", " ", src[i:j]))
            i = j
        elif c == '"':
            j = i + 1
            while j < n and src[j] != '"':
                j += 2 if src[j] == "\\" else 1
            out.append('""')
            i = j + 1
        elif c == "'":
            j = i + 1
            while j < n and src[j] != "'":
                j += 2 if src[j] == "\\" else 1
            out.append("' '")
            i = j + 1
        else:
            out.append(c)
            i += 1
    return "".join(out)


CLASS_RE = re.compile(r"\b(?:class|interface|enum)\s+([A-Za-z_]\w*)")
XML_RE = re.compile(r"\bR\.xml\.(\w+)")
PKG_RE = re.compile(r"^\s*package\s+([\w.]+)\s*;", re.M)


def scan_java(root):
    """Return xml name -> set of fragment class names, plus set of all classes."""
    xml_to_frags = defaultdict(set)
    src_root = os.path.join(root, "src")
    for dp, _, fns in os.walk(src_root):
        for fn in fns:
            if not fn.endswith(".java"):
                continue
            with open(os.path.join(dp, fn), encoding="utf-8", errors="replace") as fh:
                raw = fh.read()
            if "R.xml." not in raw:
                continue
            src = strip_java(raw)
            m = PKG_RE.search(src)
            pkg = m.group(1) if m else ""
            events = []  # (pos, kind, payload)
            for mm in CLASS_RE.finditer(src):
                events.append((mm.start(), "class", mm.group(1)))
            for mm in XML_RE.finditer(src):
                events.append((mm.start(), "xml", mm.group(1)))
            for i, ch in enumerate(src):
                if ch == "{":
                    events.append((i, "{", None))
                elif ch == "}":
                    events.append((i, "}", None))
            events.sort(key=lambda e: e[0])
            stack = []  # (name or None) per open brace
            pending = None
            for _, kind, payload in events:
                if kind == "class":
                    pending = payload
                elif kind == "{":
                    stack.append(pending)
                    pending = None
                elif kind == "}":
                    if stack:
                        stack.pop()
                elif kind == "xml":
                    names = [s for s in stack if s]
                    if not names:
                        continue
                    chain = names[:]
                    # innermost non-helper class
                    idx = len(chain) - 1
                    while idx > 0 and HELPER_CLASS.search(chain[idx]):
                        idx -= 1
                    target = chain[: idx + 1]
                    top = target[0]
                    fq = (pkg + "." if pkg else "") + top
                    xml_to_frags[payload].add(fq)
                    if len(target) > 1:
                        xml_to_frags[payload].add(fq + "$" + "$".join(target[1:]))
    return xml_to_frags


# ----------------------------------------------------------------------------- manifest
def norm_name(name, pkg):
    if name.startswith("."):
        return pkg + name
    if "." not in name:
        return pkg + "." + name
    return name


def parse_manifest(root, strings):
    tree = ET.parse(os.path.join(root, "AndroidManifest.xml"))
    mroot = tree.getroot()
    pkg = mroot.get("package") or PKG_DEFAULT
    app = mroot.find("application")
    acts = {}
    for el in list(app):
        if el.tag not in ("activity", "activity-alias"):
            continue
        name = norm_name(el.get(ANDROID + "name", ""), pkg)
        info = {
            "name": name,
            "alias": el.tag == "activity-alias",
            "target": norm_name(el.get(ANDROID + "targetActivity"), pkg) if el.get(ANDROID + "targetActivity") else None,
            "exported": el.get(ANDROID + "exported"),
            "permission": el.get(ANDROID + "permission"),
            "label": resolve(el.get(ANDROID + "label"), strings),
            "fragment": None,
            "filters": [],
        }
        for md in el.findall("meta-data"):
            if md.get(ANDROID + "name") == FRAG_META:
                info["fragment"] = md.get(ANDROID + "value")
        for f in el.findall("intent-filter"):
            info["filters"].append({
                "actions": [a.get(ANDROID + "name") for a in f.findall("action")],
                "data": f.find("data") is not None,
            })
        acts[name] = info
    # inherit from targets
    for a in acts.values():
        if a["alias"] and a["target"] in acts:
            t = acts[a["target"]]
            if not a["fragment"]:
                a["fragment"] = t["fragment"]
            if not a["label"]:
                a["label"] = t["label"]
    return pkg, acts


def build_entries(pkg, acts):
    """fragment -> list of entry dicts {action, component, label, score}; plus action -> fragment."""
    entries = defaultdict(list)
    action_frag = {}
    for a in acts.values():
        frag = a["fragment"]
        actions_all = [x for f in a["filters"] for x in f["actions"]]
        if not frag and "android.settings.SETTINGS" in actions_all:
            frag = TOP_FRAGMENT
        if not frag:
            continue
        for x in actions_all:
            action_frag.setdefault(x, frag)
        exported = a["exported"] == "true" or (a["exported"] is None and a["filters"])
        if not exported:
            log("entry_dropped_not_exported")
            continue
        if a["permission"]:
            log("entry_dropped_permission")
            continue
        if a["filters"] and all(f["data"] for f in a["filters"]):
            log("entry_dropped_data_only")
            continue
        pub = [x for f in a["filters"] if not f["data"] for x in f["actions"] if x.startswith("android.settings.")]
        if a["name"].rsplit(".", 1)[-1] in NEEDS_EXTRAS_CLASSES or any(x in NEEDS_EXTRAS_ACTIONS for x in actions_all):
            log("entry_dropped_needs_extras")  # cannot be opened without a package / channel / rule id
            continue
        entries[frag].append({
            "action": pub[0] if pub else None,
            "component": pkg + "/" + a["name"],
            "label": a["label"],
        })
    return entries, action_frag


# Screens that only work with extras a launcher cannot supply (package name, channel id, rule id, listener
# component): they open and close at once with a toast, so they are never entry points (round 3, criterion 23).
NEEDS_EXTRAS_ACTIONS = {
    "android.settings.CHANNEL_NOTIFICATION_SETTINGS",
    "android.settings.APP_NOTIFICATION_SETTINGS",
    "android.settings.APP_NOTIFICATION_BUBBLE_SETTINGS",
    "android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS",
    "android.settings.ZEN_MODE_SCHEDULE_RULE_SETTINGS",
    "android.settings.ZEN_MODE_EVENT_RULE_SETTINGS",
}
NEEDS_EXTRAS_CLASSES = {
    "ChannelPanelActivity",
    "Settings$AppNotificationSettingsActivity",
    "Settings$AppBubbleNotificationSettingsActivity",
    "Settings$NotificationAccessDetailsActivity",
    "Settings$ZenModeScheduleRuleSettingsActivity",
    "Settings$ZenModeEventRuleSettingsActivity",
}


# ----------------------------------------------------------------------------- preference xml
class Screen:
    def __init__(self):
        self.title = None
        self.items = []  # dicts: key,title,kw,summary,cls,link(frag),dev
        self.links = []  # (key, target fragment or ("action", a) or ("activity", cls))


def attr(el, ns_attr):
    return el.get(ns_attr)


def parse_pref_xml(root, name, strings, cache, depth=0):
    if name in cache:
        return cache[name]
    path = os.path.join(root, "res/xml", name + ".xml")
    sc = Screen()
    cache[name] = sc
    if not os.path.isfile(path):
        return sc
    try:
        tree = ET.parse(path)
    except ET.ParseError:
        return sc
    r = tree.getroot()
    sc.title = resolve(r.get(ANDROID + "title"), strings)
    if r.get(ANDROID + "fragment"):
        pass

    def walk(el, is_root):
        for ch in list(el):
            tag = ch.tag
            if tag == "include":
                inc = ch.get(SETTINGS + "content") or ch.get("content")
                if inc and inc.startswith("@xml/") and depth < 6:
                    sub = parse_pref_xml(root, inc[5:], strings, cache, depth + 1)
                    sc.items += sub.items
                    sc.links += sub.links
                continue
            if tag == "intent" or tag == "extra" or tag == "queryPref":
                continue
            handle(ch)
            walk(ch, False)

    def handle(ch):
        tag = ch.tag
        key = ch.get(ANDROID + "key")
        frag = ch.get(ANDROID + "fragment")
        target = frag
        if not target:
            it = ch.find("intent")
            if it is not None:
                tc = it.get(ANDROID + "targetClass")
                ac = it.get(ANDROID + "action")
                if tc:
                    target = ("activity", tc)
                elif ac:
                    target = ("action", ac)
        if key and target:
            sc.links.append((key, target))
        if tag in ("PreferenceCategory",) or DECORATIVE.search(tag):
            log("item_skip_decorative")
            return
        if ch.get(SETTINGS + "searchable") == "false":
            log("item_skip_unsearchable")
            return
        if ch.get(SETTINGS + "isPreferenceVisible") == "false":
            log("item_skip_invisible")
            return
        if not key:
            log("item_skip_no_key")
            return
        raw_title = ch.get(ANDROID + "title")
        if raw_title is None:
            log("item_skip_no_title")
            return
        title = resolve(raw_title, strings)
        if not title:
            log("item_skip_title_unresolved")
            return
        if len(title) > MAX_TITLE:
            log("item_skip_title_long")
            return
        if FORMAT_RE.search(title):
            log("item_skip_title_formatted")
            return
        kw_raw = ch.get(SETTINGS + "keywords")
        kw = resolve(kw_raw, strings) if kw_raw else None
        summ = None
        sraw = ch.get(ANDROID + "summary")
        if sraw is not None:
            s = resolve(sraw, strings)
            if s and not FORMAT_RE.search(s):
                summ = s
        sc.items.append({"key": key, "title": title, "kw": kw or None, "summary": summ})

    walk(r, True)
    return sc


# ----------------------------------------------------------------------------- main
def git_meta(root):
    def run(*a):
        try:
            return subprocess.check_output(["git", "-C", root] + list(a), stderr=subprocess.DEVNULL).decode().strip()
        except Exception:
            return None
    commit = run("rev-parse", "HEAD") or "unknown"
    tag = run("describe", "--tags", "--exact-match") or "android-14.0.0_r75"
    return {"repo": "https://android.googlesource.com/platform/packages/apps/Settings", "tag": tag, "commit": commit}


def main():
    if len(sys.argv) < 3:
        print(__doc__.split("OUTPUT SCHEMA")[0])
        sys.exit(2)
    args = sys.argv[1:]
    lib = fw = None
    if "--lib" in args:
        i = args.index("--lib")
        lib = args[i + 1]
        del args[i:i + 2]
    if "--framework" in args:
        i = args.index("--framework")
        fw = args[i + 1]
        del args[i:i + 2]
    root, outdir = args[0], args[1]
    strings = load_strings(None, [lib] if lib else [])
    # precedence: Settings app > SettingsLib (priority is per-call, so merge manually)
    app_strings = load_strings(root)
    strings.update(app_strings)
    if fw:
        strings.update(load_strings(None, [fw], "android:"))
    print("strings:", len(strings))
    xml_to_frags = scan_java(root)
    frag_xmls = defaultdict(set)
    for x, fs in xml_to_frags.items():
        for f in fs:
            frag_xmls[f].add(x)
    pkg, acts = parse_manifest(root, strings)
    entries, action_frag = build_entries(pkg, acts)
    act_frag = {a["name"]: a["fragment"] for a in acts.values() if a["fragment"]}

    cache = {}

    def frag_screens(frag):
        return [parse_pref_xml(root, x, strings, cache) for x in sorted(frag_xmls.get(frag, ()))]

    # fragment-level data
    frag_title = {}
    frag_items = {}
    frag_links = defaultdict(list)  # frag -> [(key, target frag)]
    frag_nolink_title = {}
    for frag in list(frag_xmls):
        scs = frag_screens(frag)
        items = []
        for s in scs:
            if s.title and frag not in frag_title:
                frag_title[frag] = s.title
            items += s.items
            for key, tgt in s.links:
                if isinstance(tgt, tuple):
                    kind, v = tgt
                    tf = act_frag.get(norm_name(v, pkg)) if kind == "activity" else action_frag.get(v)
                else:
                    tf = tgt
                if tf:
                    frag_links[frag].append((key, tf))
        frag_items[frag] = items
    # titles of link preferences as fallback screen titles
    link_title = {}
    for frag, items in frag_items.items():
        by_key = {i["key"]: i["title"] for i in items}
        for key, tf in frag_links[frag]:
            if key in by_key:
                link_title.setdefault(tf, by_key[key])

    # parents: child -> [(parent, key)]
    parents = defaultdict(list)
    for p, ls in frag_links.items():
        for key, c in ls:
            if c != p:
                parents[c].append((p, key))

    def screen_title(frag, entry):
        return frag_title.get(frag) or entry.get("label") or link_title.get(frag) or frag.rsplit(".", 1)[-1]

    # choose best entry per fragment
    best_entry = {}
    for frag, es in entries.items():
        es.sort(key=lambda e: (e["action"] is None, e["component"]))
        best_entry[frag] = es[0]
    log("fragments_with_xml", len(frag_xmls))
    log("fragments_with_entry", len([f for f in best_entry if f in frag_xmls]))

    screens = []
    screen_id = {}

    def get_screen(frag):
        if frag in screen_id:
            return screen_id[frag]
        e = best_entry[frag]
        screens.append({
            "id": len(screens),
            "title": screen_title(frag, e),
            "action": e["action"],
            "component": e["component"],
            "dev": frag == DEV_FRAGMENT or DEV_XML in frag_xmls.get(frag, ()),
        })
        screen_id[frag] = len(screens) - 1
        return screen_id[frag]

    def under_dev(frag):
        seen = {frag}
        q = deque([frag])
        while q:
            f = q.popleft()
            if f == DEV_FRAGMENT or DEV_XML in frag_xmls.get(f, ()):
                return True
            for p, _ in parents.get(f, ()):
                if p not in seen:
                    seen.add(p)
                    q.append(p)
        return False

    def path_key(op, frag, links):
        # BFS from op downward (<= MAX_LEVELS hops) to frag; return the key of op's first link on the path
        best = None
        for key, c in links.get(op, ()):
            if c == frag:
                return key
        for key, c in links.get(op, ()):
            seen = {op, c}
            q = deque([(c, 1)])
            while q:
                f, d = q.popleft()
                if d >= MAX_LEVELS:
                    continue
                for _, c2 in links.get(f, ()):
                    if c2 == frag:
                        return key
                    if c2 not in seen:
                        seen.add(c2)
                        q.append((c2, d + 1))
        return best

    cands = []
    unreachable = []
    for frag, items in frag_items.items():
        if not items:
            continue
        if frag in best_entry:
            op, level, link_key = frag, 0, None
        else:
            op = None
            level = 0
            seen = {frag}
            frontier = [frag]
            for level in range(1, MAX_LEVELS + 1):
                found = []
                nxt = []
                for f in frontier:
                    for p, _ in parents.get(f, ()):
                        if p in best_entry:
                            found.append(p)
                        elif p not in seen:
                            seen.add(p)
                            nxt.append(p)
                if found:
                    found.sort(key=lambda p: (best_entry[p]["action"] is None, p))
                    for cand in found:
                        k = path_key(cand, frag, frag_links)
                        if k:
                            op, link_key = cand, k
                            break
                    if op:
                        break
                frontier = nxt
            if op is None:
                log("items_dropped_unreachable", len(items))
                unreachable.append((frag, len(items)))
                continue
        cands.append((frag, op, level, link_key, items))

    out_items = []
    best = {}
    total = 0
    for frag, op, level, link_key, items in cands:
        sid = get_screen(op)
        own_title = frag_title.get(frag) or (best_entry[frag]["label"] if frag in best_entry else None) \
            or link_title.get(frag) or screens[sid]["title"]
        dev = under_dev(frag)
        for it in items:
            total += 1
            rec = {"t": it["title"], "k": link_key or it["key"], "sc": sid}
            if it["kw"]:
                rec["w"] = it["kw"]
            if it["summary"]:
                rec["s"] = it["summary"]
            if own_title != screens[sid]["title"]:
                rec["st"] = own_title
            if dev:
                rec["d"] = 1
            dk = (it["title"].lower(), (it["summary"] or "").lower())
            rank = (level, 0 if not link_key else 1)
            if dk in best:
                log("items_dropped_duplicate")
                if rank < best[dk][0]:
                    best[dk] = (rank, rec)
            else:
                best[dk] = (rank, rec)
    out_items = [v[1] for v in best.values()]
    out_items.sort(key=lambda r: (r["sc"], r["t"].lower(), r["k"]))
    log("items_total_candidates", total)
    log("items_final", len(out_items))
    # drop unused screens (those with no items and not curated use) -> keep all: cheap and handy
    result = {"v": 1, "source": git_meta(root), "screens": screens, "items": out_items}
    os.makedirs(outdir, exist_ok=True)
    path = os.path.join(outdir, "settings_index.json")
    with open(path, "w", encoding="utf-8") as fh:
        json.dump(result, fh, ensure_ascii=False, separators=(",", ":"))
    print("wrote", path, os.path.getsize(path), "bytes;", len(screens), "screens;", len(out_items), "items")
    if os.environ.get("GEN_VERBOSE"):
        for f, n in sorted(unreachable, key=lambda x: -x[1]):
            print("  unreachable %3d %s parents=%s" % (n, f, [p for p, _ in parents.get(f, ())][:3]))
    for k in sorted(stats):
        print("  %-34s %d" % (k, stats[k]))


if __name__ == "__main__":
    main()
