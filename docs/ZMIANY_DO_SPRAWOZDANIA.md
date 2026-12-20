# Zestawienie zmian UX/UI w stosunku do wersji bazowej BidRoom 1.4.0

Dokument stanowi skrótowe podsumowanie usprawnień wprowadzonych po przejęciu wersji bazowej **BidRoom 1.4.0** (materiał pomocniczy do sprawozdania). Zmiany objęły warstwę interfejsu klienta **JavaFX** (w tym natywny ciemny/jasny pasek tytułu okna Windows), wygodne automatyczne łączenie w sieci lokalnej (Wi-Fi / LAN / hotspot) oraz trwały czat na żywo — ogólny, prywatny 1-na-1 z wyborem użytkowników oraz aukcyjny — z obsługą emotek (migracje Flyway `V005`–`V006`), bez naruszania logiki wielowątkowej licytacji ani obowiązkowego TLS dla profilu produkcyjnego i adresów publicznych.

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
  - dodano wyszukiwanie na żywo z opóźnieniem 280 ms (debounce), lokalny cache zakładek katalogu oraz łagodne pojawianie się (`FadeTransition`) powiadomień o przebiciu i wygranej,
  - dodano krótką, klikalną „na wylot” (`mouseTransparent`) animację celebracji wygranej aukcji (`WinCelebrationOverlay.java` na `Canvas` + `AnimationTimer`): dwa boczne działka kolorowego konfetti i wstążek z efektem 3D obrotu oraz górny rozbłysk złotych gwiazdek, uruchamiane jednorazowo dla każdej wygranej aukcji i znikające płynnie po ok. 3 sekundach.

---

## 4. Automatyczne łączenie w sieci lokalnej (Wi-Fi / LAN / hotspot)

- **Wsparcie sieci prywatnych w profilu `local` (`LanDiscovery.java`, `ServerConfig.java`, `RpcConnection.java`):** rozszerzono dopuszczalne adresy lokalne w profilu `local` o prywatne adresy LAN (RFC 1918: `192.168.x.x`, `10.x.x.x`, `172.16–31.x.x` oraz nasłuch `0.0.0.0`), zachowując obowiązkowy TLS dla profilu `production` oraz wszystkich adresów publicznych.
- **Automatyczne wykrywanie serwera UDP (`LanDiscovery.java`, `ServerApp.java`, `scripts/launch.ps1`):** w trybie lokalnym serwer uruchamiany przez `1-Start-serwera.cmd` nasłuchuje na `0.0.0.0:5001` oraz odpowiada w wątku wirtualnym na rozgłoszenia UDP (`5002`) w sieci lokalnej. Na drugim komputerze w tej samej sieci uruchomienie `2-Start-klienta.cmd` automatycznie wykrywa serwer i łączy się bez kopiowania plików czy ręcznej konfiguracji (z opcjonalnym wpisaniem IP w konsoli, jeśli router blokuje broadcast UDP).

---

## 5. Ciemny pasek tytułu okna Windows (DWM) oraz czat na żywo z emotkami

