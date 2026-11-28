# MůjTV – čistá domovská obrazovka pro TCL Smart TV (Google TV)

Stejný princip jako [CleanYourTV](https://github.com/Gathin23/cleanyourtv):
nejde o nový operační systém (ten na TCL bez odemčení nenahraješ), ale o
**vlastní domovskou obrazovku (launcher)** + **vypnutí reklam a bloatwaru přes Wi-Fi**.
Bez rootu, bez kabelu, vše jde vrátit.

## Nejrychlejší cesta (Windows)
Postup krok za krokem je v **NAVOD.txt**. Stručně: nahraj složku na GitHub (postaví APK),
na TV zapni Ladění USB a na PC dej dvojklik na **NASTAVIT.bat**. Python ani nic dalšího
instalovat nemusíš – skript si stáhne adb, najde TV v síti a vše nainstaluje.
Vrácení zpět: **OBNOVIT.bat**.

macOS/Linux: `python3 tools/nastav_vse.py 192.168.1.50`

## Co dostaneš
- Tmavá domovská obrazovka ve stylu Apple TV: hodiny, datum, pozdrav
- Horní polička – velký náhled vybrané aplikace s barevnou září podle jejího loga
- Dock s pevnými aplikacemi **Kodi, Prime Video, YouTube, Oneplay, Twitch** (chybějící se nabídnou k instalaci)
- Ovládání jako na Apple TV: dlaždice se při výběru zvětší, zvednou se stínem, přeběhne přes ně lesk a ukáže se název;
  tlačítka **Vstupy**, **Síť**, **Nastavení** jsou šedé kapsle, které při výběru zbělají
- Ostatní aplikace v mřížce – můžeš je přidat do docku nebo skrýt
- Pevné aplikace změníš v `MainActivity.java` → pole `PINNED`
- 5 barevných témat (Půlnoc, Oceán, Grafit, Les, Západ slunce), nastavitelný počet sloupců
- Podržení OK (nebo tlačítko Menu) na aplikaci → přidat/odebrat z docku, skrýt, info
- Žádné oprávnění k internetu, žádné reklamy, malé APK

## Krok 1 – Postav APK (zdarma v cloudu, nic neinstaluješ)
1. Na GitHubu vytvoř nový repozitář a nahraj do něj celý obsah této složky.
2. Záložka **Actions** → workflow *Build APK* se spustí sám (cca 3–5 min).
3. Otevři dokončený běh → dole **Artifacts → MujTV-apk** → stáhni a rozbal `MujTV.apk`.

(Lokálně: Android Studio → otevřít složku `launcher` → Build → Build APK.)

## Krok 2 – Zapni na TV ladění
1. Nastavení → Systém → Informace → 7× klikni na **Sestavení OS Android TV** → jsi vývojář.
2. Nastavení → Systém → Možnosti pro vývojáře → zapni **Ladění USB** (u některých TCL i **Síťové ladění**).
3. Zjisti IP televize: Nastavení → Síť a internet → tvoje Wi-Fi.

## Krok 3 – Na počítači
Potřebuješ Python 3 a `adb` (Android platform-tools).

```bash
python tools/install_launcher.py 192.168.1.50 MujTV.apk                 # nainstaluje a nastaví jako Home
python tools/debloat.py 192.168.1.50                                    # vypne reklamy/telemetrii (ptá se u každé)
python tools/install_launcher.py 192.168.1.50 MujTV.apk --replace-stock # volitelně: úplně skryje původní Google TV Home
```
Při prvním připojení potvrď na TV dialog **Povolit ladění** → *Vždy povolit*.

## Vrácení zpět
```bash
python tools/restore.py 192.168.1.50              # zapne vše, co debloat vypnul
python tools/restore.py 192.168.1.50 --launcher   # vrátí původní domovskou obrazovku
python tools/restore.py 192.168.1.50 --all        # zapne úplně všechno vypnuté
```
Zálohy a seznamy změn jsou v `~/.mujtv/`. Nic se neodinstalovává.

## Důležité
- Aktualizace firmwaru TCL může vypnuté aplikace znovu zapnout → stačí spustit `debloat.py` znovu.
- Síťové ladění je nešifrované – **po dokončení ho na TV vypni**.
- Některé TCL modely pro čínský trh jiný launcher odmítají; evropské Google TV modely fungují.
- Vzhled si upravíš v `launcher/app/src/main/java/cz/mujtv/launcher/MainActivity.java`
  (pole `THEMES` = barvy, `PINNED` = aplikace v docku).
- Kodi můžeš místo z Obchodu Play nainstalovat z APK: dej `kodi.apk` do složky `apks/`.

## S Claude Code
Otevři složku v Claude Code a vlož obsah `PROMPT.md` – provede tě vším krok za krokem.
