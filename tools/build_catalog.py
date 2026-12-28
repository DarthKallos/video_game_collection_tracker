#!/usr/bin/env python3
"""Builds app/src/main/assets/games.tsv, the offline game list.

Sources, both downloaded with git:
  - libretro-database (CC BY-SA 4.0): titles, regions, dates, companies, product codes, barcodes
  - libretro-thumbnails: only the names of the cover pictures, which the app loads when needed

    tools/build_catalog.py WORK_FOLDER

The downloads go in WORK_FOLDER and are reused the next time.
"""
import collections
import os
import re
import subprocess
import sys
import unicodedata
from concurrent.futures import ThreadPoolExecutor

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app/src/main/assets/games.tsv")
DB_URL = "https://github.com/libretro/libretro-database"
ART_URL = "https://github.com/libretro-thumbnails/"

NI, RD, GT = "no-intro", "redump", "gametdb"
# name shown in the app, list to take the games from, file name, keep product codes
SYSTEMS = [
    ("NES", NI, "Nintendo - Nintendo Entertainment System", True),
    ("Famicom Disk System", NI, "Nintendo - Family Computer Disk System", True),
    ("Super Nintendo", NI, "Nintendo - Super Nintendo Entertainment System", True),
    ("Nintendo 64", NI, "Nintendo - Nintendo 64", True),
    ("GameCube", RD, "Nintendo - GameCube", True),
    ("Wii", RD, "Nintendo - Wii", True),
    ("Wii U", GT, "Nintendo - Wii U", False),
    ("Nintendo Switch", GT, "Nintendo - Nintendo Switch", False),
    ("Game Boy", NI, "Nintendo - Game Boy", True),
    ("Game Boy Color", NI, "Nintendo - Game Boy Color", True),
    ("Game Boy Advance", NI, "Nintendo - Game Boy Advance", True),
    ("Nintendo DS", NI, "Nintendo - Nintendo DS", False),
    ("Nintendo 3DS", NI, "Nintendo - Nintendo 3DS", True),
    ("Virtual Boy", NI, "Nintendo - Virtual Boy", True),
    ("PlayStation", RD, "Sony - PlayStation", True),
    ("PlayStation 2", RD, "Sony - PlayStation 2", True),
    ("PlayStation 3", RD, "Sony - PlayStation 3", True),
    ("PSP", RD, "Sony - PlayStation Portable", True),
    ("PS Vita", NI, "Sony - PlayStation Vita", True),
    ("Xbox", RD, "Microsoft - Xbox", True),
    ("Xbox 360", RD, "Microsoft - Xbox 360", True),
    ("Master System", NI, "Sega - Master System - Mark III", True),
    ("Genesis / Mega Drive", NI, "Sega - Mega Drive - Genesis", True),
    ("Sega CD", RD, "Sega - Mega-CD - Sega CD", True),
    ("Sega 32X", NI, "Sega - 32X", True),
    ("Saturn", RD, "Sega - Saturn", True),
    ("Dreamcast", RD, "Sega - Dreamcast", True),
    ("Game Gear", NI, "Sega - Game Gear", True),
    ("Atari 2600", NI, "Atari - 2600", True),
    ("Atari 5200", NI, "Atari - 5200", True),
    ("Atari 7800", NI, "Atari - 7800", True),
    ("Atari Jaguar", NI, "Atari - Jaguar", True),
    ("Atari Lynx", NI, "Atari - Lynx", True),
    ("TurboGrafx-16", NI, "NEC - PC Engine - TurboGrafx 16", True),
    ("TurboGrafx-CD", RD, "NEC - PC Engine CD - TurboGrafx-CD", True),
    ("Neo Geo CD", RD, "SNK - Neo Geo CD", True),
    ("Neo Geo Pocket Color", NI, "SNK - Neo Geo Pocket Color", True),
    ("3DO", RD, "The 3DO Company - 3DO", True),
    ("ColecoVision", NI, "Coleco - ColecoVision", True),
    ("Intellivision", NI, "Mattel - Intellivision", True),
    ("Odyssey 2", NI, "Magnavox - Odyssey2", True),
    ("Vectrex", NI, "GCE - Vectrex", True),
    ("Philips CD-i", RD, "Philips - CD-i", True),
]

