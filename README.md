# Vulkanizer — projekat za učenje

Aplikacija za vođenje poslova vulkanizerske radnje. Projekat koristi Java 21, Spring Boot, Spring MVC, Thymeleaf, Spring Security, Jdbi, PostgreSQL i Flyway. Kod je namenjen analizi: SQL upiti su grupisani po oblastima u `repository` podpaketima, a poslovne operacije su u transakcijama.

## Pokretanje

### Lokalno uz PostgreSQL

Ako već imaš JDK 21, Maven i PostgreSQL, aplikaciju možeš pokrenuti direktno. Potrebna je baza u kojoj korisnik aplikacije može da kreira tabele i PostgreSQL ekstenziju `btree_gist`. Iz direktorijuma projekta pokreni sledeće komande. Prilagodi adresu baze i korisničko ime svojoj instalaciji.

```sh
export DB_URL='jdbc:postgresql://localhost:5432/vulkanizer'
export DB_USER='vulkanizer'
read -rs 'DB_PASSWORD?Lozinka korisnika baze: '
export DB_PASSWORD
read -rs 'APP_ADMIN_PASSWORD?Početna lozinka vlasnika (najmanje 12 znakova): '
export APP_ADMIN_PASSWORD
mvn spring-boot:run
```

Komande za skriveni unos lozinki koriste zsh. Flyway pri prvom pokretanju kreira šemu iz objedinjene početne migracije. Ona je namenjena praznoj bazi i nije kompatibilna sa istorijom ranijih migracija; za ovu verziju koristi novu praznu bazu. Prijava je na `http://localhost:8080`, korisničkim imenom `admin`.

### Uz Docker Compose

Za ovu varijantu potrebni su aktivan Docker Engine, Docker Compose i pristup internetu pri prvom preuzimanju zavisnosti i slika.

Iz direktorijuma projekta:

```sh
cp .env.example .env
```

Izmeni `APP_ADMIN_PASSWORD` u `.env` i postavi lozinku od najmanje 12 znakova. Zatim:

```sh
docker compose up --build
```

Otvori `http://localhost:8080`. Korisničko ime je `admin`, a lozinka je ona koju si postavio u `.env`. Početni korisnik se pravi samo kada u bazi nema korisnika; naknadna promena `.env` ne menja postojeću lozinku. Podaci se čuvaju u Docker volumenu. `docker compose down` zaustavlja servise; dodavanje `-v` briše bazu.

Za lokalni razvoj možeš pokrenuti samo bazu komandom `docker compose up -d db`, podesiti `APP_ADMIN_PASSWORD` kao promenljivu okruženja, pa pokrenuti `mvn spring-boot:run` koristeći JDK 21. Konfiguracija podrazumeva PostgreSQL na portu 5434. `APP_DEMO=true` uključuje početne primere kupaca i vozila; primer konfiguracije za Compose ga uključuje, dok je bez njega podrazumevana vrednost `false`.

Komanda `mvn test` pokreće jedinične i integracione testove. Integraciona klasa `WorkshopIntegrationTest` koristi Testcontainers i PostgreSQL 17; kada Docker nije dostupan, njeni testovi se preskaču. Obuhvata, između ostalog, zajednički rollback više repozitorijuma, konkurentne rezervacije, zauzeće resursa, naplatu, skladišna kretanja i kontrolu pristupa.

## Ostali dokumenti

U `docs/` su radna specifikacija, raniji predlog izmena i nastavni referentni materijali. Oni služe kao kontekst i plan, a za stvarno ponašanje merodavni su kod i migracije.

## Čitanje koda

1. Kontroleri su uz poslovne oblasti i primaju HTTP zahteve. Paket `dashboard` okuplja podatke za početnu stranicu radionice, a `printing` priprema naloge, obračune i potvrde o kretanju za štampu. Na primer, `orders.web.OrderPageController` prikazuje naloge, a `orders.web.OrderActionController` obrađuje promene sa obrasca.
2. `orders/OrderService`, `scheduling/ScheduleService`, `storage/StorageService` i `billing/BillingService` sprovode poslovna pravila. Metode označene sa `@JdbiTransaction` određuju granice poslovnih operacija; `config/JdbiTransactionConfig` ih povezuje sa Jdbi transakcijama preko Spring proxy-ja. `shared/transaction/Transactions` vezuje repozitorijume pozvane u istoj operaciji za zajednički Jdbi handle. Izuzetak koji izađe iz operacije poništava transakciju. `orders/OrderQueryService` za prikaz naloga koristi read-only transakciju sa izolacijom `REPEATABLE_READ`.
3. Repozitorijumi grupišu SQL po poslovnom domenu. SQL Object interfejsi koriste `@SqlQuery`, `@SqlUpdate` i imenovane parametre; `OrderRepository` čuva upite za izmene naloga, a `OrderViewRepository` čita podatke za prikaz. `config/DatabaseConfig` registruje SQL Object dodatak, mapper za redove predstavljene kao `Map<String, Object>` i repozitorijume. Izvoz koristi Jdbi handle i obrađuje rezultate red po red.
4. Kada zapis može da ne postoji, repozitorijum može da vrati `Optional`, a servis odlučuje da li da baci `BusinessException` ili `RecordNotFoundException`. Kod izmena servis po potrebi proverava broj pogođenih redova. `error/GlobalExceptionHandler` bira HTTP status i priprema model stranice sa greškom.
5. `src/main/resources/db/migration` sadrži verzionisanu šemu i ograničenja. Thymeleaf prikazi su u `templates`, a CSS i JavaScript u `static`.

