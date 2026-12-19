# Zestawienie zmian UX/UI w stosunku do wersji bazowej BidRoom 1.4.0

Dokument stanowi skrótowe podsumowanie usprawnień wprowadzonych po przejęciu wersji bazowej **BidRoom 1.4.0** (materiał pomocniczy do sprawozdania). Zmiany objęły warstwę interfejsu klienta **JavaFX** (moduł `client`) oraz wygodne, automatyczne łączenie klientów w sieci lokalnej (Wi-Fi / LAN / hotspot) bez naruszania protokołu v2, schematu bazy PostgreSQL (Flyway V001–V004), logiki wielowątkowej ani obowiązkowego TLS dla profilu produkcyjnego i adresów publicznych.

---

## 1. Płynność interfejsu i eliminacja przeskakiwania układu

- **Stała wysokość nagłówka (`main.fxml`, `app.css`, `MainController.java`):** przeniesiono pasek komunikatów `#message` z górnego paska (`topbar`) do pływającego dymka statusowego u dołu ekranu (`.status-toast`) z przyciskiem zamknięcia i automatycznym wygaszaniem komunikatów informacyjnych po 6 s. Dodano opóźnienie (260 ms) dla krótkich komunikatów ładowania, dzięki czemu szybkie przejścia między widokami nie powodują migotania ani skoku zawartości w pionie.
- **Stała szerokość obszaru roboczego (`main.fxml`, `app.css`):** ustawiono stałą politykę pionowego paska przewijania (`vbarPolicy="ALWAYS"`) na głównym `ScrollPane` z subtelnym stylem dopasowanym do motywu. Wyeliminowało to przeskakiwanie szerokości widoku (±15 px) przy przełączaniu pomiędzy krótkimi a długimi zakładkami.
- **Przebudowa siatki zakładki Arena 2–4 (`ArenaView.java`, `MainController.java`):** zastąpiono `TilePane` (powodujący wielokrotne przeliczanie szerokości i zmianę liczby kolumn po wejściu) responsywnym `GridPane` (2 równe kolumny 50%/50% od 720 px, 1 kolumna na węższych ekranach) z wyrównaną wysokością kart w wierszu. Wprowadzono natychmiastowe renderowanie kafelków z pamięci podręcznej katalogu (lub szkieletów ładowania) oraz aktualizację kart w miejscu (`syncAuctions`) bez czyszczenia i ponownego budowania widoku.
- **Ograniczenie zbędnych przerysowań co 250 ms (`MainController.java`, `ArenaView.java`):** w pętli odświeżania `tick()` wprowadzono porównywanie poprzedniego stanu tekstów, klas pilności czasu i stanu przycisków przed aktualizacją kontrolek JavaFX. Liczniki czasu otrzymały krój o stałej szerokości cyfr (`.mono-timer`), eliminując drganie poziome podczas odliczania.

---

## 2. Wyświetlanie zdjęć i banera „Kolekcja PK”