- **Natywny ciemny/jasny pasek tytułu okna (`WindowTitleBar.java`, `pom.xml`, `client/pom.xml`, `MainController.java`):** dodano integrację z natywnym Windows Desktop Window Manager (`dwmapi.dll` przez `JNA 5.15.0`, atrybuty `DWMWA_USE_IMMERSIVE_DARK_MODE`, `DWMWA_CAPTION_COLOR`, `DWMWA_TEXT_COLOR`). Pasek tytułu głównego okna i wszystkich okien dialogowych automatycznie dopasowuje się do aktywnego motywu (ciemny `#20212B` w trybie ciemnym, jasny `#FFFFFF` w motywie Jasny PK), zachowując natywne ramki Windows i przyciski sterowania oknem.
- **Trwały czat ogólny, prywatny (1-na-1) i czat na żywo w każdej aukcji (`V005__chat_messages.sql`, `V006__direct_chat.sql`, `Models.java`, `ChatService.java`, `Dispatcher.java`, `ServerApp.java`):**
  - dodano migracje Flyway `V005__chat_messages.sql` oraz `V006__direct_chat.sql` tworzące tabelę `chat_message` z rozróżnieniem trzech zakresów: czat ogólny (`auction_id IS NULL AND recipient_id IS NULL`), prywatna rozmowa 1-na-1 (`recipient_id IS NOT NULL`) oraz czat aukcji (`auction_id REFERENCES auction(id) ON DELETE CASCADE`), wraz z indeksami i ograniczeniem 1–500 znaków,
  - dodano komendy protokołu `LIST_CHAT_PEERS`, `SEND_CHAT`, `GET_CHAT` oraz zdarzenie push `CHAT_MESSAGE` dostarczane w czasie rzeczywistym (globalnie do zalogowanych, prywatnie wyłącznie do nadawcy i odbiorcy lub do obserwatorów danej aukcji), z listą aktywnych użytkowników (wraz ze statusem online) i ochroną przed spamem (20 wiadomości / 15 s).
- **Interfejs czatu po prawej stronie okna, wybór użytkowników i selektor emotek (`RightChatDock.java`, `ChatRoomView.java`, `ChatPanel.java`, `ClientGateway.java`, `main.fxml`, `app.css`, `MainController.java`):**
  - dodano przypięty **panel czatu po prawej stronie okna** (`RightChatDock`, zwijany/rozwijany przyciskiem **Czat** w górnym pasku, responsywnie ukrywany na wąskich ekranach): w katalogu i Arenie wyświetla **Czat ogólny**, a po wejściu do aukcji automatycznie przełącza się na **Czat tej aukcji** (z zakładkami `Aukcja #N` / `Ogólny` i skrótem `Osoby ↗` do rozmów prywatnych),
  - dodano pełną zakładkę **Czat** z dwukolumnowym układem: po lewej panel **Rozmówcy** z wyszukiwarką użytkowników, zielonymi wskaźnikami statusu online, przypiętym **Czatem ogólnym** oraz licznikami nieprzeczytanych wiadomości (także na przyciskach `Czat (N)`), a po prawej okno rozmowy prywatnej 1-na-1 lub ogólnej,
  - dodano rozwijany panel **32 emotek** (`😊`) wstawianych w miejsce kursora w polu tekstowym, pełną obsługę Unicode/UTF-8 (`Segoe UI Emoji`), kolorowe awatary, dymki wiadomości własnych/innych, znacznik `ADMIN` oraz style dopasowane do obu motywów (ciemnego i Jasnego PK).
