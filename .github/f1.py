"""Turns the Formula 1 calendar (github.com/sportstimes/f1) into www/f1.json for the app.

For each Grand Prix: qualifying, sprint (when there is one) and the race, in Lisbon time.
Covers this season and next; sessions from yesterday onwards only.
"""
import json, sys, urllib.request
from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo

SRC = "https://raw.githubusercontent.com/sportstimes/f1/main/_db/f1/{}.json"
LIS = ZoneInfo("Europe/Lisbon")
PT = {"Abu Dhabi": "Abu Dhabi", "Australian": "Austrália", "Austrian": "Áustria", "Azerbaijan": "Azerbaijão",
      "Bahrain": "Bahrein", "Barcelona-Catalunya": "Barcelona", "Belgian": "Bélgica", "Brazilian": "São Paulo",
      "British": "Grã-Bretanha", "Canadian": "Canadá", "Chinese": "China", "Dutch": "Países Baixos",
      "Emilia Romagna": "Emília-Romanha", "Hungarian": "Hungria", "Italian": "Itália", "Japanese": "Japão",
      "Las Vegas": "Las Vegas", "Mexican": "México", "Miami": "Miami", "Monaco": "Mónaco", "Portuguese": "Portugal",
      "Qatar": "Catar", "Saudi Arabian": "Arábia Saudita", "Singapore": "Singapura", "Spanish": "Espanha",
      "Turkish": "Turquia", "United States": "Estados Unidos", "Madrid": "Madrid"}
SESS = {"qualifying": "Qualificação", "sprint": "Sprint", "gp": "Corrida"}

now = datetime.now(LIS)
games = []
for year in (now.year, now.year + 1):
    try:
        data = json.load(urllib.request.urlopen(urllib.request.Request(SRC.format(year), headers={"User-Agent": "agenda-app"}), timeout=60))
    except Exception as e:
        print(f"{year}: {e}")
        continue
    for race in data.get("races", []):
        if race.get("canceled") or race.get("cancelled"):
            continue
        name = race["name"].split(" Grand Prix")[0]
        gp = "GP " + PT.get(name, name)
        for key, label in SESS.items():
            t = race.get("sessions", {}).get(key)
            if not t:
                continue
            dt = datetime.fromisoformat(t.replace("Z", "+00:00")).astimezone(LIS)
            if dt.date() < now.date() - timedelta(days=1):
                continue
            games.append({"id": f"f1-{year}-{race.get('round', 0):02d}-{key}", "t": f"🏁 {gp} – {label}",
                          "d": dt.date().isoformat(), "h": dt.strftime("%H:%M"), "comp": "Fórmula 1",
                          "main": key == "gp"})

games.sort(key=lambda g: (g["d"], g["h"]))
if len(games) < 3:
    sys.exit(f"Only {len(games)} sessions found; keeping the previous file.")
with open(sys.argv[1] if len(sys.argv) > 1 else "www/f1.json", "w", encoding="utf-8") as f:
    json.dump({"updated": datetime.now(timezone.utc).isoformat(timespec="seconds"), "games": games}, f, ensure_ascii=False, indent=1)
print(f"{len(games)} sessions, first: {games[0]['t']} {games[0]['d']} {games[0]['h']}")