REGIONS = {
    "World", "USA", "Europe", "Japan", "Australia", "Canada", "Brazil", "Korea", "Asia", "UK", "United Kingdom",
    "Germany", "France", "Spain", "Italy", "Netherlands", "Sweden", "Denmark", "Norway", "Finland", "Scandinavia",
    "Portugal", "Poland", "Russia", "Greece", "Belgium", "Austria", "Switzerland", "Ireland", "Latin America",
    "Mexico", "Argentina", "New Zealand", "India", "South Africa", "Turkey", "Croatia", "Hong Kong", "Taiwan", "China",
}
EUROPE = {"UK", "United Kingdom", "Germany", "France", "Spain", "Italy", "Netherlands", "Sweden", "Denmark", "Norway",
          "Finland", "Scandinavia", "Portugal", "Poland", "Russia", "Greece", "Belgium", "Austria", "Switzerland",
          "Ireland", "Croatia", "Turkey", "Australia"}
LANGS = re.compile(r"^(?:[A-Z][a-z](?:-[A-Za-z]{2,4})?)(?:[,+](?:[A-Z][a-z](?:-[A-Za-z]{2,4})?))*$")
# Which copy of a game this is, not a different thing to collect
IGNORED = re.compile(
    r"^(?:Rev(?:ision)?[ -]?\w+|REV-?\w+|v\d[\w.]*|Dis[ck] [\dA-Z]+(?: of \d+)?|Side \w|SGB Enhanced|GB Compatible|"
    r"SGB Enhanced, GB Compatible|NDSi Enhanced|Rumble Version|Alt(?: \d+)?|EDC|No EDC|\d[A-Z]{0,2}(?:, ?\d[A-Z]{0,2})*|"
    r"NTSC|PAL|Unl|DG|JK|\w{2,3} Serial|[A-Z]{4}-\d{5}.*)$")
# Real boxed editions worth keeping apart
EDITION = re.compile(
    r"(?i)\b(?:edition|genteiban|shokai|premium|collector|limited|special|deluxe|platinum|greatest hits|player's choice|"
    r"the best|box|bundle|pack|set|tokubetsuban|subsistence|persistence|director's cut|doukonban|rerelease|reprint)\b")
NOT_EDITION = re.compile(r"(?i)collection|mini|kiosk|demo|limited run|install|bonus|dlc|movie")
NOT_GAMES = re.compile(r"(?i)\[BIOS\]|\bDemo Dis[ck]\b|\bTaikenban\b|\bKiosk\b|\bTentou\b|Interactive Multi-Game|\bTest (?:Program|Cartridge|Disc)\b"
                       r"|^(?:Action Replay|GameShark|CodeBreaker|Xploder)\b")


# ---- downloading ---------------------------------------------------------------

def git(*args, **kw):
    env = dict(os.environ, GIT_TERMINAL_PROMPT="0")
    return subprocess.run(["git", *args], check=True, capture_output=True, text=True, env=env, **kw).stdout


def get_database(work):
    path = os.path.join(work, "db")
    if not os.path.isdir(path):
        git("clone", "--depth", "1", "--filter=blob:none", "--no-checkout", DB_URL, path)
        git("sparse-checkout", "set", "--no-cone", "/metadat/", "!/metadat/mame*/", "!/metadat/fbneo*/", "!/metadat/tosec/", cwd=path)
        git("checkout", cwd=path)
    return os.path.join(path, "metadat")


def get_covers(work, system):
    """Names of the cover pictures, without links to other pictures: those can't be opened from the web."""
    name = system.replace(" ", "_")
    path = os.path.join(work, "th", name + ".git")
    if not os.path.isdir(path):
        try:
            git("clone", "--bare", "--depth", "1", "--filter=blob:none", ART_URL + name, path)
        except subprocess.CalledProcessError:
            return "", []
    listing = git("--git-dir=" + path, "-c", "core.quotepath=off", "ls-tree", "-r", "HEAD")
    names = [line.split("\tNamed_Boxarts/", 1)[1][:-4] for line in listing.splitlines()
             if line.startswith("100644") and "\tNamed_Boxarts/" in line and line.endswith(".png")]
    return git("--git-dir=" + path, "symbolic-ref", "--short", "HEAD").strip(), names


# ---- reading --------------------------------------------------------------------

FIELD = re.compile(r'^\t([a-z_]+) (?:"(.*)"|(\S+))$', re.M)


