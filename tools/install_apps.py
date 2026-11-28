#!/usr/bin/env python3
"""Doinstaluje na TV aplikace do docku: Kodi, Prime Video, YouTube, Oneplay, Twitch.

  python tools/install_apps.py 192.168.1.50

U každé chybějící aplikace:
  1. pokud leží ve složce apks/ soubor .apk (např. kodi.apk), nainstaluje ho přímo,
  2. jinak otevře na TV stránku v Obchodě Play – ty jen ovladačem zmáčkneš „Instalovat“.
"""
import time
from pathlib import Path

import tv

APPS = [
    ("Kodi", ["org.xbmc.kodi"]),
    ("Prime Video", ["com.amazon.amazonvideo.livingroom", "com.amazon.avod.thirdpartyclient"]),
    ("YouTube", ["com.google.android.youtube.tv", "com.google.android.youtube.googletv"]),
    ("Oneplay", ["net.cme.voyo.cz"]),
    ("Twitch", ["tv.twitch.android.app", "tv.twitch.android.viewer"]),
]
APK_DIR = Path(__file__).resolve().parent.parent / "apks"


def installed(pkgs, have):
    return any(p in have for p in pkgs)


def main():
    tv.connect()
    have = set(tv.packages())
    disabled = set(tv.packages("-d"))

    for name, pkgs in APPS:
        if installed(pkgs, have):
            for p in pkgs:
                if p in disabled:           # dřív vypnutá debloatem → zapnout
                    tv.shell(f"pm enable {p}", check=False)
                    print(f"  ↻ {name}: znovu zapnuto")
            print(f"✓ {name} je nainstalované")
            continue

        local = next((f for f in APK_DIR.glob("*.apk") if name.split()[0].lower() in f.name.lower()), None) \
            if APK_DIR.exists() else None
        if local:
            print(f"→ {name}: instaluji {local.name} …")
            print("  ", tv.adb("install", "-r", str(local), check=False))
            continue

        print(f"→ {name}: otevírám Obchod Play na televizi …")
        tv.shell(f"am start -a android.intent.action.VIEW -d market://details?id={pkgs[0]}", check=False)
        input(f"   Na TV zmáčkni 'Instalovat'. Až se {name} stáhne, stiskni tady Enter … ")
        time.sleep(1)
        if installed(pkgs, set(tv.packages())):
            print(f"✓ {name} nainstalováno")
        else:
            print(f"✗ {name} zatím není – lze doinstalovat později přímo z dlaždice v MůjTV")

    tv.shell("input keyevent KEYCODE_HOME", check=False)
    print("\nHotovo. Aplikace se objeví v docku MůjTV.")


if __name__ == "__main__":
    main()
