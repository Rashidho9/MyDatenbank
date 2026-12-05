package mydatenbank.storage;

import java.awt.Point;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import mydatenbank.csv.CsvUtil;
import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.Kardinalitaet;
import mydatenbank.model.Database;
import mydatenbank.model.Table;

/**
 * Speichert alles auf der Festplatte (Auto-Save).
 *
 * Ordner: [Benutzerordner]\MyDatenbank-Daten
 *   Eine Datenbank   = ein Unterordner
 *   Eine Tabelle     = zwei Dateien im Ordner der Datenbank:
 *       tabelle.schema.csv  (die Spalten: Name, Typ, Länge, PK, Pflicht, Auto, FK-Tabelle, FK-Spalte)
 *       tabelle.data.csv    (Kopfzeile + alle Zeilen)
 * Alle Dateien sind UTF-8 und werden mit Semikolon getrennt.
 */
public class Storage {

    private static final char TRENNER = ';';
    private static final String SCHEMA_ENDUNG = ".schema.csv";
    private static final String DATEN_ENDUNG = ".data.csv";

    private final Path wurzel;
    // Hinweise vom letzten Laden (zum Beispiel kaputte Zeilen in einer CSV-Datei)
    private final List<String> ladeHinweise = new ArrayList<>();

    public Storage() {
        this(Paths.get(System.getProperty("user.home"), "MyDatenbank-Daten"));
    }

    /** Speichert in einem anderen Ordner (wird von den JUnit-Tests mit einem Temp-Ordner benutzt). */
    public Storage(Path wurzel) {
        this.wurzel = wurzel;
    }

    public Path getWurzel() {
        return wurzel;
    }

    /** Legt den Hauptordner an, falls er noch fehlt. */
    public void bereitMachen() throws IOException {
        Files.createDirectories(wurzel);
    }

    // ------------------------------------------------------------------
    // Datenbanken
    // ------------------------------------------------------------------

    /** Namen aller Datenbanken, alphabetisch sortiert. */
    public List<String> datenbankNamen() throws IOException {
        bereitMachen();
        List<String> namen = new ArrayList<>();
        try (Stream<Path> s = Files.list(wurzel)) {
            // Ordner mit Punkt am Anfang (zum Beispiel .sicherungen) sind keine Datenbanken
            s.filter(p -> Files.isDirectory(p) && !p.getFileName().toString().startsWith("."))
                    .forEach(p -> namen.add(p.getFileName().toString()));
        }
        Collections.sort(namen, String.CASE_INSENSITIVE_ORDER);
        return namen;
    }

    /** Legt eine neue, leere Datenbank an. */
    public void datenbankAnlegen(String name) throws IOException {
        Path ordner = datenbankPfad(name);
        if (Files.exists(ordner)) {
            throw new IOException("Eine Datenbank '" + name + "' gibt es schon.");
        }
        Files.createDirectories(ordner);
    }

    /** Löscht eine Datenbank mit allen Tabellen. */
    public void datenbankLoeschen(String name) throws IOException {
        Path ordner = datenbankPfad(name);
        if (!Files.isDirectory(ordner)) {
            return;
        }
        List<Path> alle = new ArrayList<>();
        try (Stream<Path> s = Files.walk(ordner)) {
            s.forEach(alle::add);
        }
        // Längste Pfade zuerst: erst die Dateien, dann der Ordner
        alle.sort(Comparator.comparingInt((Path p) -> p.getNameCount()).reversed());
        for (Path p : alle) {
            Files.delete(p);
        }
    }

    /** Lädt eine Datenbank mit allen Tabellen. */
    public Database laden(String name) throws IOException {
        Path ordner = datenbankPfad(name);
        if (!Files.isDirectory(ordner)) {
            throw new IOException("Die Datenbank '" + name + "' gibt es nicht.");
        }
        ladeHinweise.clear(); // Hinweise vom vorigen Laden vergessen
        Database db = new Database(name);
        List<String> tabellenNamen = new ArrayList<>();
        try (Stream<Path> s = Files.list(ordner)) {
            s.forEach(p -> {
                String datei = p.getFileName().toString();
                if (datei.endsWith(SCHEMA_ENDUNG)) {
                    tabellenNamen.add(datei.substring(0, datei.length() - SCHEMA_ENDUNG.length()));
                }
            });
        }
        Collections.sort(tabellenNamen, String.CASE_INSENSITIVE_ORDER);
        for (String t : tabellenNamen) {
            Table geladen = ladeTabelle(ordner, t);
            geladen.setDatenbank(db);
            db.getTabellen().add(geladen);
        }
        return db;
    }

