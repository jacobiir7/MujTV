"""Společné funkce: připojení k TV přes ADB po Wi-Fi.

Potřebuješ Android platform-tools (příkaz `adb`):
  Windows: https://developer.android.com/tools/releases/platform-tools  (rozbal a přidej do PATH)
  macOS:   brew install android-platform-tools
  Linux:   sudo apt install adb
"""
import json
import os
import shutil
import subprocess
import sys
import time
from pathlib import Path

STATE_DIR = Path.home() / ".mujtv"
STATE_DIR.mkdir(exist_ok=True)


def host() -> str:
    h = os.environ.get("TV_HOST") or (sys.argv[1] if len(sys.argv) > 1 and not sys.argv[1].startswith("-") else "")
    if not h:
        h = input("IP adresa televize (Nastavení → Síť → Stav sítě), např. 192.168.1.50: ").strip()
    return h if ":" in h else h + ":5555"


def adb(*args, check=True) -> str:
    if not shutil.which("adb"):
        sys.exit("Chybí příkaz 'adb'. Nainstaluj Android platform-tools (viz začátek tools/tv.py).")
    r = subprocess.run(["adb", "-s", TARGET, *args], capture_output=True, text=True)
    if check and r.returncode != 0:
        raise RuntimeError((r.stderr or r.stdout).strip())
    return r.stdout.strip()


def shell(cmd: str, check=True) -> str:
    return adb("shell", cmd, check=check)


def connect() -> str:
    global TARGET
    TARGET = host()
    print(f"Připojuji se k {TARGET} … (na TV potvrď 'Povolit ladění USB', zaškrtni 'Vždy povolit')")
    for _ in range(3):
        out = subprocess.run(["adb", "connect", TARGET], capture_output=True, text=True).stdout
        time.sleep(2)
        state = subprocess.run(["adb", "-s", TARGET, "get-state"], capture_output=True, text=True).stdout.strip()
        if state == "device":
            model = shell("getprop ro.product.model")
            android = shell("getprop ro.build.version.release")
            print(f"✓ Připojeno: {model}, Android {android}")
            return model
        print("  …", out.strip() or "čekám na potvrzení na TV")
        time.sleep(4)
    sys.exit("Nepodařilo se připojit. Zkontroluj IP, že je zapnuté 'Ladění USB' a že TV i PC jsou ve stejné síti.")


def packages(flag: str = "") -> list[str]:
    out = shell(f"pm list packages {flag}")
    return sorted(l.replace("package:", "").strip() for l in out.splitlines() if l.startswith("package:"))


def save_json(name: str, data) -> Path:
    p = STATE_DIR / name
    p.write_text(json.dumps(data, indent=2, ensure_ascii=False), encoding="utf-8")
    return p


TARGET = ""
