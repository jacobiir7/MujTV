#!/usr/bin/env python3
"""Nainstaluje MůjTV launcher a nastaví ho jako domovskou obrazovku.

  python tools/install_launcher.py 192.168.1.50 MujTV.apk
  python tools/install_launcher.py 192.168.1.50 MujTV.apk --replace-stock

--replace-stock vypne i původní domovskou obrazovku Google TV / TCL (jinak ji tlačítko Home
může pořád otevírat). Vrátit jde přes:  python tools/restore.py <IP> --launcher
"""
import sys
from pathlib import Path

import tv

ME = "cz.mujtv.launcher"
STOCK = ["com.google.android.apps.tv.launcherx", "com.google.android.tungsten.setupwraith",
         "com.google.android.tvlauncher", "com.tcl.waterfall.overseas"]


def main():
    apk = next((a for a in sys.argv[1:] if a.lower().endswith(".apk")), None)
    if not apk:
        found = sorted(Path(".").rglob("*.apk"))
        apk = str(found[0]) if found else input("Cesta k APK: ").strip()
    tv.connect()
    print("Instaluji", apk, "…")
    print(tv.adb("install", "-r", apk))

    tv.shell(f"cmd package set-home-activity {ME}/.MainActivity", check=False)

    if "--replace-stock" in sys.argv:
        installed = tv.packages("-e")
        if ME not in installed:
            sys.exit("Launcher se nenainstaloval – původní domovskou obrazovku nevypínám.")
        for p in STOCK:
            if p in installed:
                out = tv.shell(f"pm disable-user --user 0 {p}", check=False)
                print(("  ✓ vypnuto " if "disabled" in out else "  · ") + p)
        tv.save_json("launcher-replaced.json", {"disabled": [p for p in STOCK if p in installed]})

    tv.shell("input keyevent KEYCODE_HOME", check=False)
    print("\n✓ Hotovo – na TV zmáčkni Home. Pokud se zeptá, vyber 'MůjTV' → 'Vždy'.")
    print("  Na konci vypni Ladění USB (Nastavení → Systém → Možnosti pro vývojáře).")


if __name__ == "__main__":
    main()