- **Pełnoszerokościowy baner z płynnym przesuwaniem obrazu (`ShopLookbook.java`):** zachowano pełną szerokość grafiki w banerze hero, zastępując statyczne przycięcie kadru płynną animacją przesuwania obrazu od górnej do dolnej krawędzi (`Timeline` z `Interpolator.EASE_BOTH`) i przejściem crossfade między slajdami. Dzięki temu użytkownik widzi w dużym rozmiarze 100% zawartości każdej grafiki; przycisk `||` zatrzymuje ruch i zmianę slajdów, najechanie kursorem zapobiega zmianie slajdu, a kliknięcie otwiera pełny podgląd w oknie lightbox.
- **Powiększone zdjęcia w zakładce Arena 2–4 (`ArenaView.java`):** zmieniono układ kafli na poziomy — po lewej stronie wyświetlane jest duże, responsywne zdjęcie przedmiotu (do `196×196 px` na szerokich monitorach, z powiększeniem po kliknięciu), a po prawej panel licytacji na żywo.
- **Pamięć podręczna obrazów i inteligentne kadrowanie marginesów (`PhotoViews.java`):** dodano pamięć podręczną zdekodowanych obiektów `Image` (brak migotania *„Pobieranie zdjęcia…”* przy odświeżaniu katalogu i zmianie zakładek) oraz funkcję `detectStudioTrim`, która dla zdjęć studyjnych na jednolitym białym/przezroczystym tle usuwa wyłącznie nadmiarowe puste marginesy (z zachowaniem czystego odstępu ~3,5%, bez ucinania ani jednego piksela samego przedmiotu). Zwykłe zdjęcia pełnokadrowe pozostają bez zmian.
- **Lepsze proporcje kart katalogu i szczegółów (`MainController.java`):** podniesiono wysokość ramek zdjęć na kartach katalogu z `154 px` do responsywnych `178–224 px`, ograniczono maksymalną szerokość karty do `360 px` (zapobiegając rozciąganiu kart przy 2–3 aukcjach) oraz powiększono podgląd zdjęcia w szczegółach aukcji do `340×280 px`.

---

## 3. Wygoda użytkowania (UX) i poprawki jasnego motywu PK

- **Naprawa kontrastu w jasnym motywie PK (`app.css`):** dodano dedykowane reguły `.light-theme .sidebar .nav` (ciemny tekst na jasnym tle bocznego paska zamiast dziedziczonego białego tekstu przycisków), poprawiono wygląd zaznaczonych przełączników bocznych oraz kontrast panelu powitalnego na ekranie logowania.
- **Usprawnienia nawigacji i interakcji (`MainController.java`, `OutbidToast.java`, `WinNotifications.java`):**
  - zwiększono płynność przewijania kółkiem myszy w głównym `ScrollPane` na Windows (z pominięciem zagnieżdżonych tabel i pól tekstowych),
  - cała karta aukcji w katalogu jest klikalna (nie trzeba trafiać wyłącznie w przycisk *„Otwórz aukcję →”*),
  - dodano przycisk **`← Powrót`** w widoku szczegółów aukcji (powrót do poprzedniej zakładki, w tym do Areny) oraz skróty klawiszowe: `Esc` (powrót ze szczegółów), `Ctrl+F` (fokus wyszukiwarki), `F5` (odświeżenie widoku),
  - dodano wyszukiwanie na żywo z opóźnieniem 280 ms (debounce), lokalny cache zakładek katalogu oraz łagodne pojawianie się (`FadeTransition`) powiadomień o przebiciu i wygranej.

---

## 4. Automatyczne łączenie w sieci lokalnej (Wi-Fi / LAN / hotspot)

- **Wsparcie sieci prywatnych w profilu `local` (`LanDiscovery.java`, `ServerConfig.java`, `RpcConnection.java`):** rozszerzono dopuszczalne adresy lokalne w profilu `local` o prywatne adresy LAN (RFC 1918: `192.168.x.x`, `10.x.x.x`, `172.16–31.x.x` oraz nasłuch `0.0.0.0`), zachowując obowiązkowy TLS dla profilu `production` oraz wszystkich adresów publicznych.
- **Automatyczne wykrywanie serwera UDP (`LanDiscovery.java`, `ServerApp.java`, `scripts/launch.ps1`):** w trybie lokalnym serwer uruchamiany przez `1-Start-serwera.cmd` nasłuchuje na `0.0.0.0:5001` oraz odpowiada w wątku wirtualnym na rozgłoszenia UDP (`5002`) w sieci lokalnej. Na drugim komputerze w tej samej sieci uruchomienie `2-Start-klienta.cmd` automatycznie wykrywa serwer i łączy się bez kopiowania plików czy ręcznej konfiguracji (z opcjonalnym wpisaniem IP w konsoli, jeśli router blokuje broadcast UDP).

---

## 5. Zakres zmodyfikowanych plików

