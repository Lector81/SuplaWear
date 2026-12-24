# Supla Wear

![Supla Wear: brama, lista kanałów i termostat na zegarku](grafiki/baner.png)

Steruj domem prosto z nadgarstka. **Supla Wear** to nieoficjalny klient [SUPLA](https://www.supla.org) na zegarki z Wear OS 3 lub nowszym,
na przykład Galaxy Watch4 i nowsze. Łączy się bezpośrednio z Twoim serwerem SUPLA, bez aplikacji pośredniczącej na telefonie.

**[Pobierz najnowszą wersję](https://github.com/Lector81/SuplaWear/releases/latest)** · [Instalacja](#instalacja-krok-po-kroku) · [Problemy](#gdy-coś-nie-działa) · [Wesprzyj projekt](#wesprzyj-projekt)

## Co potrafi

- **Wszystkie Twoje kanały** z uprawnień w SUPLA Cloud, pogrupowane według lokalizacji, w wybranej przez Ciebie kolejności.
- **Sterowanie** bramami, furtkami, światłem, ściemniaczami, roletami, zaworami i termostatami.
- **Podgląd** temperatury, zużycia energii i wody oraz stanu czujników.
- **Bezpieczne bramy:** otwarcie wymaga przytrzymania przycisku, więc przypadkowe dotknięcie nic nie zrobi.
- **Kafelek** z szybkim przejściem do czterech pierwszych kanałów.

![Ekrany: lista według lokalizacji, brama, ściemniacz, roleta, termostat i własna kolejność](grafiki/ekrany.png)

> **Status:** wczesna wersja do testów. Uwagi i błędy zgłaszaj w [Issues](https://github.com/Lector81/SuplaWear/issues). Podaj model zegarka
> i treść komunikatu, a na zdjęciach zasłoń swój e-mail i adres serwera.

## Instalacja krok po kroku

### 1. Przygotuj

- zegarek z Wear OS 3 lub nowszym
- komputer w tej samej sieci Wi-Fi co zegarek
- program `adb` na komputerze: pobierz [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) i rozpakuj

### 2. Pobierz aplikację

Pobierz [SuplaWear.apk](https://github.com/Lector81/SuplaWear/releases/latest/download/SuplaWear.apk) i zapisz w folderze z programem `adb`.
Starsze wersje i opis zmian są w [wydaniach](https://github.com/Lector81/SuplaWear/releases).

### 3. Włącz debugowanie na zegarku

1. Otwórz **Ustawienia → Informacje o zegarku → Oprogramowanie** i kilka razy dotknij wersji oprogramowania, aż pojawi się informacja o trybie programisty.
2. Wróć do **Ustawień**, otwórz **Opcje programisty** i włącz **Debugowanie ADB**, a potem **Debugowanie bezprzewodowe**.

### 4. Zainstaluj

1. Na komputerze otwórz wiersz poleceń w folderze z `adb` i `SuplaWear.apk`. W PowerShell pisz `.\adb` zamiast `adb`.
2. Na zegarku, w **Debugowaniu bezprzewodowym**, wybierz **Paruj nowe urządzenie**. Wpisz pokazany adres z portem, a po pytaniu kod:
   ```
   adb pair ADRES:PORT
   ```
3. Wróć na główny ekran debugowania bezprzewodowego. Jest tam ten sam adres, ale **inny port**:
   ```
   adb connect ADRES:PORT
   ```
4. Zainstaluj aplikację:
   ```
   adb install -r SuplaWear.apk
   ```
5. Wyłącz na zegarku debugowanie bezprzewodowe, bo zużywa baterię.

### 5. Połącz z SUPLA

1. W SUPLA Cloud na stronie **Smartfony** włącz dodawanie nowych smartfonów.
2. Na zegarku otwórz **Supla Wear → Połączenie → E-mail konta** i wpisz adres swojego konta. Pole **Serwer** zostaw puste, znajdzie się sam. Wpisz go tylko, gdy masz własny serwer.
3. W SUPLA Cloud przypisz zegarkowi **identyfikator dostępu**. On decyduje, które lokalizacje i kanały widać.

### 6. Dodaj kafelek (nieobowiązkowo)

1. Otwórz raz aplikację, żeby wczytała kanały.
2. Na tarczy zegarka przesuń palcem w lewo do końca kafelków, wybierz dodawanie i znajdź **SUPLA: kanały**.

Kafelek pokazuje cztery pierwsze kanały, którymi można sterować. Dotknięcie otwiera stronę kanału i niczego jeszcze nie włącza.
Które to kanały, zależy od kolejności ustawionej w aplikacji.

## Używanie

- **Bramy, furtki i drzwi** wymagają przytrzymania przycisku.
- **Kolejność** lokalizacji i kanałów: **Ustawienia → Kolejność**.
- **Kanały przypisane do innych**, na przykład czujnik bramy albo licznik przekaźnika, widać przy kanale głównym.
- **Połączenie** działa tylko przy otwartej aplikacji, żeby oszczędzać baterię. Dlatego kafelek nie pokazuje stanów.

## Aktualizacja

Pobierz nowy plik, włącz debugowanie bezprzewodowe i powtórz `adb connect` oraz `adb install -r SuplaWear.apk`. Ustawienia zostają.

## Gdy coś nie działa

| Objaw | Co zrobić |
|---|---|
| `adb connect` się nie udaje | Sprawdź port na głównym ekranie debugowania bezprzewodowego. Jest inny niż przy parowaniu i zmienia się po ponownym włączeniu. |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Usuń starą wersję: `adb uninstall pl.lector.suplawear`, potem zainstaluj nową i ustaw połączenie od nowa. |
| „Nie znaleziono serwera dla tego adresu” | Sprawdź e-mail. Jeśli jest dobry, wpisz serwer ręcznie. |
| Brak kanałów | Przypisz zegarkowi identyfikator dostępu w SUPLA Cloud i sprawdź jego lokalizacje. |
| Kafelek prosi o otwarcie aplikacji | Otwórz aplikację, poczekaj na listę kanałów i ją zamknij. |

## Wesprzyj projekt

Supla Wear jest darmowa i rozwijam ją po godzinach. Jeśli Ci się przydaje, możesz postawić mi kawę:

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