- **Ciągła Historia ofert i skalowany Przebieg ceny (`OfferHistory.java`, `BidChart.java`):** usunięto podział historii ofert na osobne strony („karty” po 20 ofert) — tabela pobiera przyrostowo wszystkie oferty aukcji na jedną rosnącą, przewijaną listę (do 10 widocznych wierszy bez przełączania stron), a wykres `BidChart` otrzymuje kompletny zbiór ofert i płynnie zwęża/skaluje oś liczbową X (`#1..#N`, automatyczne odstępy etykiet i wyłączanie znaczników kółek powyżej 28 ofert dla pełnej czytelności).
- **Osobna zakładka moderacyjna `Logi czatu` z banowaniem nadawców (`ChatService.java`, `Dispatcher.java`, `ServerApp.java`, `ClientGateway.java`, `AdminChatLogsView.java`, `CsvExporter.java`):** dodano w panelu administracyjnym osobną listę wszystkich wiadomości czatu (ogólnych, prywatnych i aukcyjnych) odświeżaną na żywo (`ADMIN_GET_CHAT_LOGS` + push `ADMIN_CHAT_LOG_UPDATED`), z wyszukiwaniem treści, filtrowaniem po zakresie/użytkowniku/aukcji, kolorowymi odznakami statusu konta (`Aktywne`/`Zablokowane`), eksportem `.csv`/`.txt` oraz bezpośrednim przyciskiem **Zablokuj / Odblokuj nadawcę** natychmiast wylogowującym zbanowane konto.
- **Jednolite hasło administratora w trybie lokalnym (`scripts/start-db.ps1`, `scripts/launch.ps1`, `AuthService.java`, `ServerApp.java`):** w profilu `local` zamiast losowego 44-znakowego hasła innego na każdym komputerze ustawiono jedno stałe, spójne hasło (`administrator` / `BidRoomAdmin2026!`) automatycznie synchronizowane przy starcie serwera (z zachowaniem losowych sekretów bazy/HMAC i pełnego bezpieczeństwa profilu `production`).
- **Konsola logów administratora na żywo z eksportem (`LogService.java`, `Dispatcher.java`, `ServerApp.java`, `ClientSessionHandler.java`, `AdminLogsView.java`, `CsvExporter.java`):**
  - wzbogacono zdarzenia serwera o pełny kontekst: nazwę i `@login` użytkownika, rolę, adres IP (`LOGIN`, `LOGIN_FAILED` z poziomem `WARN`, `LOGOUT`, `REGISTER`, `SESSION_RESUME`, `CLIENT_CONNECTED`/`DISCONNECTED`, `BID_PLACED`, `AUCTION_PUBLISHED`, `AUCTION_CANCELLED`, akcje administracyjne) oraz złączenie z tabelami `app_user` i `auction` w `ADMIN_GET_LOGS`,
  - dodano zdarzenie push `ADMIN_LOG_UPDATED` wysyłane w czasie rzeczywistym wyłącznie do zalogowanych administratorów oraz wyciszono zbędny szum powtarzalnych logów klienckich (`SUBSCRIBE_AUCTION`, `ADMIN_GET_LOGS`),
  - przebudowano zakładkę **Logi klienta i serwera** na czytelny panel `AdminLogsView` z trybem **`● Na żywo`** (automatyczne odświeżanie w miejscu bez migotania), kolumną **Użytkownik**, kolorowymi odznakami `SERWER`/`KLIENT` oraz `INFO`/`WARN`/`ERROR`, polskimi nazwami zdarzeń, wyszukiwarką pełnotekstową, panelem szczegółów wybranego wpisu z przyciskiem **Kopiuj wpis** oraz eksportem do **`.csv`** (Excel UTF-8 BOM) i **`.txt`** (do 5000 wpisów).
- **Czysty restart i wygodne zamykanie serwera przez okno CMD (`ServerMain.java`, `1-Start-serwera.cmd`, `scripts/launch.ps1`, `scripts/start-server.ps1`, `scripts/stop-server.ps1`, `scripts/start-client.ps1`):** każde uruchomienie serwera najpierw bezpiecznie zatrzymuje ewentualny poprzedni proces serwera BidRoom i sprząta tymczasowe kopie JAR (podobnie `2-Start-klienta.cmd` zamyka poprzednie okno tej samej sesji). Skrypt `1-Start-serwera.cmd` działa w trybie interaktywnym powiązanym z oknem CMD (`-Dbidroom.parentPid` monitorowanym przez `ProcessHandle` w `ServerMain`), dzięki czemu serwer można zatrzymać natychmiast przez zamknięcie okna (`[X]`) lub naciśnięcie `Q` / `Ctrl+C` (w ciągu 300 ms następuje kontrolowane `ServerApp.close()` i zwolnienie portów).

---

## 6. Audyt cyberbezpieczeństwa i utwardzenie aplikacji (Security Hardening)

Przeprowadzono pełny przegląd bezpieczeństwa kodu (`common`, `server`, `client`, migracje SQL, skrypty PowerShell i konfiguracja `deploy/`) z natychmiastowym załataniem wykrytych luk (przy zachowaniu stałego hasła administratora w profilu `local` na potrzeby prezentacji):

