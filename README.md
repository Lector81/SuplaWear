# Suplik – Supla na zegarku z Wear OS

![Suplik – Supla na zegarku z Wear OS](grafiki/baner.png)

Steruj domem prosto z nadgarstka. **Suplik** to nieoficjalny klient [SUPLA](https://www.supla.org) na zegarki z Wear OS 3 lub nowszym,
na przykład Galaxy Watch4 i nowsze. Łączy się bezpośrednio z Twoim serwerem SUPLA, bez aplikacji pośredniczącej na telefonie.

**[Pobierz najnowszą wersję](https://github.com/Lector81/SuplikWearOS/releases/latest)** · [Instalacja](#instalacja-krok-po-kroku) · [Problemy](#gdy-coś-nie-działa) · [Wesprzyj projekt](#wesprzyj-projekt)

## Co potrafi

- **Wszystkie Twoje kanały** z uprawnień w SUPLA Cloud, pogrupowane według lokalizacji, w wybranej przez Ciebie kolejności.
- **Sterowanie** bramami, furtkami, światłem, ściemniaczami, roletami, zaworami i termostatami.
- **Grupy** z SUPLA Cloud: na przykład wszystkie światła albo rolety naraz.
- **Podgląd** temperatury, zużycia energii i wody oraz stanu czujników.
- **Bezpieczne bramy:** otwarcie wymaga przytrzymania przycisku, więc przypadkowe dotknięcie nic nie zrobi.
- **Kafelek** z czterema wybranymi kanałami lub grupami i odczytami, np. temperatury.
- **Aktualizacje z zegarka:** aplikacja sama powie, że jest nowa wersja, i zainstaluje ją po Twojej zgodzie, bez komputera.

![Ekrany: lista według lokalizacji, brama, ściemniacz, roleta, termostat, kafelek, grupa świateł i aktualizacja z zegarka](grafiki/ekrany.png)

> **Nowa nazwa:** do wersji 0.4.0 aplikacja nazywała się Supla Wear. Wystarczy ją zaktualizować, ustawienia zostaną.

> **Status:** wczesna wersja do testów. Uwagi i błędy zgłaszaj w [Issues](https://github.com/Lector81/SuplikWearOS/issues). Podaj model zegarka
> i treść komunikatu, a na zdjęciach zasłoń swój e-mail i adres serwera.

## Instalacja krok po kroku

### 1. Przygotuj

- zegarek z Wear OS 3 lub nowszym
- komputer w tej samej sieci Wi-Fi co zegarek (kabel nie jest potrzebny)

Na Macu i Linuksie przejdź kroki 1 i 2, a potem [zainstaluj ręcznie](#instalacja-ręczna).

### 2. Włącz debugowanie na zegarku

1. Otwórz **Ustawienia → Informacje o zegarku → Oprogramowanie** i kilka razy dotknij wersji oprogramowania, aż pojawi się informacja o trybie programisty.
2. Wróć do **Ustawień**, otwórz **Opcje programisty** i włącz **Debugowanie ADB**, a potem **Debugowanie bezprzewodowe**.

### 3. Uruchom instalator (Windows)

1. Pobierz [Suplik-instalator-Windows.zip](https://github.com/Lector81/SuplikWearOS/releases/latest/download/Suplik-instalator-Windows.zip) i **rozpakuj go** do folderu.
2. Uruchom **Instaluj.bat**. Jeśli Windows ostrzeże o nieznanym wydawcy, wybierz **Więcej informacji → Uruchom mimo to**. To zwykły skrypt, możesz [zajrzeć do środka](instalator/instaluj.ps1).
3. Na zegarku, w **Debugowaniu bezprzewodowym**, wybierz **Paruj nowe urządzenie** i przepisz do instalatora kod. Jeśli instalator o to poprosi, przepisz też adres.
4. Po instalacji wyłącz na zegarku debugowanie bezprzewodowe, bo zużywa baterię.

### 4. Połącz z SUPLA

1. W SUPLA Cloud na stronie **Smartfony** włącz dodawanie nowych smartfonów.
2. Na zegarku otwórz **Suplik → Połączenie → E-mail konta** i wpisz adres swojego konta. Pole **Serwer** zostaw puste, znajdzie się sam. Wpisz go tylko, gdy masz własny serwer.
3. W SUPLA Cloud przypisz zegarkowi **identyfikator dostępu**. On decyduje, które lokalizacje i kanały widać.

### 5. Dodaj kafelek (nieobowiązkowo)

1. Otwórz raz aplikację, żeby wczytała kanały.
2. Na tarczy zegarka przesuń palcem w lewo do końca kafelków, wybierz dodawanie i znajdź **Suplik: kanały**.

Na początku kafelek pokazuje cztery pierwsze kanały, którymi można sterować. Własne wybierzesz w aplikacji: **Ustawienia → Kafelek**.
Są tam cztery miejsca, w każde wstawisz dowolny kanał, także termometr, albo grupę. Na części zegarków ten sam wybór może otwierać edycja po przytrzymaniu kafelka.

- Dotknięcie otwiera stronę kanału i niczego jeszcze nie włącza.
- Termometry, czujniki i termostaty pokazują odczyt i jego godzinę. Gdy spojrzysz na kafelek, aplikacja łączy się na chwilę z SUPLA i go odświeża, najwyżej raz na minutę.
- Stanu bram, świateł i rolet kafelek nie pokazuje, bo nieaktualny mógłby wprowadzić w błąd.

## Używanie

- **Bramy, furtki i drzwi** wymagają przytrzymania przycisku.
- **Grupy** tworzysz w SUPLA Cloud. Na zegarku są pod przyciskiem **Grupy** na górze listy, a bez grup na koncie przycisku nie ma. Polecenie dostają wszystkie urządzenia z grupy.
- **Grupy bram** z czujnikami mają osobne przyciski do zamknięcia otwartych i otwarcia zamkniętych. Bez czujników impuls dostaje każda brama z grupy.
- **Kolejność** lokalizacji i kanałów: **Ustawienia → Kolejność**.
- **Kanały przypisane do innych**, na przykład czujnik bramy albo licznik przekaźnika, widać przy kanale głównym.
- **Połączenie** działa przy otwartej aplikacji i przez chwilę po spojrzeniu na kafelek z odczytami, żeby oszczędzać baterię.

## Aktualizacja

### Z zegarka (od wersji 0.4.0)

1. Gdy pojawi się nowa wersja, na górze listy kanałów zobaczysz **Nowa wersja**. Dotknij jej, a potem **Aktualizuj**.
2. Za pierwszym razem zegarek wymaga zgody: dotknij **Otwórz ustawienie**, przewiń i włącz instalowanie nieznanych aplikacji (*Install unknown apps*), po czym wróć do aplikacji Suplik.
3. Potwierdź pytanie zegarka o aktualizację, a potem otwórz aplikację ponownie. Ustawienia zostają.

Aplikacja sprawdza nową wersję na GitHubie najwyżej raz dziennie, po otwarciu. Możesz to wyłączyć w **Ustawienia → Aktualizacje → Sprawdzaj automatycznie**
i sprawdzać ręcznie przyciskiem **Sprawdź aktualizacje**. Bez Twojej zgody nic się nie pobiera ani nie instaluje.

### Z komputera

Potrzebne przy wersji starszej niż 0.4.0 albo gdy zegarek nie pozwala na instalację. Włącz na zegarku debugowanie bezprzewodowe i uruchom
[instalator](#3-uruchom-instalator-windows) ponownie. Przy ręcznej instalacji pobierz nowy plik APK i powtórz `adb connect` oraz `adb install -r Suplik.apk`.

## Instalacja ręczna

Dla tych, którzy wolą sami użyć `adb`, oraz dla użytkowników Maca i Linuksa.

1. Pobierz [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) (program `adb`) i rozpakuj.
2. Pobierz [Suplik.apk](https://github.com/Lector81/SuplikWearOS/releases/latest/download/Suplik.apk) do tego samego folderu i otwórz w nim wiersz poleceń. W PowerShell pisz `.\adb` zamiast `adb`, na Macu i Linuksie `./adb`.
3. Na zegarku, w **Debugowaniu bezprzewodowym**, wybierz **Paruj nowe urządzenie**. Wpisz pokazany adres z portem, a po pytaniu kod:
   ```
   adb pair ADRES:PORT
   ```
4. Wróć na główny ekran debugowania bezprzewodowego. Jest tam ten sam adres, ale **inny port**:
   ```
   adb connect ADRES:PORT
   ```
5. Zainstaluj aplikację i wyłącz na zegarku debugowanie bezprzewodowe:
   ```
   adb install -r Suplik.apk
   ```

Starsze wersje i opis zmian są w [wydaniach](https://github.com/Lector81/SuplikWearOS/releases).

## Gdy coś nie działa

| Objaw | Co zrobić |
|---|---|
| Instalator nie znajduje zegarka | Sprawdź, czy zegarek i komputer są w tej samej sieci Wi-Fi (nie w sieci dla gości) i czy VPN jest wyłączony. Przepisz adres ręcznie, gdy o niego zapyta. |
| `adb connect` się nie udaje | Sprawdź port na głównym ekranie debugowania bezprzewodowego. Jest inny niż przy parowaniu i zmienia się po ponownym włączeniu. |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Usuń starą wersję: `adb uninstall pl.lector.suplawear`, potem zainstaluj nową i ustaw połączenie od nowa. |
| „Nie znaleziono serwera dla tego adresu” | Sprawdź e-mail. Jeśli jest dobry, wpisz serwer ręcznie. |
| Brak kanałów | Przypisz zegarkowi identyfikator dostępu w SUPLA Cloud i sprawdź jego lokalizacje. |
| „Zegarek nie pozwolił na instalację” | Ten zegarek blokuje aktualizację z aplikacji. Zrób ją [z komputera](#z-komputera). |
| Kafelek prosi o otwarcie aplikacji | Otwórz aplikację, poczekaj na listę kanałów i ją zamknij. |

## Wesprzyj projekt

Suplik jest darmowy i rozwijam go po godzinach. Jeśli Ci się przydaje, możesz postawić mi kawę:

- [buycoffee.to/lector](https://buycoffee.to/lector)
- [PayPal](https://www.paypal.com/paypalme/Lector)

Wpłata jest dobrowolna i niczego nie odblokowuje, wszystkie funkcje są dostępne dla każdego. Pomaga też zgłoszenie błędu albo gwiazdka na GitHubie. Dziękuję!

## Dla programistów

GitHub buduje APK po każdej zmianie (Actions → Budowanie). Ostatni plik i zdjęcia ekranów trafiają do gałęzi `podglad`.
Sekret `APK_KLUCZ` (keystore PKCS12 w base64) daje stały podpis; bez niego nowej wersji nie da się wgrać na starą bez odinstalowania.
Testy rdzenia na komputerze: `tests/uruchom.sh`.

Wydanie powstaje samo, gdy w `app/build.gradle.kts` pojawi się nowy numer `versionName` (podnieś też `versionCode`), a w `ZMIANY.md` jego opis.
Warunkiem są udane testy i stały podpis.

## Licencja

GPL-2.0-or-later. Katalog `app/src/main/cpp/supla_common` pochodzi z projektu SUPLA (AC SOFTWARE SP. Z O.O.). Projekt hobbystyczny,
niezwiązany oficjalnie z zespołem SUPLA.
