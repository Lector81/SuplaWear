# Supla Wear

Klient SUPLA na zegarki z Wear OS 3 lub nowszym (Galaxy Watch4 i nowsze). Pokazuje kanały, do których zegarek ma uprawnienia w SUPLA Cloud,
pogrupowane według lokalizacji. Kanały przypisane do innych, na przykład czujnik bramy albo licznik przekaźnika, widać przy kanale głównym. Dotknięcie kanału otwiera jego stronę ze sterowaniem.

> **Status:** pierwsza wersja. Rdzeń i układ listy mają testy automatyczne; działanie na prawdziwym zegarku czeka na sprawdzenie.

## Pierwsze połączenie

1. W SUPLA Cloud na stronie **Smartfony** włącz dodawanie nowych smartfonów.
2. Na zegarku: **Połączenie → E-mail konta**. Serwer znajdzie się sam; własny serwer wpisz w polu **Serwer**.
3. W SUPLA Cloud przypisz zegarkowi **identyfikator dostępu**. On decyduje, które lokalizacje i kanały widać.

Bramy, furtki i drzwi wymagają przytrzymania przycisku. Połączenie działa tylko przy otwartej aplikacji, żeby oszczędzać baterię.
Kolejność lokalizacji i kanałów: **Ustawienia → Kolejność**.

## Instalacja pliku APK

Pobierz [najnowsze wydanie](https://github.com/Lector81/SuplaWear/releases/latest/download/SuplaWear.apk)
([wszystkie wersje i opis zmian](https://github.com/Lector81/SuplaWear/releases)).

Na zegarku włącz opcje programisty (Ustawienia → Informacje o zegarku → Oprogramowanie → kilka razy dotknij wersji oprogramowania), a w nich
**Debugowanie ADB** i **Debugowanie bezprzewodowe**. Na komputerze w tej samej sieci Wi-Fi:

```
adb pair ADRES:PORT        # „Paruj nowe urządzenie” na zegarku pokazuje adres i kod
adb connect ADRES:PORT     # adres z głównego ekranu debugowania bezprzewodowego
adb install -r SuplaWear.apk
```

## Budowanie

GitHub buduje APK po każdej zmianie (Actions → Budowanie → Artifacts). Sekret `APK_KLUCZ` (keystore PKCS12 w base64) daje stały podpis;
bez niego nowej wersji nie da się wgrać na starą bez odinstalowania. Testy rdzenia na komputerze: `tests/uruchom.sh`.

Wydanie powstaje samo, gdy w `app/build.gradle.kts` pojawi się nowy numer `versionName` (podnieś też `versionCode`), a w `ZMIANY.md` jego opis.
Warunkiem są udane testy i stały podpis.

## Licencja

GPL-2.0-or-later. Katalog `app/src/main/cpp/supla_common` pochodzi z projektu SUPLA (AC SOFTWARE SP. Z O.O.). Projekt hobbystyczny,
niezwiązany oficjalnie z zespołem SUPLA.
