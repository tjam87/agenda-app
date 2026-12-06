"""Turns the FC Porto calendar feed (fixtur.es) into www/porto.json for the app.

Each game: id, title, date and Lisbon time ('' when the kick-off is not set yet), competition.
Only games from yesterday onwards are kept; finished games carry a score and are skipped.
"""
import json, re, sys, urllib.request
from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo

FEED = "https://ics.fixtur.es/v2/fc-porto.ics"
LIS = ZoneInfo("Europe/Lisbon")
COMP = {"CL": "Liga dos Campeões", "EL": "Liga Europa", "ECL": "Liga Conferência", "TdP": "Taça de Portugal",
        "TdL": "Taça da Liga", "SC": "Supertaça", "CWC": "Mundial de Clubes", "F": "Particular"}
NAMES = {"Sporting Portugal": "Sporting", "Vitoria Guimaraes": "Vitória SC", "Maritimo": "Marítimo",
         "Academico Viseu": "Académico de Viseu", "Uniao de Leiria": "União de Leiria"}

req = urllib.request.Request(FEED, headers={"User-Agent": "agenda-app"})
ics = urllib.request.urlopen(req, timeout=60).read().decode("utf-8")
ics = re.sub(r"\r?\n[ \t]", "", ics)

today = datetime.now(LIS).date()
games = []
for block in re.findall(r"BEGIN:VEVENT(.*?)END:VEVENT", ics, re.S):
    get = lambda k: (re.search(rf"^{k}[^:\n]*:(.*)$", block, re.M) or [None, ""])[1].strip()
    summary, start, uid = get("SUMMARY"), get("DTSTART"), get("UID")
    if not summary or not start or re.search(r"\(\d+-\d+", summary):
        continue
    if "T" in start:
        dt = datetime.strptime(start.rstrip("Z"), "%Y%m%dT%H%M%S").replace(tzinfo=timezone.utc).astimezone(LIS)
        day, hour = dt.date(), dt.strftime("%H:%M")
    else:
        day, hour = datetime.strptime(start[:8], "%Y%m%d").date(), ""
    if day < today - timedelta(days=1):
        continue
    m = re.match(r"^(.*?)(?:\s*\[(\w+)\])?\s*$", summary)
    match, tag = m.group(1).strip(), m.group(2)
    for a, b in NAMES.items():
        match = match.replace(a, b)
    comp = COMP.get(tag, tag) if tag else "Liga Portugal"
    games.append({"id": "fcp-" + re.sub(r"[^A-Za-z0-9]", "", uid)[:12], "t": "⚽ " + match.replace(" - ", " – "),
                  "d": day.isoformat(), "h": hour, "comp": comp})

games.sort(key=lambda g: (g["d"], g["h"]))
if len(games) < 3:
    sys.exit(f"Only {len(games)} games found; keeping the previous file.")
out = {"updated": datetime.now(timezone.utc).isoformat(timespec="seconds"), "games": games}
with open(sys.argv[1] if len(sys.argv) > 1 else "www/porto.json", "w", encoding="utf-8") as f:
    json.dump(out, f, ensure_ascii=False, indent=1)
print(f"{len(games)} games, next: {games[0]['t']} {games[0]['d']} {games[0]['h']}")
