#!/usr/bin/env python3
"""Builds app/src/main/assets/footylogos-index.json OFF the TV (the app never scrapes or guesses slugs).

Input: a UTF-8 text file, one entry per line:   club|<name>|<slug>     or     competition|<name>|<slug>
(take the names and slugs from footylogos.com's own listing pages, or from your own list).
Output: {"v":1,"clubs":{normalised name: slug},"competitions":{...}}  where a name is normalised the way the app does
(lower case, accents removed, anything that is not a letter or digit becomes one space).

    python3 tools/build_footylogos_index.py entries.txt > app/src/main/assets/footylogos-index.json
"""
import json, re, sys, unicodedata

def norm(s):
    s = unicodedata.normalize("NFD", s.lower())
    s = "".join(c for c in s if unicodedata.category(c) != "Mn")
    return re.sub(r"[^a-z0-9]+", " ", s).strip()

out = {"v": 1, "clubs": {}, "competitions": {}}
for line in open(sys.argv[1], encoding="utf-8"):
    parts = [p.strip() for p in line.split("|")]
    if len(parts) != 3 or parts[0] not in ("club", "competition"):
        continue
    out["clubs" if parts[0] == "club" else "competitions"][norm(parts[1])] = parts[2]
json.dump(out, sys.stdout, ensure_ascii=False, separators=(",", ":"))
