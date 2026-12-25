# Suplik - instalator na zegarek przez Wi-Fi (Windows PowerShell 5.1 lub nowszy).
# Pobiera adb od Google i najnowszy APK z GitHuba, paruje zegarek i wgrywa aplikacje. Niczego nie instaluje w systemie Windows.
param(
  [string]$Adb = '',          # gotowy adb zamiast pobierania
  [string]$Apk = '',          # gotowy plik APK zamiast najnowszego z GitHuba
  [int]$Port = 5038,          # osobny serwer adb, zeby nie przeszkadzac np. Android Studio (5037)
  [int]$Czekaj = 20           # ile sekund szukac zegarka w sieci
)
$ErrorActionPreference = 'Continue'
$ProgressPreference = 'SilentlyContinue'
try { [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false } catch { }
[Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12

$Pakiet = 'pl.lector.suplawear'
# Plik pod dawna nazwa (Supla Wear) jest w kazdym wydaniu
$AdresApk = 'https://github.com/Lector81/SuplikWearOS/releases/latest/download/SuplaWear.apk'
$AdresAdb = 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip'
$Wlasny = $Port -ne 5037
$env:ANDROID_ADB_SERVER_PORT = "$Port"

function Krok($t) { Write-Host ''; Write-Host $t -ForegroundColor Green }
function Info($t) { Write-Host "  $t" }
function Uwaga($t) { Write-Host "  $t" -ForegroundColor Yellow }
function Koniec([int]$kod) {
  if ($Wlasny -and $script:Adb -and (Test-Path $script:Adb)) { & $script:Adb kill-server 2>&1 | Out-Null }
  exit $kod
}
function Blad($t) { Write-Host ''; Write-Host "  $t" -ForegroundColor Red; Koniec 1 }
function Adb { ((& $script:Adb @args 2>&1 | ForEach-Object { "$_" }) -join "`n") }

# Pyta do 3 razy, az odpowiedz pasuje do wzorca
function Pytaj($pytanie, $wzor, $podpowiedz) {
  for ($i = 0; $i -lt 3; $i++) {
    $o = "$(Read-Host "  $pytanie")" -replace '\s', ''
    if ($o -match $wzor) { return $o }
    Uwaga $podpowiedz
  }
  Blad 'Nie udało się odczytać odpowiedzi. Uruchom instalator jeszcze raz.'
}
function TakNie($pytanie) { return ("$(Read-Host "  $pytanie [T/N]")".Trim() -match '^[tTyY]') }

# Uslugi adb ogloszone w sieci: rodzaj "pairing" (ekran z kodem) albo "connect" (debugowanie wlaczone)
function Uslugi($rodzaj) {
  @((Adb mdns services) -split "`n" | ForEach-Object {
    if ($_ -match "_adb-tls-$rodzaj\._tcp\.?\s+(\d+\.\d+\.\d+\.\d+:\d+)") { $Matches[1] }
  } | Select-Object -Unique)
}
# Polaczone zegarki; telefonow i innych urzadzen nie ruszamy. Ten sam zegarek moze byc na liscie dwa razy.
function Zegarki {
  $znane = @{}
  foreach ($w in (Adb devices) -split "`n") {
    if ($w -notmatch '^(\S+)\s+device\s*$') { continue }
    $id = $Matches[1]
    if ((Adb '-s' $id shell getprop ro.build.characteristics) -notmatch 'watch') { continue }
    $nr = (Adb '-s' $id shell getprop ro.serialno).Trim()
    if (-not $nr) { $nr = $id }
    if (-not $znane.ContainsKey($nr)) {
      $znane[$nr] = $true
      New-Object PSObject -Property @{ Id = $id; Nazwa = (Adb '-s' $id shell getprop ro.product.model).Trim() }
    }
  }
}
function Polacz($adres) { return ((Adb connect $adres) -match '(?m)^(already )?connected to') }
# Szuka sparowanego zegarka; $ip zaweza do jednego urzadzenia
function Znajdz([int]$sekundy, $ip) {
  $koniec = (Get-Date).AddSeconds($sekundy)
  do {
    foreach ($a in Uslugi 'connect') { if (-not $ip -or $a.StartsWith("${ip}:")) { [void](Polacz $a) } }
    $z = @(Zegarki)
    if ($z.Count) { return $z }
    Start-Sleep -Seconds 1
  } while ((Get-Date) -lt $koniec)
}

function Paruj {
  Krok 'Parowanie z zegarkiem'
  Info 'Na zegarku: Ustawienia > Opcje programisty > Debugowanie bezprzewodowe > Paruj nowe urządzenie.'
  Info 'Zostaw ten ekran włączony. Pokazuje kod oraz adres, np. 192.168.1.20:37123.'
  Info "Szukam zegarka w sieci (do $Czekaj s)..."
  $adres = $null
  $koniec = (Get-Date).AddSeconds($Czekaj)
  do {
    $u = @(Uslugi 'pairing')
    if ($u.Count -eq 1) { $adres = $u[0]; break }
    Start-Sleep -Seconds 1
  } while ((Get-Date) -lt $koniec)
  if ($adres) { Info "Znaleziono: $adres" }
  else {
    Uwaga 'Nie znalazłem go sam, przepisz adres z ekranu z kodem.'
    $adres = Pytaj 'Adres z portem' '^\d{1,3}(\.\d{1,3}){3}:\d{2,5}$' 'Potrzebny adres razem z portem po dwukropku, np. 192.168.1.20:37123.'
  }
  $kod = Pytaj 'Kod z zegarka (6 cyfr)' '^\d{6}$' 'Kod ma 6 cyfr.'
  $w = Adb pair $adres $kod
  if ($w -notmatch 'Successfully paired') {
    Uwaga 'Parowanie się nie udało. Sprawdź, czy:'
    Info '- kod i adres są z tego samego ekranu (po jego zamknięciu się zmieniają)'
    Info '- zegarek i komputer są w tej samej sieci Wi-Fi, a nie w sieci dla gości'
    Info '- VPN na komputerze jest wyłączony'
    return $null
  }
  Info 'Sparowano.'
  $ip = $adres.Split(':')[0]
  $z = @(Znajdz 10 $ip)
  if ($z.Count) { return $z }
  Uwaga 'Wróć na zegarku o jeden ekran, do Debugowania bezprzewodowego. Jest tam ten sam adres, ale inny port.'
  for ($i = 0; $i -lt 3; $i++) {
    $p = Pytaj "Port z głównego ekranu (cyfry po ${ip}:)" '^(\d+\.\d+\.\d+\.\d+:)?\d{2,5}$' 'Wpisz same cyfry po dwukropku.'
    if (Polacz "${ip}:$($p.Split(':')[-1])") { $z = @(Zegarki); if ($z.Count) { return $z } }
    Uwaga 'Nie udało się połączyć. Sprawdź port, bo jest inny niż przy parowaniu.'
  }
  return $null
}

function Instaluj($id) {
  Krok 'Instalowanie na zegarku'
  Info 'To może potrwać minutę lub dwie. Nie zamykaj tego okna.'
  $w = Adb '-s' $id install '-r' $script:Apk
  if ($w -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE') {
    Uwaga 'Na zegarku jest starsza wersja z innym podpisem. Trzeba ją najpierw usunąć.'
    Uwaga 'Ustawienia aplikacji przepadną, połączenie z SUPLA ustawisz od nowa.'
    if (-not (TakNie 'Usunąć starą wersję i zainstalować nową?')) { Blad 'Przerwano, na zegarku nic się nie zmieniło.' }
    [void](Adb '-s' $id uninstall $Pakiet)
    $w = Adb '-s' $id install $script:Apk
  }
  if ($w -match '(?m)^Success') { return }
  if ($w -match 'INSTALL_FAILED_VERSION_DOWNGRADE') { Blad 'Na zegarku jest już nowsza wersja, nic nie zmieniono.' }
  if ($w -match 'INSTALL_FAILED_OLDER_SDK') { Blad 'Ten zegarek ma zbyt stary system. Potrzebny jest Wear OS 3 lub nowszy.' }
  if ($w -match 'INSUFFICIENT_STORAGE') { Blad 'Na zegarku brakuje miejsca. Usuń coś i spróbuj jeszcze raz.' }
  Info $w
  Blad 'Instalacja się nie udała. Powyżej jest komunikat z zegarka, dołącz go do zgłoszenia.'
}

Write-Host ''
Write-Host 'SUPLIK - Supla na zegarku z Wear OS. Instalator' -ForegroundColor Green
Info 'Zanim zaczniesz:'
Info '1. Zegarek i komputer muszą być w tej samej sieci Wi-Fi.'
Info '2. Na zegarku: Ustawienia > Informacje o zegarku > Oprogramowanie, dotknij kilka razy wersji oprogramowania.'
Info '3. Na zegarku: Ustawienia > Opcje programisty, włącz Debugowanie ADB i Debugowanie bezprzewodowe.'
[void](Read-Host '  Gotowe? Naciśnij Enter')

Krok 'Przygotowanie'
if (-not $Adb) {
  $dom = Join-Path $env:LOCALAPPDATA 'Suplik'
  $Adb = Join-Path $dom 'platform-tools\adb.exe'
  if (-not (Test-Path $Adb)) {
    Info 'Pobieram program adb od Google (licencja: https://developer.android.com/studio/terms)...'
    try {
      [void](New-Item -ItemType Directory -Force $dom)
      $zip = Join-Path $dom 'adb.zip'
      Invoke-WebRequest -UseBasicParsing $AdresAdb -OutFile $zip -ErrorAction Stop
      Expand-Archive $zip -DestinationPath $dom -Force -ErrorAction Stop
    } catch { Info "$_"; Blad 'Nie udało się pobrać adb. Sprawdź internet i uruchom instalator jeszcze raz.' }
  }
}
if (-not (Test-Path $Adb)) { Blad 'Brak programu adb.' }
if (-not $Apk) {
  $wPaczce = Join-Path $PSScriptRoot 'Suplik.apk'
  $nowy = Join-Path ([IO.Path]::GetTempPath()) 'Suplik-najnowszy.apk'
  Info 'Pobieram najnowszą wersję aplikacji Suplik z GitHuba...'
  try {
    Invoke-WebRequest -UseBasicParsing $AdresApk -OutFile $nowy -ErrorAction Stop
    if ((Get-Item $nowy).Length -lt 500KB) { throw 'niepełny plik' }
    $Apk = $nowy
  } catch {
    if (-not (Test-Path $wPaczce)) { Info "$_"; Blad 'Nie udało się pobrać aplikacji. Sprawdź internet i uruchom instalator jeszcze raz.' }
    Uwaga 'Nie udało się pobrać, użyję wersji dołączonej do instalatora.'
    $Apk = $wPaczce
  }
}
if (-not (Test-Path $Apk)) { Blad 'Brak pliku Suplik.apk.' }
Info 'Jeśli Windows zapyta o dostęp adb do sieci, zezwól na sieci prywatne.'
[void](Adb start-server)

Info 'Szukam zegarka, który był już sparowany...'
$z = @(Znajdz 5 $null)
for ($i = 0; -not $z.Count; $i++) {
  if ($i -gt 0 -and ($i -ge 5 -or -not (TakNie 'Spróbować jeszcze raz?'))) { Blad 'Nie połączono z zegarkiem, nic nie zainstalowano.' }
  $z = @(Paruj | Where-Object { $_ })
}
$cel = $z[0]
if ($z.Count -gt 1) {
  Krok 'Znaleziono kilka zegarków'
  for ($i = 0; $i -lt $z.Count; $i++) { Info "$($i + 1). $($z[$i].Nazwa) ($($z[$i].Id))" }
  $n = [int](Pytaj 'Numer zegarka' "^[1-$([Math]::Min(9, $z.Count))]$" 'Wpisz numer z listy.')
  $cel = $z[$n - 1]
}
Info "Połączono: $($cel.Nazwa)"
Instaluj $cel.Id

Krok 'Gotowe! Suplik jest na zegarku.'
Info '1. W SUPLA Cloud na stronie Smartfony włącz dodawanie nowych smartfonów.'
Info '2. Na zegarku otwórz Suplik > Połączenie > E-mail konta. Pole Serwer zostaw puste.'
Info '3. W SUPLA Cloud przypisz zegarkowi identyfikator dostępu.'
Info '4. Wyłącz na zegarku Debugowanie bezprzewodowe, bo zużywa baterię.'
Info 'Po nową wersję uruchom ten instalator ponownie.'
Koniec 0