| Plik | Najważniejsze zmiany |
|---|---|
| `common/src/main/java/pl/edu/bidroom/common/LanDiscovery.java` | Automatyczne wykrywanie serwera w sieci lokalnej (UDP `5002`) i klasyfikacja adresów prywatnych LAN |
| `common/src/main/java/pl/edu/bidroom/common/RpcConnection.java` | Dopuszczony tryb lokalny w prywatnej sieci LAN przy zachowaniu obowiązkowego TLS dla adresów publicznych |
| `server/src/main/java/pl/edu/bidroom/server/ServerConfig.java` | Walidacja profilu `local` na adresach prywatnych LAN i `0.0.0.0` (bez zmian dla `production` i publicznych IP) |
| `server/src/main/java/pl/edu/bidroom/server/ServerApp.java` | Lekki responder UDP LAN (`ExecutorService`, wątek wirtualny) aktywny wyłącznie w trybie lokalnym LAN |
| `scripts/launch.ps1`, `assert-server.ps1`, `start-client.ps1` | Domyślny nasłuch LAN na serwerze, wypisywanie lokalnych IP oraz automatyczne wykrywanie serwera przez klienta |
| `client/src/main/resources/ui/main.fxml` | Pływający pasek `#messageBar` poza `topbar`, `vbarPolicy="ALWAYS"` na `#scroll` |
| `client/src/main/resources/ui/app.css` | Style jasnego motywu PK (menu boczne, przełączniki, logowanie), `.status-toast`, `.mono-timer`, styl paska przewijania i kart Areny |
| `client/src/main/java/pl/edu/bidroom/client/ui/ArenaView.java` | Siatka `GridPane`, poziome karty z dużym zdjęciem i lightboxem, aktualizacja w miejscu (`syncAuctions`), eliminacja zbędnych zmian CSS |
| `client/src/main/java/pl/edu/bidroom/client/ui/ShopLookbook.java` | Pełnoszerokościowy baner z płynnym przesuwaniem obrazu (pan), crossfade, pauzą ruchu i podglądem pełnoekranowym |
| `client/src/main/java/pl/edu/bidroom/client/ui/PhotoViews.java` | Cache zdekodowanych grafik `Image`, responsywne skalowanie, `detectStudioTrim` dla białych marginesów studyjnych |
| `client/src/main/java/pl/edu/bidroom/client/ui/MainController.java` | Cache zakładek, przycisk `← Powrót`, skróty klawiszowe, płynny scroll, live-search (280 ms), klikalne karty, proporcje zdjęć, ograniczenie przerysowań w `tick()` |
| `client/src/main/java/pl/edu/bidroom/client/ui/OutbidToast.java` | Płynne pojawianie się powiadomień (fade-in) |
| `client/src/main/java/pl/edu/bidroom/client/ui/WinNotifications.java` | Płynne pojawianie się powiadomień o wygranej (fade-in) |
| `client/src/test/java/pl/edu/bidroom/client/GuiSmoke.java` | Rozszerzenie testu GUI o zrzut `02c-arena.png` oraz asercję zerowego przesunięcia pionowego i poziomego przy wejściu do Areny |
| `common/.../LanDiscoveryTest.java`, `server/.../ServerConfigTest.java` | Testy jednostkowe wykrywania UDP LAN oraz egzekwowania TLS dla profilu produkcyjnego i adresów publicznych |

---

## 6. Weryfikacja

- **Budowanie i testy jednostkowe:** `scripts/build-project.ps1` (`./mvnw.cmd -B -ntp clean package`) — `BUILD SUCCESS` dla wszystkich 5 modułów (`bidroom`, `common`, `server`, `client`, `loadtest`), wszystkie testy jednostkowe zaliczone.
- **Testy GUI i layoutu:** `scripts/test-gui.ps1 -LayoutScales` — wynik `GUI_SMOKE_PASSED` dla wszystkich trzech skal DPI (`100%`, `125%`, `150%`), w tym pozytywna weryfikacja braku przesunięcia układu przy wejściu do zakładki **Arena (2–4)** oraz przegląd wygenerowanych zrzutów ekranu.
