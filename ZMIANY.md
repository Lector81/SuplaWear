# Zmiany

Nowy numer `versionName` w `app/build.gradle.kts` razem z opisem tutaj tworzy nowe wydanie.

## 0.6.0

- **Grupy z SUPLA Cloud:** nowy przycisk **Grupy** na górze listy. Jednym dotknięciem włączysz wszystkie światła albo zasłonisz wszystkie rolety.
- Przy grupie widać jej stan, na przykład „Włączone 3 z 5”, i listę urządzeń, które do niej należą.
- Grupy bram wymagają przytrzymania. Gdy część jest otwarta, są dwa osobne przyciski: **Zamknij otwarte** i **Otwórz zamknięte**.
- Grupę możesz też wstawić na kafelek: **Ustawienia → Kafelek**.

## 0.5.0

- Wybór kanałów na kafelek: **Ustawienia → Kafelek**. Cztery miejsca, w każde dowolny kanał, także termometr lub inny czujnik.
- Termometry, czujniki i termostaty pokazują na kafelku odczyt i jego godzinę. Odświeża się, gdy patrzysz na kafelek, bez otwierania aplikacji.
- Bez wyboru kafelek działa jak dotąd: pierwsze cztery kanały do sterowania.

## 0.4.3

- Nowa ikona aplikacji.

## 0.4.2

- Nowy adres projektu: github.com/Lector81/SuplikWearOS. Aplikacja i instalator szukają nowych wersji już pod nim. Stare linki nadal działają.

## 0.4.1

- Nowa nazwa: **Suplik – Supla na zegarku z Wear OS**. To ta sama aplikacja, ustawienia zostają. Na liście aplikacji szukaj teraz nazwy Suplik.
- Kafelek nazywa się teraz **Suplik: kanały**.
- Pliki `SuplaWear…` w wydaniu to kopie plików `Suplik…` dla starszych wersji i linków.

## 0.4.0

- Aktualizacje prosto z zegarka: aplikacja raz dziennie sprawdza, czy jest nowa wersja, i pokazuje to na górze listy. Pobiera ją i instaluje dopiero po Twojej zgodzie.
- **Ustawienia → Aktualizacje**: ręczne sprawdzanie i przełącznik automatycznego, domyślnie włączony.
- Tę wersję trzeba jeszcze wgrać z komputera. Następne zainstalujesz już z zegarka.

## 0.3.2

- Instalator dla Windows (`SuplaWear-instalator-Windows.zip`): rozpakuj, uruchom `Instaluj.bat`, przepisz kod z zegarka. Program `adb` i najnowszą wersję aplikacji pobiera sam. Uruchomiony ponownie aktualizuje aplikację.
- Sama aplikacja się nie zmieniła. Plik `SuplaWear.apk` do ręcznej instalacji jest nadal dostępny osobno.

## 0.3.1

- Poprawka: jeden z przypisanych kanałów, na przykład czujnik otwarcia bramy, nadal miał osobną pozycję na liście. Aplikacja gubiła pierwsze powiązanie z listy przysłanej przez serwer.

## 0.3.0

- Kafelek **SUPLA: kanały**: cztery pierwsze kanały, którymi można sterować, w kolejności ustawionej w aplikacji. Dotknięcie otwiera stronę kanału. Bramy nadal wymagają przytrzymania.
- Instrukcja ułożona po kolei: instalacja, połączenie z SUPLA, kafelek, najczęstsze problemy.

## 0.2.0

- Kanały przypisane w SUPLA do innego kanału nie są już pokazywane osobno: czujniki bram i rolet, termometry i pompy termostatów, liczniki przekaźników. Zostają na liście, gdy zegarek nie widzi kanału głównego.
- Przekaźnik lub światło z licznikiem pokazuje na liście zużycie, a na swojej stronie także moc, napięcie i prąd.
- Strona termostatu pokazuje temperaturę podłogi lub wody oraz pracę pompy i źródła ciepła. Termostat podrzędny zostaje na liście.
- Liczniki impulsów (woda, gaz, ciepło, prąd) pokazują stan.

## 0.1.1

- Poprawka: na urządzeniach bez klawiatury Wear OS, np. na telefonie, wpisywanie e-maila lub serwera zamykało aplikację. Teraz otwiera się zwykłe okno do wpisywania.

## 0.1.0

Pierwsza wersja: klient SUPLA na zegarki z Wear OS 3 lub nowszym.

- Lista wszystkich kanałów, do których zegarek ma uprawnienia, według lokalizacji.
- Strony sterowania między innymi dla świateł, rolet i termostatów.
- Bramy, furtki i drzwi wymagają przytrzymania przycisku.
- Kolejność lokalizacji i kanałów ustawiana na zegarku.

Sprawdzona w emulatorze. Działanie na prawdziwym zegarku i z SUPLA Cloud czeka na potwierdzenie.
