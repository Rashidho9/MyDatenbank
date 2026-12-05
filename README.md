# My Datenbank

![Java 21](https://img.shields.io/badge/Java-21-orange?logo=openjdk)
![Swing](https://img.shields.io/badge/GUI-Swing-blue)
![Eclipse](https://img.shields.io/badge/IDE-Eclipse-2C2255?logo=eclipseide)
![Lernprojekt IAL/FIAE](https://img.shields.io/badge/Lernprojekt-IAL%2FFIAE-green)

Ein kleines Datenbank-Programm in **Java 21** mit **Swing**.
Du arbeitest mit Maus und Tastatur, **ohne SQL-Befehle**.

Das ist ein Lernprojekt aus der IAL-Umschulung zum Fachinformatiker Anwendungsentwicklung (FIAE), Modul Datenbanken.

Neu hier? Lies zuerst das kurze **[Handbuch](#handbuch)** weiter unten.

## Screenshots

![Daten-Ansicht mit Filter](docs/screenshot.png)

![ER-Diagramm](docs/er-diagramm.png)

Die Bilder legst du selbst ab: `docs/screenshot.png` (Reiter Daten mit Filter) und `docs/er-diagramm.png` (Reiter ER-Diagramm).

## Funktionen

- **Datenbanken** anlegen, öffnen und löschen
- **Tabellen** anlegen, umbenennen und löschen
- **Spalten** hinzufügen, umbenennen und löschen
- Datentypen: `INT`, `DECIMAL` / `DECIMAL(p,s)`, `TEXT` (intern; mit Länge als `VARCHAR(n)` angezeigt), `DATE`, `TIME`, `DATETIME`, `BOOLEAN`
- Eigenschaften: Primärschlüssel (PK), Pflichtfeld (NOT NULL), AUTO_INCREMENT (nur bei einer INT-Spalte, die Primärschlüssel ist), **DEFAULT** (Standardwert für neue Zeilen)
- **JOIN:** Zwei Tabellen über einen vorhandenen Fremdschlüssel zusammen anzeigen (INNER JOIN, LEFT JOIN oder RIGHT JOIN), nur zum Lesen, mit SQL-Anzeige
- **Daten** anzeigen, Zeilen hinzufügen, Zellen direkt ändern, Zeilen löschen
- **Abfragen:** Filter mit Spalte, Operator und Wert (mehrere Bedingungen mit UND), typgerechtes Sortieren, optionale Spaltenauswahl (SELECT), Anzeige des gleichwertigen SQL-Befehls
- **UNIQUE:** Eine Spalte kann eindeutig sein. Leere Werte dürfen mehrfach vorkommen (wie NULL in SQL). Ein Primärschlüssel ist immer eindeutig.
- **Referentielle Integrität:** Ein Fremdschlüssel-Wert muss in der Zieltabelle existieren. Löschen oder Ändern eines noch benutzten Wertes wird verhindert (ON DELETE / ON UPDATE RESTRICT).
- **CSV-Import** in eine bestehende Tabelle oder als neue Tabelle (Trennzeichen `;` oder `,`, UTF-8)
- In der CSV-Kopfzeile kannst du Markierungen setzen: `[PK]` und `[FK:tabelle.spalte]`
- **CSV-Export** mit Semikolon, UTF-8 und denselben Markierungen in der Kopfzeile
- **Fremdschlüssel** festlegen und entfernen
- **Kardinalitäten:** 1:1 und 1:n. Eine n:m-Beziehung entsteht über eine Zwischentabelle mit zwei Fremdschlüsseln (zum Beispiel `buchung`)
- **ER-Diagramm:** Tabellenkästen, Linien mit 1 und n, Kästen mit der Maus verschieben, Export als PNG
- **ER-Editor (Forward Engineering):** Das Diagramm mit Maus und Tastatur zeichnen, und die echten Tabellen entstehen dabei. Eine **Werkzeugleiste** über dem Diagramm hat die Knöpfe *Neue Tabelle*, *Spalten*, *Beziehung*, *Umbenennen*, *Löschen*, *Rückgängig* und *Hilfe*. Eine **Hinweiszeile** unter dem Diagramm sagt immer, was du gerade tun kannst. Für Geübte gibt es weiter Rechtsklick-Menü, Doppelklick (Spalten), **Shift + Ziehen** (Beziehung), **Entf** (löschen) und **F2** (umbenennen). Die neue FK-Spalte bekommt genau den Typ des Eltern-PK
- **Rückgängig für den Aufbau:** Im Reiter **ER-Diagramm** nimmt **Strg+Z** (oder der Knopf *Rückgängig*, oder *Bearbeiten > Aufbau rückgängig*) die letzte Änderung an Tabellen, Spalten und Beziehungen zurück, bis zu 20 Schritte. Technik: Vor jeder Änderung merkt sich das Programm einen **Schnappschuss** (englisch *snapshot*) aller Dateien der Datenbank. Vor dem Löschen einer Tabelle oder Spalte wird zusätzlich eine **Sicherung** im Ordner `MyDatenbank-Daten\.sicherungen` angelegt (die letzten 10 pro Datenbank)
- **Alle Spalten-Einstellungen an einem Ort:** Im Fenster *Spalten bearbeiten* stehen Name, Typ, Länge, PK, UNIQUE, **NOT NULL** und **DEFAULT** in einem Formular
- **Erklärungen beim Darüberfahren (Tooltips):** PK, FK, UQ/UNIQUE, NOT NULL, DEFAULT, 1:n, 1:1 und alle Datentypen werden in einem einfachen Satz erklärt, auch direkt über den Spalten im ER-Diagramm
- **Verständliche Fehlermeldungen:** Wenn etwas nicht geht (zum Beispiel Typ ändern bei vorhandenen Daten, Löschen gesperrt durch RESTRICT, Fremdschlüssel auf einen zusammengesetzten PK), steht in der Meldung auch **„Was du tun kannst: …“**
- **Einführung beim ersten Start:** fünf kurze Seiten (Tabelle anlegen, Tabellen verbinden, Daten eingeben, Rückgängig). Mit *Nicht mehr anzeigen* abschaltbar, jederzeit wieder über *Hilfe > Einführung anzeigen*
- **Beispieldatenbank mit einem Klick:** *Datenbank > Beispieldatenbank anlegen...* erzeugt `Kursbeispiel` mit `kurs`, `person`, `termin` und `buchung` (je 10 erfundene Zeilen, PKs als `VARCHAR(10)`, `buchung` mit zusammengesetztem PK). Eine vorhandene Datenbank wird nie überschrieben (dann heißt die neue `Kursbeispiel_2` usw.)
- **SQL-Export:** Die ganze Datenbank als `.sql`-Datei für MySQL speichern (`CREATE TABLE` mit PK, NOT NULL, UNIQUE, DEFAULT, AUTO_INCREMENT und FOREIGN KEY, danach `INSERT`). Die Elterntabellen kommen zuerst (Menü Datei > Datenbank als SQL exportieren...)
- **Rückgängig (Undo) für Daten:** Im Reiter **Daten** nimmt Strg+Z oder Menü Bearbeiten > Rückgängig die letzten Datenänderungen zurück (Zelle ändern, Zeile hinzufügen, Zeilen löschen, CSV-Import), bis zu 20 Schritte
- **Prüfung beim Öffnen:** Beim Öffnen einer Datenbank werden alle Daten geprüft (Typ, NOT NULL, Primärschlüssel, UNIQUE, Fremdschlüssel). Probleme werden in einer Liste angezeigt; es wird nichts automatisch gelöscht
- **Sicheres Umbenennen:** Eine Tabelle wird erst unter dem neuen Namen gespeichert, dann werden die alten Dateien gelöscht. Die Position im ER-Diagramm bleibt erhalten
- Beim **ersten Start** legt das Programm die Datenbank **Beispiel** an (Tabellen `person`, `termin`, `buchung` mit PKs, FKs, Linien im ER-Diagramm und `buchung.status DEFAULT 'offen'` für neu angelegte Beispieldatenbanken)

### Datentypen

| Typ in My Datenbank | Beispielwerte | Java-Typ (intern) | Hinweis |
|---|---|---|---|
| `INT` | `42`, `-3` | `long` | ganze Zahl |
| `DECIMAL` | `12,5` oder `12.5` | `BigDecimal` | ohne Stellenbegrenzung (wie bisher) |
| `DECIMAL(p,s)` | `19.99` bei `DECIMAL(8,2)` | `BigDecimal` | `p` = Stellen insgesamt, `s` = Nachkommastellen. Die Angabe schreibst du ins Längen-Feld, z. B. `8,2`. Alte `DECIMAL`-Spalten ohne p,s funktionieren weiter. |
| `TEXT` | `Hallo` | `String` | Mit Länge (z. B. 50) erscheint der Typ im ER-Diagramm und in der Spaltenüberschrift als `VARCHAR(50)`. Ohne Länge bleibt `TEXT`. |
| `DATE` | `2026-12-31` | `LocalDate` | Format `yyyy-MM-dd` |
| `TIME` | `14:30` oder `14:30:00` | `LocalTime` | Wird als `HH:mm:ss` gespeichert |
| `DATETIME` | `2026-12-04 08:00` oder `2026-12-04 08:00:00` | `LocalDateTime` | Sekunden dürfen fehlen; auch `T` statt Leerzeichen ist erlaubt. Gespeichert als `yyyy-MM-dd HH:mm:ss` |
| `BOOLEAN` | `true` / `false`, auch `ja` / `nein`, `1` / `0` | `boolean` (als Text) | |

## Voraussetzungen

- **JDK 21** (das Eclipse-Projekt ist auf JavaSE-21 eingestellt)
- **Eclipse** (zum Öffnen und Starten)
- Es gibt **kein** `module-info.java` und keine zusätzlichen Bibliotheken. Es reicht das JDK.
- Für die Tests im Ordner `test/` wird **JUnit 5** gebraucht. Eclipse bringt JUnit 5 mit (in `.classpath` eingetragen). Tests starten: Rechtsklick auf den Ordner `test` > Run As > JUnit Test (59 Tests). Die Testklassen werden in den Ordner `bin-test/` kompiliert (nicht im Git).

## Installation und Start

1. Das Repository auf deinen Computer klonen (oder als ZIP herunterladen und entpacken).
2. Eclipse starten.
3. **File > Import...**
4. **General > Existing Projects into Workspace** wählen, dann **Next**.
5. Bei **Select root directory** den Projektordner `MyDatenbank` auswählen.
6. Das Projekt **MyDatenbank** ist angehakt, dann **Finish**.
7. Im Package Explorer öffnen: `src > mydatenbank > Main.java`
8. Rechtsklick auf **Main.java > Run As > Java Application**.

Falls Eclipse eine andere Java-Version meldet: Rechtsklick auf das Projekt > **Properties > Java Build Path > Libraries** und eine JRE 21 einstellen.

Beim ersten Start erscheint links die Datenbank **Beispiel**. Rechts öffnet sich der Reiter **ER-Diagramm** mit den Beziehungen. Davor zeigt das Programm eine kurze **Einführung** (abschaltbar).

## Bedienung

Die Menüleiste hat sechs Menüs: **Datei**, **Bearbeiten**, **Datenbank**, **Tabelle**, **Abfrage** und **Hilfe**.

| Menü | Einträge |
|---|---|
| Datei | CSV in diese Tabelle importieren... (Strg+I), CSV als neue Tabelle importieren..., Tabelle als CSV exportieren... (Strg+E), Datenbank als SQL exportieren..., ER-Diagramm als PNG speichern..., Beenden (Strg+Q) |
| Bearbeiten | Rückgängig (Strg+Z; im Reiter Daten für Daten, im Reiter ER-Diagramm für den Aufbau), Aufbau rückgängig (Tabellen, Spalten, Beziehungen) |
| Datenbank | Neue Datenbank... (Strg+N), Datenbank öffnen... (Strg+O), Datenbank löschen..., Beispieldatenbank anlegen..., ER-Diagramm anzeigen |
| Tabelle | Neue Tabelle... (Strg+T), Tabelle umbenennen... (F2), Tabelle löschen..., Spalte hinzufügen..., Spalte umbenennen..., Spalte löschen..., Fremdschlüssel festlegen..., Fremdschlüssel entfernen..., Eindeutig (UNIQUE) festlegen..., Standardwert (DEFAULT) festlegen..., Zeile hinzufügen... (Strg+R), Ausgewählte Zeilen löschen (Strg+D) |
| Abfrage | JOIN anzeigen... |
| Hilfe | Einführung anzeigen, Hilfe zum ER-Editor (F1), Über My Datenbank |

Weitere Hinweise:

- Links siehst du den Baum mit Datenbanken und Tabellen. Rechts gibt es die Reiter **Daten** und **ER-Diagramm**.
- Im Reiter **Daten** kannst du Zellen mit Doppelklick ändern.
- **Filter (WHERE):** Klick auf **Bedingung hinzufügen**, wähle Spalte, Operator (=, !=, <, <=, >, >=, enthält, beginnt mit, IST LEER, IST NICHT LEER) und Wert. Mehrere Bedingungen gelten gleichzeitig (UND). Dann **Filter anwenden**. **Filter zurücksetzen** zeigt wieder alle Zeilen.
- **Sortieren (ORDER BY):** Klick auf eine Spaltenüberschrift oder wähle „Sortieren nach“ und klick auf **Sortieren**. Zahlen, Datum, Uhrzeit und Datum+Uhrzeit werden typgerecht sortiert.
- **Spalten wählen...** blendet Spalten ein oder aus (wie SELECT). Unten in der grauen Zeile steht der gleichwertige SQL-Befehl, zum Beispiel `SELECT * FROM buchung WHERE status = 'bestätigt' ORDER BY buchungstag DESC;`. Die Anzeige „x von y Zeilen sichtbar“ zeigt, wie viele Zeilen der Filter übrig lässt.
- **Eindeutig (UNIQUE) festlegen...** steht im Menü **Tabelle**. Einfacher geht es im ER-Diagramm: Doppelklick auf den Kasten, dort stehen UNIQUE, NOT NULL und DEFAULT im selben Formular wie Name und Typ.
- **Standardwert (DEFAULT) festlegen...** steht im Menü **Tabelle**. Beim Anlegen einer Tabelle oder einer Spalte gibt es dazu ein Feld. Der Wert wird nur bei einer **neuen Zeile** eingesetzt, wenn das Feld leer bleibt. Eine vorhandene Datenbank (zum Beispiel ein schon gespeichertes **Beispiel**) bekommt den Standardwert nicht automatisch; du kannst ihn nachträglich setzen oder das Beispiel neu erzeugen (Marker-Datei und Ordner `Beispiel` löschen, dann neu starten).
- Im Längen-Feld trägst du bei `TEXT` die Zeichenanzahl ein (z. B. `50`) und bei `DECIMAL` wahlweise `p,s` (z. B. `8,2` für Geldbeträge). Leer bei `DECIMAL` bedeutet: ohne Stellenbegrenzung.
- **JOIN anzeigen...** steht im Menü **Abfrage** und als Knopf im Reiter **Daten**. Du wählst eine Tabelle mit Fremdschlüssel (in **Beispiel** z. B. `buchung`), die Verbindung (z. B. `buchung.person → person.person_id`) und die Art des JOINs:
  - **INNER JOIN** zeigt nur die Zeilen, die in **beiden** Tabellen einen Partner haben.
  - **LEFT JOIN** zeigt **alle** Zeilen der linken Tabelle (die Tabelle mit dem Fremdschlüssel, z. B. `buchung`). Fehlt ein Partner, bleiben die Spalten der rechten Tabelle leer.
  - **RIGHT JOIN** zeigt **alle** Zeilen der rechten Tabelle (die Zieltabelle, z. B. `person`). Fehlt ein Partner, bleiben die Spalten der linken Tabelle leer.
  Die Spalten heißen `tabelle.spalte`. Die Ansicht ist nur zum Lesen. Filter (WHERE) und Sortieren über die Spaltenköpfe funktionieren wie im Reiter Daten.
- Einen Fremdschlüssel setzt du so: Tabelle auswählen, dann **Tabelle > Fremdschlüssel festlegen...**. Die Zielspalte muss der (einzige) Primärschlüssel der Zieltabelle sein. Beide Spalten brauchen denselben Typ.
- Das ER-Diagramm öffnest du über **Datenbank > ER-Diagramm anzeigen** oder über den Reiter **ER-Diagramm**. Als Bild speicherst du es mit **Datei > ER-Diagramm als PNG speichern...**.

## Handbuch

Dieses kleine Handbuch ist für normale Nutzer. Du brauchst kein SQL.

### 1. Erste Schritte

1. Starte das Programm (in Eclipse: Rechtsklick auf `Main.java` > *Run As* > *Java Application*).
2. Beim ersten Start erscheint eine kurze **Einführung**. Lies sie mit *Weiter >*. Mit dem Haken *Nicht mehr anzeigen* kommt sie nicht wieder. Du findest sie jederzeit unter **Hilfe > Einführung anzeigen**.
3. Das Fenster hat links den **Baum** (Datenbanken und Tabellen) und rechts zwei **Reiter**:
   - **Daten**: die Zeilen einer Tabelle
   - **ER-Diagramm**: der Aufbau mit Kästen und Linien
4. Fährst du mit der Maus über einen Knopf, über PK/FK im Diagramm oder über ein Feld im Formular, erscheint eine kurze **Erklärung**.

### 2. Datenbank anlegen oder öffnen

- **Neu:** *Datenbank > Neue Datenbank...* (Strg+N), Namen eingeben, zum Beispiel `schule`.
- **Öffnen:** links im Baum auf den Namen klicken oder *Datenbank > Datenbank öffnen...* (Strg+O).
- Namen: Buchstaben ohne Umlaute, Ziffern und `_`, nicht mit einer Ziffer am Anfang.

### 3. Beispieldatenbank zum Ausprobieren

*Datenbank > Beispieldatenbank anlegen...* erzeugt die Datenbank `Kursbeispiel`:

| Tabelle | Spalten | Hinweis |
|---|---|---|
| `kurs` | `kurs_id` (PK), `titel`, `dauer_ue` | Eltern-Tabelle |
| `person` | `person_id` (PK), `name`, `kontakt` | Eltern-Tabelle |
| `termin` | `termin_id` (PK), `kurs_id` (FK → kurs), `tag`, `beginn` | Kind von kurs |
| `buchung` | `person_id` + `termin_id` (zusammen PK, beide FK) | Kind von person und termin |

Jede Tabelle hat 10 erfundene Zeilen. Deine anderen Datenbanken bleiben unverändert.

### 4. Tabelle anlegen

1. Öffne den Reiter **ER-Diagramm**.
2. Klicke oben auf **Neue Tabelle** (oder Rechtsklick auf die freie Fläche > *Neue Tabelle hier...*).
3. Gib den **Namen** ein (zum Beispiel `kurs`) und den **Primärschlüssel (PK)** (zum Beispiel `kurs_id`, Typ TEXT, Länge 10). Der PK macht jede Zeile eindeutig.
4. Danach öffnet sich das Fenster **Spalten bearbeiten**.

### 5. Spalten bearbeiten

Tabelle anklicken, dann Knopf **Spalten** (oder Doppelklick auf den Kasten, oder Enter). In einem Formular stellst du alles ein:

| Feld | Bedeutung |
|---|---|
| Name | Name der Spalte, zum Beispiel `titel` |
| Typ | INT (ganze Zahl), DECIMAL (Zahl mit Komma), TEXT, DATE, TIME, DATETIME, BOOLEAN |
| Länge | bei TEXT die größte Zeichenzahl (VARCHAR(n)), bei DECIMAL zum Beispiel `8,2` |
| PK | Primärschlüssel: macht jede Zeile eindeutig |
| UNIQUE | jeder Wert darf nur einmal vorkommen |
| NOT NULL | Pflichtfeld: darf nicht leer bleiben |
| DEFAULT | Standardwert für neue Zeilen; bei einer neuen Spalte auch für vorhandene Zeilen |

### 6. Tabellen verbinden (Beziehung)

Eine Beziehung verbindet eine **Kind-Tabelle** (bekommt den Fremdschlüssel, FK) mit einer **Eltern-Tabelle** (ihr PK ist das Ziel). Beispiel: Ein Kurs hat viele Termine. `termin` ist das Kind, `kurs` die Eltern.

1. Klicke oben auf **Beziehung**.
2. Klicke auf die **Kind-Tabelle** (`termin`).
3. Klicke auf die **Eltern-Tabelle** (`kurs`).
4. Im Fenster eine vorhandene Spalte wählen oder einen neuen Namen tippen (zum Beispiel `kurs_id`) und **1:n** oder **1:1** wählen. Eine neue Spalte bekommt automatisch den richtigen Typ.

Für Geübte: Shift gedrückt halten und vom Kind zu den Eltern ziehen. Die Zeile unter dem Diagramm sagt dir bei jedem Schritt, was als Nächstes kommt. Esc bricht ab.

### 7. Daten eingeben

1. Klicke links im Baum auf eine Tabelle. Der Reiter **Daten** öffnet sich.
2. **Zeile hinzufügen** (Strg+R) legt eine neue Zeile an.
3. Doppelklick auf eine Zelle ändert einen Wert.
4. Trag zuerst die Eltern ein (`kurs`), dann die Kinder (`termin`). Ein FK-Wert muss in der Eltern-Tabelle schon vorhanden sein.

### 8. Rückgängig

| Wo | Was Strg+Z zurücknimmt |
|---|---|
| Reiter **Daten** | die letzte Datenänderung (Zelle, Zeile, CSV-Import), bis zu 20 Schritte |
| Reiter **ER-Diagramm** | die letzte Änderung am Aufbau (Tabelle, Spalte, Beziehung), bis zu 20 Schritte |

Den Aufbau kannst du auch mit dem Knopf **Rückgängig** im ER-Diagramm oder mit *Bearbeiten > Aufbau rückgängig* zurücknehmen. Vor dem Löschen einer Tabelle oder Spalte legt das Programm außerdem eine Sicherung im Ordner `MyDatenbank-Daten\.sicherungen` an.

### 9. Häufige Fehlermeldungen und was du tun kannst

Jede dieser Meldungen enthält im Programm den Teil **„Was du tun kannst: …“**.

| Meldung (gekürzt) | Was du tun kannst |
|---|---|
| Tabelle kann nicht gelöscht/umbenannt werden (RESTRICT) | Erst die Beziehung entfernen: Rechtsklick auf die Kind-Tabelle > *Beziehung entfernen...*, dann löschen oder umbenennen. |
| Typ und Primärschlüssel kann man nur ändern, solange die Tabelle leer ist | Neue Spalte mit dem richtigen Typ anlegen, Werte im Reiter Daten übertragen, alte Spalte löschen. |
| NOT NULL geht hier noch nicht: ein Feld ist leer | Erst alle leeren Felder der Spalte im Reiter Daten ausfüllen, dann den Haken setzen. |
| Neues Pflichtfeld wäre in den vorhandenen Zeilen leer | Einen Standardwert (DEFAULT) eintragen oder den Haken bei NOT NULL weglassen. |
| Die Typen passen nicht (FK) | Einen neuen Spaltennamen tippen; dann bekommt die Spalte automatisch den richtigen Typ. |
| Zusammengesetzter Primärschlüssel / kein Primärschlüssel | Richtung prüfen (immer vom Kind zu den Eltern) oder der Eltern-Tabelle genau einen PK geben. |
| Der Fremdschlüssel kann nicht gesetzt werden: Werte gibt es nicht | Erst die passenden Zeilen in der Eltern-Tabelle anlegen. |

### 10. Tastenkürzel

| Taste | Wirkung |
|---|---|
| Strg+N | Neue Datenbank |
| Strg+O | Datenbank öffnen |
| Strg+T | Neue Tabelle (Menü) |
| Strg+R | Zeile hinzufügen |
| Strg+D | Ausgewählte Zeilen löschen |
| Strg+Z | Rückgängig (Reiter Daten: Daten, Reiter ER-Diagramm: Aufbau) |
| Strg+I / Strg+E | CSV importieren / exportieren |
| Strg+Q | Beenden |
| F1 | Hilfe zum ER-Editor |
| Enter (im ER-Diagramm) | Spalten der ausgewählten Tabelle |
| F2 (im ER-Diagramm) | Tabelle umbenennen |
| Entf (im ER-Diagramm) | Tabelle löschen |
| Esc (im ER-Diagramm) | Beziehung abbrechen, Auswahl aufheben |
| Shift + Ziehen (im ER-Diagramm) | Beziehung vom Kind zu den Eltern |

## CSV-Format

Die erste Zeile ist die Kopfzeile mit den Spaltennamen. Werte dürfen in Anführungszeichen stehen. Das Trennzeichen `;` oder `,` wird erkannt.

Beim Import **als neue Tabelle** bedeuten die Markierungen:

- `person_id[PK]` – diese Spalte wird Primärschlüssel und Pflichtfeld
- `person[FK:person.person_id]` – Fremdschlüssel auf `person.person_id`, Kardinalität 1:n
- `person[FK:person.person_id:1:1]` – dasselbe mit Kardinalität 1:1

Die Wörter `PK` und `FK` darfst du groß oder klein schreiben. Leerzeichen in den Klammern sind erlaubt.

Beim Import **in eine bestehende Tabelle** werden die Markierungen ignoriert. Es zählen nur die Spaltennamen (Groß- und Kleinschreibung ist egal).

Importiere zuerst die Elterntabellen und danach die Kind-Tabelle. Beispiel:

```text
person_id[PK];vorname;nachname;email
"P-101";"Rashid";"Hosseini";"rashid.hosseini@example.de"
```

```text
buchung_id[PK];person[FK:person.person_id];termin[FK:termin.termin_id];buchungstag;status
"B-501";"P-101";"T-301";"2026-11-20";"offen"
```

## Wo die Daten gespeichert werden

Alles liegt im Ordner `MyDatenbank-Daten` in deinem Benutzerordner (`user.home`). Unter Windows ist das typischerweise:

`C:\Users\<Benutzername>\MyDatenbank-Daten`

- Eine **Datenbank** ist ein Unterordner.
- Eine **Tabelle** besteht aus zwei Dateien: `tabelle.schema.csv` (die Spalten) und `tabelle.data.csv` (die Daten).
- Das Schema hat diese Felder, getrennt durch Semikolon:
  `Name;Typ;Länge;PK;NOT NULL;AUTO_INCREMENT;FK-Tabelle;FK-Spalte;Kardinalität;UNIQUE;DEFAULT`
  Das Feld **Länge** ist bei `TEXT` die Zeichenanzahl. Bei `DECIMAL(p,s)` steht dort `p,s` (zum Beispiel `8,2`). Werte mit Semikolon im Standardwert werden wie in CSV in Anführungszeichen geschrieben.
  Ältere Dateien mit 6, 8, 9 oder 10 Feldern werden weiterhin geladen. Fehlt das 10. Feld (UNIQUE), gilt `false`. Fehlt das 11. Feld (DEFAULT), gibt es keinen Standardwert.
- Das ER-Layout liegt in `er-layout.csv` (Position der Tabellenkästen).
- Sicherungen vor dem Löschen einer Tabelle oder Spalte liegen in `MyDatenbank-Daten\.sicherungen\<Datenbank>\<Datum-Uhrzeit>\` (Kopie der CSV-Dateien, die letzten 10 pro Datenbank). Zum Wiederherstellen von Hand: Programm schließen und die Dateien in den Ordner der Datenbank kopieren.
- `einstellungen.properties` merkt sich, ob die Einführung beim Start erscheinen soll.
- Die Datei `beispiel-bereits-angelegt.txt` merkt sich, dass die Beispiel-Datenbank schon einmal angelegt wurde. Wenn du **Beispiel** löschst, kommt sie nicht von allein zurück. Möchtest du sie noch einmal erzeugen, lösche zuerst diese Marker-Datei und starte das Programm neu.

Das Programm prüft Typen, Pflichtfelder, eindeutige Primärschlüssel und Fremdschlüssel. Eine Zeile, die noch von einer anderen Tabelle benutzt wird, kann nicht gelöscht werden. Es gibt kein automatisches Mitlöschen (kein Cascade).

Namen von Datenbanken, Tabellen und Spalten: Buchstaben (ohne Umlaute), Ziffern und Unterstrich. Der Name darf nicht mit einer Ziffer beginnen.

## Wie die Software funktioniert

Beim Start passiert Folgendes:

1. `mydatenbank.Main` startet die Oberfläche (Swing) und öffnet `MainFrame`.
2. `Storage` legt bei Bedarf den Datenordner `MyDatenbank-Daten` an.
3. `BeispielDaten` prüft, ob die Beispiel-Datenbank schon existiert oder schon einmal angelegt wurde. Wenn nicht, legt sie **Beispiel** mit Tabellen, Daten, Fremdschlüsseln und ER-Layout an.
4. `MainFrame` zeigt den Baum, die Daten und das ER-Diagramm. Änderungen werden automatisch gespeichert.

### Pakete und Klassen

| Paket | Klassen | Aufgabe |
|---|---|---|
| `mydatenbank` | `Main` | Startklasse |
| `mydatenbank.model` | `Database`, `Table`, `Column`, `ColumnType`, `Kardinalitaet`, `Relation`, `DatenPruefung`, `UndoSpeicher` | Daten, Regeln, Beziehungen, Prüfung beim Öffnen, Rückgängig |
| `mydatenbank.storage` | `Storage`, `BeispielDaten`, `SqlExporter`, `Einstellungen` | Speichern, Laden, Schnappschüsse und Sicherungen, Beispiel-Datenbanken, SQL-Export, Einstellungen |
| `mydatenbank.csv` | `CsvUtil`, `CsvImporter` | CSV lesen und schreiben, Import mit Kopf-Markierungen |
| `mydatenbank.editor` | `ErEditorService`, `SchemaUndo` | Logik des ER-Editors ohne Fenster: Tabelle, Spalte (mit NOT NULL und DEFAULT), Beziehung anlegen und prüfen; Rückgängig für den Aufbau mit Schnappschüssen (mit JUnit getestet) |
| `mydatenbank.ui` | `MainFrame`, `DataPanel`, `TableDialog`, `JoinDialog`, `ErPanel`, `ErEditorSteuerung`, `SpaltenEditorDialog`, `SpaltenFormular`, `EinfuehrungDialog`, `Hilfetexte` | Fenster, Tabellenansicht, Dialoge, JOIN-Ansicht, ER-Diagramm, Werkzeugleiste, Hinweiszeile, Maus und Tasten im ER-Editor, Einführung, Tooltip-Texte |

```mermaid
flowchart TB
  Main["mydatenbank.Main"] --> UI["ui: MainFrame, DataPanel, TableDialog, JoinDialog, ErPanel"]
  UI --> Model["model: Database, Table, Column, Relation"]
  UI --> Stor["storage: Storage, BeispielDaten"]
  UI --> Csv["csv: CsvUtil, CsvImporter"]
  Stor --> Model
  Csv --> Model
```

## Projektstruktur

```text
MyDatenbank/
├── README.md
├── .gitignore
├── .project
├── .classpath
├── docs/
│   ├── screenshot.png          # Bild für die README (Daten-Ansicht)
│   └── er-diagramm.png         # Bild für die README (ER-Diagramm)
├── .settings/
│   ├── org.eclipse.core.resources.prefs
│   └── org.eclipse.jdt.core.prefs
└── src/
    └── mydatenbank/
        ├── Main.java
        ├── model/
        │   ├── Column.java
        │   ├── ColumnType.java
        │   ├── Database.java
        │   ├── DatenPruefung.java
        │   ├── Kardinalitaet.java
        │   ├── Relation.java
        │   ├── Table.java
        │   └── UndoSpeicher.java
        ├── storage/
        │   ├── Storage.java
        │   ├── BeispielDaten.java
        │   ├── Einstellungen.java
        │   └── SqlExporter.java
        ├── csv/
        │   ├── CsvUtil.java
        │   └── CsvImporter.java
        ├── editor/
        │   ├── ErEditorService.java
        │   └── SchemaUndo.java
        └── ui/
            ├── MainFrame.java
            ├── DataPanel.java
            ├── TableDialog.java
            ├── JoinDialog.java
            ├── ErPanel.java
            ├── ErEditorSteuerung.java
            ├── SpaltenEditorDialog.java
            ├── SpaltenFormular.java
            ├── EinfuehrungDialog.java
            └── Hilfetexte.java
test/                               # JUnit-5-Tests (eigener Quellordner)
└── mydatenbank/
    ├── model/
    │   ├── TableTest.java
    │   ├── DatenPruefungTest.java
    │   └── UndoSpeicherTest.java
    ├── editor/
    │   ├── ErEditorServiceTest.java
    │   └── SchemaUndoTest.java
    ├── storage/
    │   ├── StorageTest.java
    │   ├── SqlExporterTest.java
    │   ├── BeispielDatenTest.java
    │   └── EinstellungenTest.java
    └── ui/
        └── HilfetexteTest.java
```

Eclipse legt beim Bauen den Ordner `bin/` an. Dort liegen die übersetzten `.class`-Dateien. Dieser Ordner gehört nicht zum Quelltext (siehe `.gitignore`).

Der Ordner `docs/` mit den beiden Bildern ist für die README vorgesehen. Die Dateien legst du selbst dort ab.

## My Datenbank vs. SQL

My Datenbank führt **kein SQL** aus. Hinter den Mausklicks stehen Java-Methoden. Im Reiter **Daten** zeigt das Programm den gleichwertigen SQL-Befehl nur zum Lernen an.

| Aktion in My Datenbank | Gleichwertiger SQL-Befehl |
|---|---|
| Datenbank > Neue Datenbank... | `CREATE DATABASE` |
| Datenbank > Datenbank löschen... | `DROP DATABASE` |
| Tabelle > Neue Tabelle... | `CREATE TABLE` |
| Tabelle > Tabelle umbenennen... | `ALTER TABLE ... RENAME TO` / `RENAME TABLE` |
| Tabelle > Tabelle löschen... | `DROP TABLE` |
| Tabelle > Spalte hinzufügen... | `ALTER TABLE ... ADD` |
| Tabelle > Spalte umbenennen... | `ALTER TABLE ... RENAME COLUMN` |
| Tabelle > Spalte löschen... | `ALTER TABLE ... DROP COLUMN` |
| Tabelle > Zeile hinzufügen... | `INSERT INTO` |
| Zelle im Reiter Daten ändern | `UPDATE ... SET ... WHERE` |
| Tabelle > Ausgewählte Zeilen löschen | `DELETE FROM ... WHERE` |
| Filter anwenden | `WHERE` (mehrere Bedingungen mit `AND`) |
| Sortieren (Spaltenkopf oder Knopf Sortieren) | `ORDER BY ... ASC` / `DESC` |
| Spalten wählen... | `SELECT spalte1, spalte2` |
| Primärschlüssel | `PRIMARY KEY` |
| Pflichtfeld (NOT NULL) | `NOT NULL` |
| AUTO_INCREMENT | `AUTO_INCREMENT` |
| Tabelle > Eindeutig (UNIQUE) festlegen... | `UNIQUE` |
| Tabelle > Standardwert (DEFAULT) festlegen... | `DEFAULT` (gilt beim `INSERT`, nicht beim `UPDATE`) |
| Abfrage > JOIN anzeigen... (INNER oder LEFT) | `SELECT ... FROM a INNER JOIN b ON a.fk = b.pk` / `LEFT JOIN` |
| Abfrage > JOIN anzeigen... (RIGHT JOIN) | `SELECT ... FROM a RIGHT JOIN b ON a.fk = b.pk` |
| Spaltentyp TIME / DATETIME | `TIME` / `DATETIME` |
| Länge `8,2` bei DECIMAL | `DECIMAL(8,2)` |
| Tabelle > Fremdschlüssel festlegen... | `FOREIGN KEY ... REFERENCES ... ON DELETE RESTRICT ON UPDATE RESTRICT` |
| Datei > CSV in diese Tabelle importieren... / CSV als neue Tabelle importieren... | `LOAD DATA INFILE` |
| Datei > Tabelle als CSV exportieren... | `SELECT ... INTO OUTFILE` |

## Roadmap

Bereits eingebaut:

- [x] Filter und Sortieren (WHERE, ORDER BY, optionales SELECT)
- [x] UNIQUE
- [x] FK-Prüfung mit ON DELETE / ON UPDATE RESTRICT
- [x] ER-Diagramm (inkl. PNG-Export)
- [x] CSV-Import und CSV-Export
- [x] Beispiel-Datenbank beim ersten Start
- [x] TIME und DATETIME
- [x] DECIMAL(p,s) mit festgelegten Stellen
- [x] DEFAULT-Werte
- [x] JOIN-Ansicht (INNER JOIN, LEFT JOIN und RIGHT JOIN)
- [x] SQL-Export (`CREATE TABLE` / `INSERT` für MySQL)
- [x] Einfaches Undo (Strg+Z, bis zu 20 Datenänderungen)
- [x] Prüfung der Daten beim Öffnen einer Datenbank
- [x] Sicheres Umbenennen von Tabellen
- [x] Erste JUnit-5-Tests (`test/`)
- [x] ER-Editor mit Werkzeugleiste und Hinweiszeile
- [x] Rückgängig für Änderungen am Aufbau (bis zu 20 Schritte) und Sicherung vor dem Löschen
- [x] Einführung beim ersten Start, Tooltips für Fachbegriffe, Meldungen mit „Was du tun kannst“
- [x] Beispieldatenbank mit einem Klick (kurs, person, termin, buchung)

Geplant bzw. noch offen:

- [ ] FULL OUTER JOIN (alle Zeilen aus beiden Tabellen). MySQL kennt keinen FULL OUTER JOIN; dort baut man ihn aus LEFT JOIN, `UNION` und RIGHT JOIN nach.
- [ ] COUNT, SUM, AVG und GROUP BY
- [ ] CHECK-Regeln
- [ ] Transaktionen
- [ ] Wiederholen (Redo) und zusammengesetztes UNIQUE über mehrere Spalten
- [ ] Datentyp ändern (`ALTER TABLE ... MODIFY`)
- [ ] Index
- [ ] Optional: ON DELETE / ON UPDATE CASCADE oder SET NULL

## Hinweise und Grenzen

- Es ist ein **Lernprojekt**, kein Ersatz für MySQL oder ein anderes Datenbank-System.
- Du tippst **kein SQL**. Hinter den Mausklicks stehen Java-Methoden, die die Daten in CSV-Dateien speichern.
- Ein Fremdschlüssel kann nur auf den (einzigen) Primärschlüssel einer Tabelle zeigen.
- Rückgängig für den Aufbau setzt die **ganze Datenbank** auf den Stand vor der Änderung zurück. Wurden danach noch Daten geändert, fragt das Programm vorher nach, weil diese Datenänderungen dabei verloren gehen. Die Schritte gelten nur, solange die Datenbank geöffnet ist (nicht nach einem Neustart). Es gibt kein Wiederholen (Redo).
- Typ und PK einer Spalte kann man nur ändern, solange die Tabelle leer ist. NOT NULL geht nur, wenn kein Feld der Spalte leer ist.
- AUTO_INCREMENT gibt es nur bei einer INT-Spalte, die Primärschlüssel ist.
- Bekanntes Problem: F2 (Tabelle umbenennen) wirkt nicht, solange die Datentabelle den Fokus hat, weil JTable F2 zum Bearbeiten einer Zelle nutzt. Dann das Menü Tabelle > Tabelle umbenennen... benutzen.

## Autor

Rashid Hosseini  
GitHub: [Rashidho9](https://github.com/Rashidho9)

## Entstehung

Das Projekt hat Rashid Hosseini begonnen. Ein Teil des Codes (u. a. ER-Editor, Undo, SQL-Export, Datenprüfung und JUnit-Tests) wurde mit Hilfe von KI erstellt. Auch die Verbesserungen für die Benutzerfreundlichkeit (Rückgängig für den Aufbau, Einführung, Werkzeugleiste und Hinweiszeile, Tooltips, NOT NULL und DEFAULT im Spalten-Formular, Meldungen mit „Was du tun kannst“, Beispieldatenbank mit einem Klick, das Handbuch und die dazugehörigen Tests) sind mit KI-Unterstützung entstanden. Ziel ist, den Code Schritt für Schritt selbst zu verstehen und erklären zu können.