def games(path):
    if not os.path.exists(path):
        return
    with open(path, encoding="utf-8", errors="replace") as f:
        blocks = re.split(r"\ngame \(", f.read())[1:]
    for block in blocks:
        g = {k: (a or b).strip() for k, a, b in FIELD.findall(block)}
        g["name"] = g.get("name") or g.get("comment") or ""
        g["crcs"] = re.findall(r"\bcrc ([0-9A-Fa-f]{8})\b", block)
        # Product codes, one or several: "SLUS-00594, SLUS-00595"
        g["serials"] = [s.strip() for s in re.split(r"[,/]", g.get("serial", "")) if s.strip()]
        yield g


def key(s):
    s = unicodedata.normalize("NFKD", s)
    s = "".join(c for c in s if not unicodedata.combining(c)).lower().replace("&", " and ").replace(" _ ", " and ")
    m = re.match(r"^(.*?), (the|a|an|le|la|les|der|die|das|el|los|il)\b(.*)$", s)
    if m:
        s = m[1] + m[3]
    s = re.sub(r"^(?:the|a|an) ", "", s)
    return re.sub(r"[^\w]+", "", s)


def split(name):
    """'Zelda, The (USA) (En,Fr) (Rev 1)' -> title, regions, edition. None when it isn't a boxed game."""
    m = re.match(r"^(.*?)((?: ?\([^()]*\)| ?\[[^\]]*\])*)$", name)
    title, regions, edition = m[1].strip(), [], []
    for tag in re.findall(r"[(\[]([^)\]]*)[)\]]", m[2]):
        parts = tag.split(", ")
        if all(p in REGIONS for p in parts):
            regions += [p for p in parts if p not in regions]
        elif LANGS.match(tag) or IGNORED.match(tag):
            pass
        elif EDITION.search(tag) and not NOT_EDITION.search(tag):
            edition.append(tag)
        else:
            return None
    if not title or not regions or NOT_GAMES.search(name) or not set(regions) - {"China", "Taiwan", "Hong Kong"}:
        return None
    return title, regions, " ".join(edition)


def display(title):
    """'Legend of Zelda, The - Ocarina of Time' -> 'The Legend of Zelda: Ocarina of Time'."""
    title = re.sub(r"^Pokemon\b", "Pokémon", title)
    title = re.sub(r"^(Pokémon) - (.+ Version)$", r"\1 \2", title)
    parts = title.split(" - ")
    m = re.match(r"^(.*), (The|A|An|Le|La|Les|Der|Die|Das|El|Los|Il|L')$", parts[0])
    if m:
        parts[0] = m[2] + ("" if m[2].endswith("'") else " ") + m[1]
    return parts[0] + (": " + " - ".join(parts[1:]) if len(parts) > 1 else "")


def valid_barcode(code):
    code = re.sub(r"\D", "", code)
    if len(code) not in (12, 13) or len(set(code)) < 3:
        return None
    digits = [int(c) for c in code.zfill(13)]
    total = sum(d * (3 if i % 2 else 1) for i, d in enumerate(digits[:12]))
    return code if (10 - total % 10) % 10 == digits[12] else None


def date_of(g):
    year = g.get("releaseyear", "")
    if not re.match(r"^(?:19[7-9]|20[0-4])\d$", year):
        return ""
    month, day = g.get("releasemonth", ""), g.get("releaseday", "")
    if month.isdigit() and 1 <= int(month) <= 12:
        year += "-%02d" % int(month)
        if day.isdigit() and 1 <= int(day) <= 31:
            year += "-%02d" % int(day)
    return year


def first(value):
    """Company and genre lists are written 'A / B'; two are plenty."""
    return ", ".join(p.replace("???", "").strip() for p in value.split(" / ")[:2] if p.strip())


FIELDS = {"developer": first, "publisher": first, "genre": first, "franchise": lambda v: v.split(" / ")[0].strip()}


def facts(g):
    found = {k: tidy(g[k]) for k, tidy in FIELDS.items() if g.get(k)}
    if date_of(g):
        found["date"] = date_of(g)
    if valid_barcode(g.get("barcode", "")):
        found["barcode"] = valid_barcode(g["barcode"])
    return found


