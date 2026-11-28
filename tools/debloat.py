#!/usr/bin/env python3
"""Vypne reklamy, telemetrii a nechtěné předinstalované aplikace na TCL Google TV.

  python tools/debloat.py 192.168.1.50

Bezpečnost:
  * nic se neodinstalovává – jen `pm disable-user` (vratné přes tools/restore.py)
  * před změnou se uloží záloha do ~/.mujtv/
  * u každé aplikace se ptá (a = ano, n = ne, v = ano všem v této skupině)
  * systémové balíčky z PROTECTED se nikdy nenabízí
"""
import re
import sys
from datetime import datetime

import tv

# Nikdy nesahat – bez nich TV nenaběhne, nepůjde ovladač, Wi-Fi, HDMI, aktualizace…
PROTECTED = re.compile(
    r"^(android|com\.android\.(?!.*(?:bips|printspooler|egg|wallpaper\.livepicker)).*"
    r"|com\.google\.android\.(gms|gsf|tvsetup|tv\.remote\.service|katniss|inputmethod.*|packageinstaller"
    r"|permissioncontroller|ext\..*|webview|tts|apps\.tv\.launcherx|tungsten\.setupwraith|tv\.frameworkpackagestubs)"
    r"|com\.tcl\.(tvinput|tv|systemserver|settings|factory|devicemanager|bt|inputmethod|keyhandler|logo|hdmi.*|"
    r"audio.*|picture.*|cec.*|ota.*|upgrade.*|frameworkservice|service.*|dtv.*|atv.*|mediacenter.*)$"
    r"|cz\.mujtv\.launcher|com\.mediatek\..*|com\.mstar\..*|com\.realtek\..*|com\.amlogic\..*)"
)

# Aplikace z docku MůjTV – nikdy je nenabízet k vypnutí.
KEEP = {"org.xbmc.kodi", "com.amazon.amazonvideo.livingroom", "com.amazon.avod.thirdpartyclient",
        "com.google.android.youtube.tv", "com.google.android.youtube.googletv", "net.cme.voyo.cz",
        "tv.twitch.android.app", "tv.twitch.android.viewer", "com.android.vending"}

HOME_PKGS = {"com.tcl.waterfall.overseas", "com.tcl.waterfall", "com.tcl.launcher"}

GROUPS = [
    ("Reklamy, sledování a telemetrie (doporučeno vypnout)", re.compile(
        r"(advert|\.ads?\b|\.ad\.|adservice|analytics|tracking|tracker|telemetry|logcollect|logreport|bigdata|"
        r"datacollect|dataservice|usercollect|report|feedback|crashreport|acr|samba\.tvinsight|"
        r"tvrecommendations|esticker|messagebox|pushservice|\.push\b|marketing|promotion|"
        r"com\.google\.android\.feedback)", re.I)),
    ("TCL doplňky a kanály (TCL Channel, hry, nápověda, obchod…)", re.compile(
        r"^com\.tcl\.(waterfall|tchannel|channel|t_?channel|gamecenter|game|appmarket|store|"
        r"usercenter|account|guide|help|manual|tips|weather|news|music|video|family|photo|"
        r"freeview|smartalexa|alexa|sticker|screensaver\.ad|notice|notification\.ad)", re.I)),
    ("Předinstalované streamovací a partnerské aplikace (vypni jen ty, které nepoužíváš)", re.compile(
        r"(amazon|primevideo|facebook|tv\.pluto|plutotv|rakuten|deezer|tidal|twitch|"
        r"wuaki|tubi|redbox|viki|accuweather|globo|aiv\.|dazn|skyshowtime|"
        r"com\.google\.android\.play\.games|com\.google\.android\.videos|com\.google\.android\.youtube\.tvkids)", re.I)),
]


def ask(prompt: str) -> str:
    while True:
        a = input(prompt).strip().lower()
        if a in ("a", "n", "v", "q"):
            return a


def main():
    model = tv.connect()
    enabled = tv.packages("-e")
    stamp = datetime.now().strftime("%Y%m%d-%H%M%S")
    tv.save_json(f"backup-{stamp}.json", {
        "model": model,
        "enabled": enabled,
        "disabled": tv.packages("-d"),
        "home": tv.shell("cmd package resolve-activity -c android.intent.category.HOME "
                         "-a android.intent.action.MAIN", check=False),
    })
    print(f"✓ Záloha uložena do {tv.STATE_DIR}/backup-{stamp}.json\n")

    # Domovské obrazovky TCL se smí vypnout jen když už běží MůjTV – jinak by TV neměla Home.
    if "cz.mujtv.launcher" not in enabled:
        enabled = [p for p in enabled if p not in HOME_PKGS]
        print("(Původní domovskou obrazovku nechávám – nejdřív nainstaluj MůjTV launcher.)")

    enabled = [p for p in enabled if p not in KEEP]
    taken, chosen = set(), []
    for title, rx in GROUPS:
        cands = [p for p in enabled if p not in taken and rx.search(p) and not PROTECTED.match(p)]
        if not cands:
            continue
        print(f"\n=== {title} ===")
        all_yes = False
        for p in cands:
            taken.add(p)
            a = "a" if all_yes else ask(f"  Vypnout {p}?  [a]no / [n]e / [v]še ve skupině / [q] konec: ")
            if a == "q":
                break
            if a == "v":
                all_yes, a = True, "a"
            if a == "a":
                chosen.append(p)

    others = [p for p in enabled if p.startswith("com.tcl.") and p not in taken and not PROTECTED.match(p)]
    if others:
        print("\nOstatní TCL balíčky (nechávám zapnuté – neznám jejich funkci, rozhodni sám později):")
        for p in others:
            print("   ", p)

    if not chosen:
        print("\nNic k vypnutí. Hotovo.")
        return
    print(f"\nVypnu {len(chosen)} balíčků:")
    for p in chosen:
        print("   ", p)
    if input("Pokračovat? [a/n]: ").strip().lower() != "a":
        return

    applied = []
    for p in chosen:
        out = tv.shell(f"pm disable-user --user 0 {p}", check=False)
        ok = "disabled" in out
        print(("  ✓ " if ok else "  ✗ ") + p + ("" if ok else f"  ({out})"))
        if ok:
            applied.append(p)
    path = tv.save_json(f"applied-{stamp}.json", {"model": model, "disabled": applied})
    tv.save_json("applied-latest.json", {"model": model, "disabled": applied})
    print(f"\n✓ Hotovo. Seznam změn: {path}")
    print("  Vrácení zpět:  python tools/restore.py " + tv.TARGET)
    print("  Doporučení: TV restartuj (adb reboot) a na konci vypni Ladění USB.")


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        sys.exit("\nPřerušeno, nic dalšího se nezměnilo.")
