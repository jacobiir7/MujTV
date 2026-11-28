#!/usr/bin/env python3
"""Vrátí vše zpět: znovu zapne vypnuté balíčky a vrátí původní domovskou obrazovku.

  python tools/restore.py 192.168.1.50            # vrátí poslední debloat
  python tools/restore.py 192.168.1.50 --all      # zapne VŠECHNY uživatelsky vypnuté balíčky
  python tools/restore.py 192.168.1.50 --launcher # jen vrátí původní launcher Google TV
  (přidej --uninstall, pokud chceš MůjTV úplně odinstalovat)
"""
import json
import sys

import tv

STOCK = ["com.google.android.apps.tv.launcherx", "com.google.android.tungsten.setupwraith",
         "com.google.android.tvlauncher", "com.tcl.waterfall.overseas"]


def enable(p):
    out = tv.shell(f"pm enable {p}", check=False)
    print(("  ✓ " if "enabled" in out else "  · ") + p)


def main():
    tv.connect()
    if "--launcher" in sys.argv or "--all" in sys.argv:
        for p in STOCK:
            enable(p)
        if "--uninstall" in sys.argv:
            print(tv.adb("uninstall", "cz.mujtv.launcher", check=False))
        print("Původní domovská obrazovka je zapnutá. Zmáčkni Home a vyber ji, nebo spusť s --uninstall.")
    if "--launcher" in sys.argv:
        return
    if "--all" in sys.argv:
        pkgs = tv.packages("-d")
    else:
        f = tv.STATE_DIR / "applied-latest.json"
        if not f.exists():
            sys.exit("Nenalezen ~/.mujtv/applied-latest.json – použij --all.")
        pkgs = json.loads(f.read_text(encoding="utf-8"))["disabled"]
    for p in pkgs:
        enable(p)
    print("\n✓ Obnoveno. Doporučuji restart TV:  adb -s", tv.TARGET, "reboot")


if __name__ == "__main__":
    main()
