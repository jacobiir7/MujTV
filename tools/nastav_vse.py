#!/usr/bin/env python3
"""Vše najednou: připojení přes Wi-Fi → MůjTV launcher → aplikace → vyčištění.

  python tools/nastav_vse.py 192.168.1.50
"""
import os
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent


def run(script, *extra):
    print(f"\n{'=' * 60}\n  {script}\n{'=' * 60}")
    r = subprocess.run([sys.executable, str(HERE / script), os.environ["TV_HOST"], *extra])
    if r.returncode != 0:
        sys.exit(f"Krok {script} selhal – oprav chybu výše a spusť znovu (hotové kroky se jen přeskočí).")


def main():
    host = sys.argv[1] if len(sys.argv) > 1 else input("IP adresa televize: ").strip()
    os.environ["TV_HOST"] = host

    apk = next(iter(sorted(ROOT.rglob("MujTV*.apk"))), None) or next(iter(sorted(ROOT.rglob("app-*.apk"))), None)
    if not apk:
        sys.exit("Nenašel jsem MujTV.apk. Stáhni ho z GitHub Actions (viz README) a dej do této složky.")

    run("install_launcher.py", str(apk))
    run("install_apps.py")
    if input("\nVyčistit TV od reklam a bloatwaru? [a/n]: ").strip().lower() == "a":
        run("debloat.py")
    if input("\nSkrýt úplně původní domovskou obrazovku Google TV? [a/n]: ").strip().lower() == "a":
        run("install_launcher.py", str(apk), "--replace-stock")

    print("\n✓ Hotovo! Nezapomeň na TV vypnout Ladění USB (Možnosti pro vývojáře).")


if __name__ == "__main__":
    main()