    /**
     * Hinweise vom letzten Aufruf von laden(): Zeilen in den CSV-Dateien, die nicht
     * zum Schema passen. Die Daten werden dabei nicht verändert oder gelöscht.
     */
    public List<String> getLadeHinweise() {
        return new ArrayList<>(ladeHinweise);
    }

    // ------------------------------------------------------------------
    // Tabellen
    // ------------------------------------------------------------------

    /** Speichert Schema und Daten einer Tabelle. */
    public void tabelleSpeichern(String datenbank, Table tabelle) throws IOException {
        Path ordner = datenbankPfad(datenbank);
        Files.createDirectories(ordner);
        String basis = tabelle.getName();
        pruefeDateiName(basis);

        List<String[]> schema = new ArrayList<>();
        for (Column c : tabelle.getSpalten()) {
            schema.add(new String[] {
                c.getName(),
                c.getTyp().name(),
                c.getLaengeFeld(),
                Boolean.toString(c.isPrimaerSchluessel()),
                Boolean.toString(c.isPflicht()),
                Boolean.toString(c.isAutoZaehler()),
                c.getFkTabelle(),
                c.getFkSpalte(),
                c.getFkKardinalitaet().getText(),
                Boolean.toString(c.isEindeutig()),
                c.getStandardwert()
            });
        }
        schreibeSicher(ordner.resolve(basis + SCHEMA_ENDUNG), schema);

        List<String[]> daten = new ArrayList<>();
        String[] kopf = new String[tabelle.getSpalten().size()];
        for (int i = 0; i < kopf.length; i++) {
            kopf[i] = tabelle.getSpalten().get(i).getName();
        }
        daten.add(kopf);
        daten.addAll(tabelle.getZeilen());
        schreibeSicher(ordner.resolve(basis + DATEN_ENDUNG), daten);
    }