def build(meta, work, system):
    shown, source, name, codes = system
    # Extra facts, found by checksum, product code, or title and region
    by_id, by_name = collections.defaultdict(dict), collections.defaultdict(dict)
    folders = ["", "gametdb", "developer", "publisher", "genre", "releaseyear", "releasemonth", "franchise", "serial"]
    for folder in folders:
        for g in games(os.path.join(meta, folder, name + ".dat")):
            found = facts(g)
            if folder == "releasemonth":
                continue
            if folder == "serial" and g["serials"]:
                found["serial"] = g["serials"][0]
            for i in g["crcs"] + g["serials"]:
                for k, v in found.items():
                    by_id[i.upper()].setdefault(k, v)
            parts = split(g["name"])
            if parts:
                for r in parts[1]:
                    for k, v in found.items():
                        by_name[key(parts[0]), r].setdefault(k, v)

    branch, covers = get_covers(work, name)
    exact, near = set(covers), collections.defaultdict(list)
    for c in covers:
        parts = split(c)
        if parts:
            near[key(parts[0])].append((set(parts[1]), bool(parts[2]), c))

    def cover(raw, title, regions):
        safe = re.sub(r'[&*/:`<>?\\|"]', "_", raw)
        if safe in exact:
            return safe
        want = set(regions)
        best = None
        for have, special, c in near[key(title)]:
            # Boxes sold across Europe are the closest match for a single European country
            score = 3 if have & want else 2 if "World" in have | want else 1 if want & EUROPE and "Europe" in have else 0
            if score and (best is None or (score, not special, -len(c)) > best[0]):
                best = ((score, not special, -len(c)), c)
        return best[1] if best else ""

    entries = {}
    for g in games(os.path.join(meta, source, name + ".dat")):
        parts = split(g["name"])
        if not parts:
            continue
        # Wii U discs have longer codes than downloads
        if shown == "Wii U" and len(g.get("serial", "")) < 6:
            continue
        title, regions, edition = parts
        found = {}
        for lookup in [facts(g)] + [by_id.get(i.upper(), {}) for i in g["crcs"] + g["serials"]] + \
                      [by_name.get((key(title), r), {}) for r in regions]:
            for k, v in lookup.items():
                if k != "barcode" or lookup is not by_name:
                    found.setdefault(k, v)
        serial = (found.get("serial") or (g["serials"][0] if g["serials"] else "")) if codes else ""
        e = entries.setdefault((key(title), ", ".join(regions), edition.lower()), {
            "title": display(title), "region": ", ".join(regions), "edition": edition, "serial": "", "cover": "", "barcodes": []})
        for k, v in found.items():
            if k not in ("barcode", "serial") and not e.get(k):
                e[k] = v
        if found.get("barcode") and found["barcode"] not in e["barcodes"]:
            e["barcodes"].append(found["barcode"])
        e["serial"] = e["serial"] or serial
        e["cover"] = e["cover"] or cover(g["name"], title, regions)
    # A game's companies, genre and series are the same everywhere, so fill the gaps from other regions
    shared = collections.defaultdict(dict)
    for (k, _, _), e in entries.items():
        for f in FIELDS:
            if e.get(f):
                shared[k].setdefault(f, e[f])
    for (k, _, _), e in entries.items():
        for f in ("developer", "genre", "franchise"):
            e[f] = e.get(f) or shared[k].get(f, "")
    rows = sorted(entries.values(), key=lambda e: (key(e["title"]), e["region"], e["edition"]))
    return shown, name.replace(" ", "_") if covers else "", branch, rows


def main():
    work = os.path.abspath(sys.argv[1])
    os.makedirs(os.path.join(work, "th"), exist_ok=True)
    meta = get_database(work)
    with ThreadPoolExecutor(4) as pool:
        list(pool.map(lambda s: get_covers(work, s[2]), SYSTEMS))
    total = collections.Counter()
    with open(OUT, "w", encoding="utf-8", newline="\n") as out:
        for system in SYSTEMS:
            shown, repo, branch, rows = build(meta, work, system)
            out.write("##%s\t%s\t%s\n" % (shown, repo, branch))
            for e in rows:
                columns = [e["title"], e["region"], e["edition"], e.get("date", ""), e.get("developer", ""), e.get("publisher", ""),
                           e.get("genre", ""), e.get("franchise", ""), e["serial"], ";".join(e["barcodes"]), e["cover"]]
                out.write("\t".join(re.sub(r"\s+", " ", c) for c in columns).rstrip("\t") + "\n")
            stats = {"games": len(rows), "covers": sum(bool(e["cover"]) for e in rows), "dates": sum(bool(e.get("date")) for e in rows),
                     "publishers": sum(bool(e.get("publisher")) for e in rows), "barcodes": sum(bool(e["barcodes"]) for e in rows)}
            total.update(stats)
            print("%-22s" % shown, *("%s %-6d" % kv for kv in stats.items()))
    print("%-22s" % "Total", *("%s %-6d" % kv for kv in total.items()))


if __name__ == "__main__":
    main()
