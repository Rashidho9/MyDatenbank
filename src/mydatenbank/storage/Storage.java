package mydatenbank.storage;

import java.awt.Point;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

    public Storage() {
        this.wurzel = Paths.get(System.getProperty("user.home"), "MyDatenbank-Daten");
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
            s.filter(p -> Files.isDirectory(p)).forEach(p -> namen.add(p.getFileName().toString()));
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
                Integer.toString(c.getLaenge()),
                Boolean.toString(c.isPrimaerSchluessel()),
                Boolean.toString(c.isPflicht()),
                Boolean.toString(c.isAutoZaehler()),
                c.getFkTabelle(),
                c.getFkSpalte(),
                c.getFkKardinalitaet().getText(),
                Boolean.toString(c.isEindeutig())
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

    /** Löscht die Dateien einer Tabelle. */
    public void tabelleLoeschen(String datenbank, String tabellenName) throws IOException {
        Path ordner = datenbankPfad(datenbank);
        pruefeDateiName(tabellenName);
        Files.deleteIfExists(ordner.resolve(tabellenName + SCHEMA_ENDUNG));
        Files.deleteIfExists(ordner.resolve(tabellenName + DATEN_ENDUNG));
    }

    // ------------------------------------------------------------------
    // Hilfsmethoden
    // ------------------------------------------------------------------

    private Table ladeTabelle(Path ordner, String name) throws IOException {
        Table t = new Table(name);
        List<String[]> schema = CsvUtil.parse(CsvUtil.liesText(ordner.resolve(name + SCHEMA_ENDUNG)), TRENNER);
        for (String[] s : schema) {
            if (s.length < 6) {
                continue;
            }
            int laenge = 0;
            try {
                laenge = Integer.parseInt(s[2].trim());
            } catch (NumberFormatException e) {
                laenge = 0;
            }
            Column c = new Column(s[0], ColumnType.vonName(s[1]), laenge,
                    Boolean.parseBoolean(s[3]), Boolean.parseBoolean(s[4]), Boolean.parseBoolean(s[5]));
            // Alte Dateien: 6 Felder ohne FK, 8 ohne Kardinalität, 9 ohne UNIQUE. Fehlendes 10. Feld = false.
            if (s.length >= 9) {
                c.setFremdschluessel(s[6], s[7], Kardinalitaet.vonText(s[8]));
            } else if (s.length >= 8) {
                c.setFremdschluessel(s[6], s[7]);
            }
            if (s.length >= 10) {
                c.setEindeutig(Boolean.parseBoolean(s[9]));
            }
            t.getSpalten().add(c);
        }
        Path datenDatei = ordner.resolve(name + DATEN_ENDUNG);
        if (Files.exists(datenDatei)) {
            List<String[]> daten = CsvUtil.parse(CsvUtil.liesText(datenDatei), TRENNER);
            int n = t.getSpalten().size();
            for (int i = 1; i < daten.size(); i++) { // Zeile 0 ist die Kopfzeile
                String[] roh = daten.get(i);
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

    private static final String LAYOUT_DATEI = "er-layout.csv";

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