- **Usunięcie krytycznej luki DoS przez bajt NUL (`\u0000`) (`Dispatcher.java`, `ClientSessionHandler.java`):** dodano rekursywne odrzucanie bajtu NUL w całym drzewie JSON każdego przychodzącego żądania (zanim trafi do usług i PostgreSQL) oraz rozróżnienie w `ClientSessionHandler` błędów danych PostgreSQL (`SQLState 22xxx`) od realnych awarii połączenia/bazy, co uniemożliwia awaryjne zatrzymanie serwera pojedynczą ramką.
- **Ochrona przed CSV Formula Injection (CWE-1236) i fałszowaniem logów (`CsvExporter.java`, `AuthService.java`, `AuctionService.java`, `ChatService.java`, `ReportService.java`):** neutralizacja komórek zaczynających się od `=`, `+`, `-`, `@`, `\t`, `\r` apostrofem przed eksportem do Excela, blokada znaków sterujących ASCII (w tym ANSI `ESC` i `\r`/`\n` w polach jednoliniowych) oraz znaków Unicode Bidi override (`U+202A–202E`, `U+2066–2069`) w danych wejściowych, logach i raportach `.txt`.
- **Walidacja argumentów w launcherach PowerShell i hardening bazy (`scripts/launch.ps1`, `scripts/start-client.ps1`, `scripts/assert-server.ps1`, `scripts/start-db.ps1`):** ścisła walidacja adresu hosta (`^[A-Za-z0-9.\-:\[\]]{1,253}$`) i zakresu portu (`1..65535`) eliminująca możliwość wstrzyknięcia dodatkowych flag JVM, ograniczenie uprawnień roli `bidroom` (`NOSUPERUSER NOCREATEDB NOCREATEROLE`) i bezpieczne escapowanie hasła przy tworzeniu roli oraz ograniczenie ACL tymczasowego pliku hasła `initdb`.
- **Ograniczenia zasobów, rate-limiting i ochrona przed DoS (`Dispatcher.java`, `AuthService.java`, `PhotoService.java`, `LogService.java`, `ChatService.java`, `ServerApp.java`):**
  - objęto `SESSION_RESUME` limitem `RateLimiter` oraz rejestrowaniem nieudanych prób (`SESSION_RESUME_FAILED`) i czyszczeniem poprzednich subskrypcji przy zmianie sesji na tym samym gnieździe,
  - wprowadzono limit sesji na użytkownika (16, z wypieraniem najstarszej własnej sesji), limit współbieżnych uploadów zdjęć na użytkownika (2) oraz natychmiastowe zwalnianie slotów i buforów po `PHOTO_FINISH` (z zachowaniem idempotentnego replay), limity wymiarów zdjęć (`8192×8192`) i bezpieczną obsługę uszkodzonych obrazów,
  - dodano rate-limiting paczek `LOG_BATCH` (150 wpisów/min/użytkownik) i walidację `eventType`, limit połączeń TCP na adres IP dla klientów nielokalnych (`max(6, maxClients/2)`), limit odpowiedzi UDP LAN Discovery (30/s) oraz okresowe czyszczenie map okien rate-limitingu.