    /**
     * Benennt eine Tabelle sicher um:
     * 1. Erst werden Schema und Daten unter dem neuen Namen gespeichert.
     * 2. Erst wenn das geklappt hat, werden die alten Dateien gelöscht.
     * 3. Die Position im ER-Diagramm wird auf den neuen Namen übertragen.
     * Geht beim Speichern etwas schief, bleiben die alten Dateien erhalten und
     * die Tabelle behält ihren alten Namen.
     */
    public void tabelleUmbenennen(String datenbank, Table tabelle, String neuerName) throws IOException {
        Path ordner = datenbankPfad(datenbank);
        pruefeDateiName(neuerName);
        String alt = tabelle.getName();
        // Nur Groß-/Kleinschreibung ändert sich (kunde -> Kunde): unter Windows ist das dieselbe Datei.
        boolean nurSchreibweise = alt.equalsIgnoreCase(neuerName);
        Path altSchema = ordner.resolve(alt + SCHEMA_ENDUNG);
        Path altDaten = ordner.resolve(alt + DATEN_ENDUNG);
        Path neuSchema = ordner.resolve(neuerName + SCHEMA_ENDUNG);
        Path neuDaten = ordner.resolve(neuerName + DATEN_ENDUNG);
        if (!nurSchreibweise && (Files.exists(neuSchema) || Files.exists(neuDaten))) {
            throw new IOException("Für den Namen '" + neuerName + "' gibt es schon Dateien im Ordner der Datenbank.");
        }
        Path sicherSchema = ordner.resolve(alt + SCHEMA_ENDUNG + ".alt");
        Path sicherDaten = ordner.resolve(alt + DATEN_ENDUNG + ".alt");
        if (nurSchreibweise) {
            // Die alten Dateien kurz zur Seite legen, damit sie nicht überschrieben werden
            Files.move(altSchema, sicherSchema, StandardCopyOption.REPLACE_EXISTING);
            if (Files.exists(altDaten)) {
                Files.move(altDaten, sicherDaten, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        tabelle.setName(neuerName);
        try {
            tabelleSpeichern(datenbank, tabelle); // Schritt 1: zuerst neu speichern
        } catch (IOException e) {
            // Zurück zum alten Zustand: halbe neue Dateien weg, alter Name zurück
            tabelle.setName(alt);
            Files.deleteIfExists(neuSchema);
            Files.deleteIfExists(neuDaten);
            if (nurSchreibweise) {
                Files.move(sicherSchema, altSchema, StandardCopyOption.REPLACE_EXISTING);
                if (Files.exists(sicherDaten)) {
                    Files.move(sicherDaten, altDaten, StandardCopyOption.REPLACE_EXISTING);
                }
            }
            throw new IOException("Die Tabelle konnte nicht unter dem neuen Namen gespeichert werden. "
                    + "Die alten Dateien sind unverändert.\n" + e.getMessage(), e);
        }
        // Schritt 2: erst jetzt die alten Dateien löschen
        if (nurSchreibweise) {
            Files.deleteIfExists(sicherSchema);
            Files.deleteIfExists(sicherDaten);
        } else {
            try {
                tabelleLoeschen(datenbank, alt);
            } catch (IOException e) {
                throw new IOException("Die Tabelle wurde unter '" + neuerName + "' gespeichert, aber die alten Dateien '"
                        + alt + "' konnten nicht gelöscht werden. Bitte lösche sie selbst im Ordner:\n" + ordner, e);
            }
        }
        // Schritt 3: Position im ER-Diagramm mitnehmen
        Map<String, Point> layout = ladeLayout(datenbank);
        Point p = layout.remove(alt);
        if (p != null) {
            layout.put(neuerName, p);
            speichereLayout(datenbank, layout);
        }
    }

    /** Löscht die Dateien einer Tabelle. */
    public void tabelleLoeschen(String datenbank, String tabellenName) throws IOException {
        Path ordner = datenbankPfad(datenbank);
        pruefeDateiName(tabellenName);
        Files.deleteIfExists(ordner.resolve(tabellenName + SCHEMA_ENDUNG));
        Files.deleteIfExists(ordner.resolve(tabellenName + DATEN_ENDUNG));
    }

    // ------------------------------------------------------------------
    // Schnappschuss und Sicherung (für Rückgängig im ER-Editor)
    // ------------------------------------------------------------------

    /** Ordner für automatische Sicherungen. Der Punkt am Anfang sorgt dafür, dass er nicht als Datenbank erscheint. */
    public static final String SICHERUNGS_ORDNER = ".sicherungen";

    /** So viele Sicherungen pro Datenbank bleiben erhalten. Ältere werden automatisch gelöscht. */
    public static final int MAX_SICHERUNGEN = 10;

    /** Gehört die Datei zu einer Datenbank? (Schema, Daten oder Layout des ER-Diagramms) */
    public static boolean istDatenbankDatei(String dateiName) {
        return dateiName.endsWith(SCHEMA_ENDUNG) || dateiName.endsWith(DATEN_ENDUNG) || dateiName.equals(LAYOUT_DATEI);
    }

    /**
     * Liest alle Dateien einer Datenbank (Schema, Daten, Layout) in den Arbeitsspeicher.
     * Ergebnis: Dateiname -> Inhalt. Das ist ein "Schnappschuss" (englisch snapshot) für Rückgängig.
     */
    public Map<String, byte[]> dateienLesen(String datenbank) throws IOException {
        Path ordner = datenbankPfad(datenbank);
        if (!Files.isDirectory(ordner)) {
            throw new IOException("Die Datenbank '" + datenbank + "' gibt es nicht.");
        }
        Map<String, byte[]> ergebnis = new TreeMap<>();
        List<Path> dateien = new ArrayList<>();
        try (Stream<Path> s = Files.list(ordner)) {
            s.forEach(dateien::add);
        }
        for (Path p : dateien) {
            String name = p.getFileName().toString();
            if (Files.isRegularFile(p) && istDatenbankDatei(name)) {
                ergebnis.put(name, Files.readAllBytes(p));
            }
        }
        return ergebnis;
    }

    /**
     * Setzt eine Datenbank auf einen gemerkten Stand (Schnappschuss) zurück.
     * 1. Alle gemerkten Dateien zuerst als Hilfsdateien (.tmp) schreiben.
     * 2. Die jetzigen Dateien der Datenbank löschen (auch eine Tabelle, die es damals noch nicht gab).
     * 3. Die Hilfsdateien an ihren richtigen Platz schieben.
     * So stimmt auch die Groß-/Kleinschreibung der Dateinamen wieder (wichtig unter Windows).
     */
    public void dateienZurueckschreiben(String datenbank, Map<String, byte[]> dateien) throws IOException {
        Path ordner = datenbankPfad(datenbank);
        Files.createDirectories(ordner);
        Map<Path, Path> verschieben = new HashMap<>();
        for (Map.Entry<String, byte[]> e : dateien.entrySet()) {
            if (!istDatenbankDatei(e.getKey())) {
                continue;
            }
            Path temp = ordner.resolve(e.getKey() + ".undo.tmp");
            Files.write(temp, e.getValue());
            verschieben.put(temp, ordner.resolve(e.getKey()));
        }
        List<Path> vorhanden = new ArrayList<>();
        try (Stream<Path> s = Files.list(ordner)) {
            s.forEach(vorhanden::add);
        }
        for (Path p : vorhanden) {
            if (Files.isRegularFile(p) && istDatenbankDatei(p.getFileName().toString())) {
                Files.delete(p); // wird gleich durch die gemerkte Fassung ersetzt oder gehört nicht mehr dazu
            }
        }
        for (Map.Entry<Path, Path> e : verschieben.entrySet()) {
            Files.move(e.getKey(), e.getValue(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Schreibt eine Sicherung (Kopie der Dateien) in den Ordner
     * [Datenordner]\.sicherungen\[Datenbank]\[Datum-Uhrzeit]. Es bleiben nur die letzten 10.
     *
     * @return der Ordner der neuen Sicherung
     */
    public Path sicherungSchreiben(String datenbank, Map<String, byte[]> dateien) throws IOException {
        pruefeDateiName(datenbank);
        Path basis = wurzel.resolve(SICHERUNGS_ORDNER).resolve(datenbank);
        String stempel = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"));
        Path ziel = basis.resolve(stempel);
        int nr = 2;
        while (Files.exists(ziel)) {
            ziel = basis.resolve(stempel + "-" + nr++);
        }
        Files.createDirectories(ziel);
        for (Map.Entry<String, byte[]> e : dateien.entrySet()) {
            if (istDatenbankDatei(e.getKey())) {
                Files.write(ziel.resolve(e.getKey()), e.getValue());
            }
        }
        // Aufräumen: nur die neuesten Sicherungen behalten (der Name beginnt mit Datum und Uhrzeit)
        List<Path> alle = sicherungen(datenbank);
        while (alle.size() > MAX_SICHERUNGEN) {
            ordnerLoeschen(alle.remove(0));
        }
        return ziel;
    }

    /** Alle Sicherungs-Ordner einer Datenbank, die älteste zuerst. */
    public List<Path> sicherungen(String datenbank) throws IOException {
        pruefeDateiName(datenbank);
        Path basis = wurzel.resolve(SICHERUNGS_ORDNER).resolve(datenbank);
        List<Path> alle = new ArrayList<>();
        if (!Files.isDirectory(basis)) {
            return alle;
        }
        try (Stream<Path> s = Files.list(basis)) {
            s.filter(Files::isDirectory).forEach(alle::add);
        }
        alle.sort(Comparator.comparing((Path p) -> p.getFileName().toString()));
        return alle;
    }

    /** Löscht einen Ordner mit allen Dateien darin (nur für die eigenen Sicherungs-Ordner). */
    private static void ordnerLoeschen(Path ordner) throws IOException {
        List<Path> alle = new ArrayList<>();
        try (Stream<Path> s = Files.walk(ordner)) {
            s.forEach(alle::add);
        }
        alle.sort(Comparator.comparingInt((Path p) -> p.getNameCount()).reversed());
        for (Path p : alle) {
            Files.delete(p);
        }
    }

    // ------------------------------------------------------------------
    // Hilfsmethoden
    // ------------------------------------------------------------------

    private Table ladeTabelle(Path ordner, String name) throws IOException {
        Table t = new Table(name);
        List<String[]> schema = CsvUtil.parse(CsvUtil.liesText(ordner.resolve(name + SCHEMA_ENDUNG)), TRENNER);
        for (String[] s : schema) {
            if (s.length < 6) {
                if (!(s.length == 1 && s[0].trim().isEmpty())) {
                    ladeHinweise.add("Tabelle '" + name + "': Eine Zeile in der Schema-Datei ist unvollständig und wurde übersprungen.");
                }
                continue;
            }
            Column c = new Column(s[0], ColumnType.vonName(s[1]), 0,
                    Boolean.parseBoolean(s[3]), Boolean.parseBoolean(s[4]), Boolean.parseBoolean(s[5]));
            c.setzeLaengeFeldBeimLaden(s[2]);
            // Alte Dateien: 6 ohne FK, 8 ohne Kardinalität, 9 ohne UNIQUE, 10 ohne DEFAULT.
            if (s.length >= 9) {
                c.setFremdschluessel(s[6], s[7], Kardinalitaet.vonText(s[8]));
            } else if (s.length >= 8) {
                c.setFremdschluessel(s[6], s[7]);
            }
            if (s.length >= 10) {
                c.setEindeutig(Boolean.parseBoolean(s[9]));
            }
            if (s.length >= 11) {
                c.setStandardwert(s[10]);
            }
            t.getSpalten().add(c);
        }
        Path datenDatei = ordner.resolve(name + DATEN_ENDUNG);
        if (Files.exists(datenDatei)) {
            List<String[]> daten = CsvUtil.parse(CsvUtil.liesText(datenDatei), TRENNER);
            int n = t.getSpalten().size();
            for (int i = 1; i < daten.size(); i++) { // Zeile 0 ist die Kopfzeile
                String[] roh = daten.get(i);
                if (roh.length > n) {
                    // Mehr Werte als Spalten: die überzähligen Werte werden nicht angezeigt
                    ladeHinweise.add("Tabelle '" + name + "', Zeile " + i + ": " + roh.length + " Werte, aber nur "
                            + n + " Spalten. Die überzähligen Werte werden ignoriert.");
                } else if (roh.length < n && !(roh.length == 1 && roh[0].isEmpty())) {
                    ladeHinweise.add("Tabelle '" + name + "', Zeile " + i + ": nur " + roh.length + " von " + n
                            + " Werten. Die fehlenden Werte sind leer.");
                }
                String[] zeile = new String[n];
                for (int j = 0; j < n; j++) {
                    zeile[j] = j < roh.length ? roh[j] : "";
                }
                t.getZeilen().add(zeile);
            }
        }
        return t;
    }

    // ------------------------------------------------------------------
    // Layout des ER-Diagramms (Position der Tabellenkästen)
    // ------------------------------------------------------------------

    /** Datei mit den Positionen der Tabellenkästen im ER-Diagramm. */
    public static final String LAYOUT_DATEI = "er-layout.csv";

    /** Lädt die Positionen der Tabellenkästen (Tabellenname -> Punkt). Fehlt die Datei, ist die Liste leer. */
    public Map<String, Point> ladeLayout(String datenbank) throws IOException {
        Map<String, Point> ergebnis = new HashMap<>();
        Path datei = datenbankPfad(datenbank).resolve(LAYOUT_DATEI);
        if (!Files.exists(datei)) {
            return ergebnis;
        }
        for (String[] z : CsvUtil.parse(CsvUtil.liesText(datei), TRENNER)) {
            if (z.length < 3) {
                continue;
            }
            try {
                ergebnis.put(z[0], new Point(Integer.parseInt(z[1].trim()), Integer.parseInt(z[2].trim())));
            } catch (NumberFormatException e) {
                // kaputte Zeile wird ignoriert
            }
        }
        return ergebnis;
    }

    /** Speichert die Positionen der Tabellenkästen. */
    public void speichereLayout(String datenbank, Map<String, Point> positionen) throws IOException {
        List<String[]> zeilen = new ArrayList<>();
        for (Map.Entry<String, Point> e : positionen.entrySet()) {
            zeilen.add(new String[] { e.getKey(), Integer.toString(e.getValue().x), Integer.toString(e.getValue().y) });
        }
        schreibeSicher(datenbankPfad(datenbank).resolve(LAYOUT_DATEI), zeilen);
    }

    /** Schreibt erst in eine Hilfsdatei und ersetzt dann die echte Datei (schützt vor halben Dateien). */
    private void schreibeSicher(Path ziel, List<String[]> datensaetze) throws IOException {
        Path temp = ziel.resolveSibling(ziel.getFileName().toString() + ".tmp");
        CsvUtil.schreibe(temp, datensaetze, TRENNER);
        Files.move(temp, ziel, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Gibt den Ordner einer Datenbank zurück und prüft, dass der Name sicher ist. */
    private Path datenbankPfad(String name) throws IOException {
        pruefeDateiName(name);
        return wurzel.resolve(name);
    }

    private void pruefeDateiName(String name) throws IOException {
        String fehler = Table.pruefeName(name, "Name");
        if (fehler != null) {
            throw new IOException(fehler);
        }
    }
}