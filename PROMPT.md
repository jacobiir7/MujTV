Pomoz mi nastavit MůjTV na mé TCL Smart TV (Google TV). Komunikuj česky.

1. Zkontroluj, že mám `python3` a `adb`; když ne, řekni mi přesně, jak je nainstalovat pro můj systém.
2. Zeptej se na IP adresu TV a ověř připojení (`python tools/tv.py` logika / `adb connect IP:5555`).
   Připomeň mi potvrdit na TV dialog „Povolit ladění“.
3. Pokud ve složce není `MujTV.apk`, pomoz mi ho postavit (GitHub Actions nebo `gradle assembleRelease` v `launcher/`).
4. Spusť `python tools/install_launcher.py <IP> MujTV.apk`.
5. Vypiš zapnuté balíčky (`adb shell pm list packages -e`) a navrhni, co vypnout – reklamy, telemetrie,
   TCL doplňky. U každé skupiny se mě zeptej, než cokoli změníš. Nikdy nevypínej nic z `PROTECTED`
   v `tools/debloat.py` a nikdy nevypínej jedinou domovskou obrazovku. Použij `python tools/debloat.py <IP>`.
6. Zeptej se, jestli chci skrýt původní Google TV Home (`--replace-stock`).
7. Nakonec mi připomeň vypnout Ladění USB a řekni, jak vše vrátit (`tools/restore.py`).