- **Kryptografia, ścieżki, zapytania SQL i konteneryzacja (`RpcConnection.java`, `CommandService.java`, `PhotoTransfer.java`, `ClientGateway.java`, `ReportService.java`, `AuctionRepository.java`, `deploy/*`):**
  - wymuszono po stronie klienta wyłącznie `TLSv1.3` / `TLSv1.2`,
  - zastosowano stałoczasowe porównywanie (`MessageDigest.isEqual`) dla skrótów HMAC i SHA-256,
  - dodano eskejpowanie znaków wieloznacznych SQL `LIKE` (`%`, `_`, `\`) w wyszukiwarce aukcji i użytkowników, ukryto konto systemowe `demo_seller` przed czatem prywatnym, dodano kontrolę ścieżek raportów (`safeFile`) i limity rozmiaru pobieranych raportów po stronie klienta (`4 MB` podgląd / `16 MB` zapis),
  - utwardzono kontener produkcyjny w `deploy/compose.production.yaml` (`cap_drop: [ALL]`, `no-new-privileges:true`) oraz walidację domeny (`..`) w skryptach `deploy/`.
- **Czyszczenie martwego kodu i eliminacja ostrzeżeń kompilatora (`common`, `server`, `client`, `app.css`):** usunięto wszystkie nieużywane konstruktory i przeciążenia po poprzednich iteracjach (`Dispatcher`, `AuthService.bootstrap`, `LogService.query`, `Models.User`, `OfferHistory`, `ShopLookbook`, `WinNotifications`), martwe metody (`ArenaView.renderAuctions`, `ChatPanel.peerId`, `SoundEffects.isEnabled`, `ServerApp.auth`, `DurableLog.dropped`), pozostałość obsługi `asOf` w `AdminTable`, nieużywane importy, zbędny/zduplikowany CSS (`.warning`, duplikat `.auction-card:hover`) oraz przestarzałe wywołania Jackson `JsonNode.fields()` (zastąpione przez `properties()` — zero ostrzeżeń `javac`).

---

## 7. Zakres zmodyfikowanych plików

| Plik | Najważniejsze zmiany |
|---|---|
| `pom.xml`, `client/pom.xml` | Zależność `net.java.dev.jna:jna:5.15.0` dla natywnego paska tytułu okna Windows |
| `common/src/main/java/pl/edu/bidroom/common/Models.java` | Rekordy domenowe `ChatMessage` i `ChatPeer` (czat ogólny, prywatny i aukcyjny) |
| `common/src/main/java/pl/edu/bidroom/common/LanDiscovery.java` | Automatyczne wykrywanie serwera w sieci lokalnej (UDP `5002`) i klasyfikacja adresów prywatnych LAN |
| `common/src/main/java/pl/edu/bidroom/common/RpcConnection.java` | Dopuszczony tryb lokalny w prywatnej sieci LAN przy zachowaniu obowiązkowego TLS dla adresów publicznych |
| `server/src/main/resources/db/migration/V005__chat_messages.sql`, `V006__direct_chat.sql` | Migracje Flyway tworzące tabelę `chat_message` i obsługę prywatnych rozmów 1-na-1 (`recipient_id`) z indeksami |
| `server/src/main/java/pl/edu/bidroom/server/service/ChatService.java` | Zapis historii czatu w PostgreSQL, lista użytkowników online (`peers`), walidacja, rate-limiting oraz uprawnienia |
| `server/src/main/java/pl/edu/bidroom/server/transport/Dispatcher.java` | Obsługa operacji `LIST_CHAT_PEERS`, `SEND_CHAT`, `GET_CHAT` oraz flag czatu w `HELLO` |
| `server/src/main/java/pl/edu/bidroom/server/ServerConfig.java` | Walidacja profilu `local` na adresach prywatnych LAN i `0.0.0.0` (bez zmian dla `production` i publicznych IP) |
| `server/src/main/java/pl/edu/bidroom/server/ServerApp.java` | Responder UDP LAN (`ExecutorService`, wątek wirtualny), statusy online użytkowników oraz prywatne/globalne/aukcyjne rozgłaszanie `CHAT_MESSAGE` |
| `common/src/main/java/pl/edu/bidroom/common/DurableLog.java` | Metoda `appendEntry` zwracająca identyfikator zdarzenia na potrzeby powiązania logu serwera z ID użytkownika |
| `server/src/main/java/pl/edu/bidroom/server/service/LogService.java` | Wzbogacone logi serwera (poziom, `userId`, `auctionId`), `LEFT JOIN app_user/auction`, wyszukiwanie pełnotekstowe i callback powiadamiający administratorów |
| `server/src/main/java/pl/edu/bidroom/server/transport/ClientSessionHandler.java` | Zapamiętywanie roli `admin`, loginu i nazwy sesji na potrzeby logów rozłączeń i powiadomień `ADMIN_LOG_UPDATED` |
| `client/src/main/java/pl/edu/bidroom/client/ui/AdminChatLogsView.java` | Osobna zakładka moderacyjna **Logi czatu** na żywo z filtrami, bezpośrednim banowaniem/odblokowywaniem nadawcy oraz eksportem `.csv`/`.txt` |
| `client/src/main/java/pl/edu/bidroom/client/ui/OfferHistory.java`, `BidChart.java` | Ciągła rosnąca lista wszystkich ofert bez dzielenia na strony oraz płynnie zwężający/skalujący się wykres cen dla wszystkich ofert `#1..#N` |
| `server/src/main/java/pl/edu/bidroom/server/service/AuthService.java`, `scripts/start-db.ps1` | Jednolite hasło konta administratora w trybie lokalnym (`administrator` / `BidRoomAdmin2026!`) z automatyczną synchronizacją |
| `client/src/main/java/pl/edu/bidroom/client/ui/AdminLogsView.java` | Konsola logów na żywo (`● Na żywo`), kolorowe odznaki, polskie nazwy zdarzeń, kolumna Użytkownik, podgląd szczegółów i eksport `.csv`/`.txt` |
| `client/src/main/java/pl/edu/bidroom/client/ui/CsvExporter.java` | Eksport logów diagnostycznych do `.csv` (UTF-8 BOM) i czytelnego raportu `.txt` |
| `server/src/main/java/pl/edu/bidroom/server/ServerMain.java` | Opcjonalne powiązanie cyklu życia serwera z procesem okna konsoli (`-Dbidroom.parentPid`, `ProcessHandle`) do czystego zamykania po zamknięciu okna CMD |
| `1-Start-serwera.cmd`, `scripts/launch.ps1`, `start-server.ps1`, `stop-server.ps1`, `assert-server.ps1`, `start-client.ps1` | Zawsze czyste zamykanie starego serwera przed startem, tryb konsoli z zamykaniem przez `[X]` / `Q` / `Ctrl+C`, nasłuch LAN i auto-wykrywanie klienta |
| `client/src/main/java/pl/edu/bidroom/client/ClientGateway.java` | Kolejka zdarzeń `CHAT_MESSAGE`, metody `loadChatPeers`, `sendChat`, `loadChat`, `pollChatMessages` |
| `client/src/main/java/pl/edu/bidroom/client/ui/WindowTitleBar.java` | Natywne ciemne/jasne stylowanie paska tytułu Windows przez DWM API (okno główne i dialogi) |
| `client/src/main/java/pl/edu/bidroom/client/ui/RightChatDock.java` | Przypięty panel czatu na żywo po prawej stronie okna (ogólny i automatyczny czat aktywnej aukcji, przycisk `Osoby ↗` i zwijanie) |
| `client/src/main/java/pl/edu/bidroom/client/ui/ChatRoomView.java` | Dwukolumnowy widok zakładki Czat: wybór konkretnego użytkownika (wyszukiwarka, status online, liczniki nieprzeczytanych) + rozmowa prywatna 1-na-1 |
| `client/src/main/java/pl/edu/bidroom/client/ui/ChatPanel.java` | Komponent czatu na żywo (tryb pełny i kompaktowy: ogólny, prywatny 1-na-1, aukcyjny) z dymkami, awatarami i paletą 32 emotek |
| `client/src/main/resources/ui/main.fxml` | Pływający pasek `#messageBar` poza `topbar`, `vbarPolicy="ALWAYS"`, zakładka `#chatNav`, przełącznik `#chatDockToggle` i prawy panel `#rightChatHost` |
| `client/src/main/resources/ui/app.css` | Style jasnego motywu PK, `.status-toast`, `.mono-timer`, styl paska przewijania, kart Areny oraz panelu czatu i palety emotek |
| `client/src/main/java/pl/edu/bidroom/client/ui/ArenaView.java` | Siatka `GridPane`, poziome karty z dużym zdjęciem i lightboxem, aktualizacja w miejscu (`syncAuctions`), eliminacja zbędnych zmian CSS |
| `client/src/main/java/pl/edu/bidroom/client/ui/ShopLookbook.java` | Pełnoszerokościowy baner z płynnym przesuwaniem obrazu (pan), crossfade, pauzą ruchu i podglądem pełnoekranowym |
| `client/src/main/java/pl/edu/bidroom/client/ui/PhotoViews.java` | Cache zdekodowanych grafik `Image`, responsywne skalowanie, `detectStudioTrim` dla białych marginesów studyjnych |
| `client/src/main/java/pl/edu/bidroom/client/ui/MainController.java` | Zakładka Czat z licznikiem nieprzeczytanych, czat na żywo w szczegółach aukcji, synchronizacja ciemnego paska DWM, cache zakładek, przycisk `← Powrót`, skróty klawiszowe, live-search i płynny scroll |
| `client/src/main/java/pl/edu/bidroom/client/ui/OutbidToast.java` | Płynne pojawianie się powiadomień (fade-in) |
| `client/src/main/java/pl/edu/bidroom/client/ui/WinCelebrationOverlay.java` | Przezroczysta nakładka `Canvas` z krótką (~3 s) animacją konfetti, wstążek i złotych gwiazdek po wygraniu aukcji |
| `client/src/main/java/pl/edu/bidroom/client/ui/WinNotifications.java` | Płynne pojawianie się powiadomień o wygranej (fade-in) oraz wyzwalanie celebracji konfetti |
| `server/src/test/java/pl/edu/bidroom/server/ServerIT.java` | Test integracyjny czatu ogólnego, czatu aukcji, broadcastu na żywo, UTF-8/emotek oraz blokady dostępu do szkiców |
| `client/src/test/java/pl/edu/bidroom/client/GuiSmoke.java` | Testy GUI zrzutów `02c-arena.png` (asercja zerowego skoku układu), `02d-czat.png` (wysyłanie wiadomości z emotką) oraz obecności czatu w szczegółach aukcji |
| `common/.../LanDiscoveryTest.java`, `server/.../ServerConfigTest.java` | Testy jednostkowe wykrywania UDP LAN oraz egzekwowania TLS dla profilu produkcyjnego i adresów publicznych |

---

## 8. Weryfikacja

- **Budowanie i testy jednostkowe:** `scripts/build-project.ps1` (`./mvnw.cmd -B -ntp clean package`) — `BUILD SUCCESS` dla wszystkich 5 modułów (`bidroom`, `common`, `server`, `client`, `loadtest`), wszystkie testy jednostkowe zaliczone (19 testów, w tym neutralizacja CSV Formula Injection i znaków sterujących).
- **Testy integracyjne PostgreSQL i TLS:** `scripts/test.ps1 -Integration` — `BUILD SUCCESS`, 34 testy integracyjne (`ServerIT` + `TlsIT`, w tym migracje `V005`–`V006`, lista rozmówców online, czat ogólny/prywatny/aukcyjny z emotkami, wzbogacone logi administratora z powiadomieniami na żywo oraz kompleksowy test utwardzenia bezpieczeństwa: blokada DoS bajtem NUL, znaków sterujących, wildcardów `LIKE`, limitu uploadu zdjęć, ukrycia `demo_seller`, limitu `LOG_BATCH` i `SESSION_RESUME`) zakończone bez błędów.
- **Testy GUI i layoutu:** `scripts/test-gui.ps1 -LayoutScales` — wynik `GUI_SMOKE_PASSED` dla wszystkich trzech skal DPI (`100%`, `125%`, `150%`), w tym pozytywna weryfikacja braku przesunięcia układu przy wejściu do zakładki **Arena (2–4)**, wyboru użytkownika z listy rozmów, wysłania wiadomości prywatnej z emotką oraz przegląd zrzutów ekranu.