Pogledaj zašto je rezervacija termina zaštićena i proverom u servisu i ograničenjem u bazi; kako se `request_key` koristi za ponovljeni zahtev; i zašto se kod korekcije obračuna čuva prethodna verzija.

## Stanje provere

Rezultati pokretanja nalaze se u `target/surefire-reports/`. Poslednje prijavljeno potpuno pokretanje prošlo je sa 88 testova, bez grešaka i preskočenih testova, a Maven build je uspešno završen. Za ponovnu proveru pokreni `mvn clean test` uz dostupan Docker i proveri da izveštaj za `WorkshopIntegrationTest` prikazuje `Skipped: 0`.

## Tok rada u većoj radionici

Pri dolasku bez termina prijem bira **Servis vozila** ili **Samo hotel za gume**.
Kod servisa prijem unosi dogovorene usluge, bira majstora i koristi **Predaj majstoru**.
Tek tada posao ulazi u majstorov red. Kod skladišne posete prijem bira kupca, evidentira
kretanje i zaključuje posetu bez majstora i radnog mesta. Za sezonsku zamenu koristi se
servisni nalog sa skladišnim kretanjem. Cena čuvanja preuzima se iz cenovnika pri unosu
prijema ili produženja i zajedno sa radom ulazi u obračun istog naloga. Nalog iz termina nasleđuje
planiranog majstora; za dolazak bez termina prijem ga bira na nalogu. Dok posao čeka ili je
pauziran, prijem može da promeni dodelu. Majstor vidi svoje poslove na početnoj strani i može
da pokrene i menja samo nalog koji mu je dodeljen. Vlasnik i prijem mogu da pomognu u radu.

Majstor označava odobrene stavke kao izvršene i predlaže dodatne radove. Prijem beleži odluku
kupca i uklanja neizvršene stavke po potrebi. Po završetku rada prijem vodi obračun, naplatu i
predaju; popust, korekcija i predaja sa finansijskom obavezom zahtevaju vlasnika. Prijem
evidentira ugovorene cene čuvanja, dok dodeljeni majstor može da evidentira premeštanje i
izdavanje kompleta.

Prazan nalog se ne može označiti kao spreman: potrebna je usluga, skladišno kretanje ili komplet
planiran za izdavanje. Završetak ne znači nužno naplaćenu posetu: predaja sa dugom je poseban
izuzetak koji odobrava vlasnik. Dokument za štampu je interni obračun, a ne fiskalni račun.
Rezervacije drugih termina štite resurse samo u vremenu trajanja termina; stvarno zauzeće mesta
i majstora proverava se zasebno.

## Portal kupaca

Prijem ili vlasnik na kartici kupca može da postavi korisničko ime i početnu lozinku za portal. Kupac se prijavljuje preko postojeće stranice za prijavu korisničkim imenom u obliku `kupac:ime`. Pristup se može isključiti sa iste kartice, čime se prekidaju i postojeće sesije kupca.

Kupac bira uslugu, količinu i početni datum sedmodnevnog pregleda. Portal nudi slobodna vremena iz rasporeda i pri potvrdi ponovo proverava raspoloživost. Rezervacija se odmah vidi u rasporedu radionice i u delu **Moji termini**, gde kupac može da otkaže svoj budući termin zakazan preko portala. Raniji zahtevi ostaju dostupni prijemu za obradu i kupcu za pregled. Kupac može da povuče raniji zahtev dok čeka obradu i da odobri ili odbije dodatni rad na svojoj poseti.

Prijem ili vlasnik postavlja i menja početnu lozinku naloga; kupac trenutno nema samostalnu registraciju ni oporavak lozinke. Sezonski poziv može da se odloži do dogovorenog datuma ili obustavi za konkretan period čuvanja. Upravljanje lokacijama dostupno je vlasniku u podešavanjima. Lokacija se može deaktivirati kada je prazna, a kapacitet ne može biti manji od trenutne zauzetosti.

Pre puštanja nove verzije na stvarnu bazu prvo napravi proverenu rezervnu kopiju. Zatim primeni Flyway migracije na kopiji baze, pokreni `mvn test` uz dostupan Docker i proveri da `WorkshopIntegrationTest` ima `Skipped: 0`. Pregledaj rezultate `scripts/check_data_integrity.sql` pre uvođenja novih ograničenja ili poslovnih pravila na postojeće podatke. Probni rad portala počni sa nekoliko internih kupaca; proveri izdavanje naloga, opoziv sesije, izbor slobodnog termina, istovremene rezervacije, otkazivanje i odobravanje dodatne usluge.
