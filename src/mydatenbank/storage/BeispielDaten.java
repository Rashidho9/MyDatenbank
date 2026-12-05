package mydatenbank.storage;

import java.awt.Point;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.Database;
import mydatenbank.model.Kardinalitaet;
import mydatenbank.model.Table;

/**
 * Legt beim ersten Start die Beispiel-Datenbank "Beispiel" an.
 * Darin liegen die Tabellen person, termin und buchung mit Primärschlüsseln,
 * Fremdschlüsseln (1:n) und ein paar Beispieldaten. Im ER-Diagramm sieht man
 * die Linien und die n:m-Verbindung person–termin über buchung.
 *
 * Die Datenbank wird nur angelegt, wenn sie noch nicht existiert und die
 * Marker-Datei noch fehlt. Wenn du "Beispiel" später löschst, kommt sie
 * nicht von allein zurück.
 */
public final class BeispielDaten {

    /** Name der Beispiel-Datenbank (erlaubt: Buchstaben ohne Umlaute). */
    public static final String NAME = "Beispiel";

    /** Diese Datei im Datenordner merkt sich: Das Beispiel wurde schon einmal angelegt. */
    public static final String MARKER_DATEI = "beispiel-bereits-angelegt.txt";

    private BeispielDaten() {
    }

    /**
     * Legt die Beispiel-Datenbank an, wenn das nötig und erlaubt ist.
     *
     * @return true, wenn die Datenbank in diesem Aufruf neu angelegt wurde
     */
    public static boolean anlegenWennNoetig(Storage speicher) throws IOException {
        speicher.bereitMachen();
        Path marker = speicher.getWurzel().resolve(MARKER_DATEI);
        if (Files.exists(marker)) {
            return false; // schon einmal angeboten, auch wenn "Beispiel" später gelöscht wurde
        }
        if (enthaeltDatenbank(speicher, NAME)) {
            // Es gibt schon eine Datenbank dieses Namens: nicht überschreiben, nur merken.
            markerSchreiben(marker, "Die Datenbank '" + NAME + "' gab es bereits. Es wurde nichts geändert.");
            return false;
        }

        Database db = baueBeispiel();
        speicher.datenbankAnlegen(NAME);
        for (Table t : db.getTabellen()) {
            speicher.tabelleSpeichern(NAME, t);
        }
        speicher.speichereLayout(NAME, layout());
        markerSchreiben(marker, "Die Beispiel-Datenbank '" + NAME + "' wurde automatisch angelegt.");
        return true;
    }

    private static boolean enthaeltDatenbank(Storage speicher, String name) throws IOException {
        for (String n : speicher.datenbankNamen()) {
            if (n.equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    private static void markerSchreiben(Path marker, String text) throws IOException {
        String inhalt = text + "\r\n"
                + "Diese Datei verhindert, dass die Beispiel-Datenbank beim nächsten Start "
                + "erneut angelegt wird, auch wenn du sie gelöscht hast.\r\n"
                + "Lösche diese Datei nur, wenn du das Beispiel wirklich noch einmal erzeugen möchtest.\r\n";
        Files.write(marker, inhalt.getBytes(StandardCharsets.UTF_8));
    }

    /** Baut die drei Tabellen, die Daten und die Fremdschlüssel nur im Speicher (noch nicht auf der Platte). */
    private static Database baueBeispiel() throws IOException {
        Database db = new Database(NAME);

        Table person = new Table("person");
        person.getSpalten().add(new Column("person_id", ColumnType.TEXT, 10, true, true, false));
        person.getSpalten().add(new Column("vorname", ColumnType.TEXT, 40, false, true, false));
        person.getSpalten().add(new Column("nachname", ColumnType.TEXT, 40, false, true, false));
        Column email = new Column("email", ColumnType.TEXT, 80, false, false, false);
        email.setEindeutig(true); // UNIQUE, nur im Seeding; vorhandene Beispiel-Ordner bleiben unverändert
        person.getSpalten().add(email);
        mussOk(db.tabelleHinzufuegen(person), "Tabelle person");
        mussOk(person.zeileHinzufuegen(new String[] { "P-101", "Rashid", "Hosseini", "rashid.hosseini@example.de" }), "Person P-101");
        mussOk(person.zeileHinzufuegen(new String[] { "P-102", "Anna", "Becker", "anna.becker@example.de" }), "Person P-102");
        mussOk(person.zeileHinzufuegen(new String[] { "P-103", "Mehmet", "Yilmaz", "mehmet.yilmaz@example.de" }), "Person P-103");
        mussOk(person.zeileHinzufuegen(new String[] { "P-104", "Lisa", "Müller", "lisa.mueller@example.de" }), "Person P-104");

        Table termin = new Table("termin");
        termin.getSpalten().add(new Column("termin_id", ColumnType.TEXT, 10, true, true, false));
        termin.getSpalten().add(new Column("titel", ColumnType.TEXT, 50, false, true, false));
        termin.getSpalten().add(new Column("datum", ColumnType.DATE, 0, false, true, false));
        termin.getSpalten().add(new Column("ort", ColumnType.TEXT, 40, false, false, false));
        mussOk(db.tabelleHinzufuegen(termin), "Tabelle termin");
        mussOk(termin.zeileHinzufuegen(new String[] { "T-301", "SQL-Workshop", "2026-12-01", "Raum 1" }), "Termin T-301");
        mussOk(termin.zeileHinzufuegen(new String[] { "T-302", "Java-Workshop", "2026-12-03", "Raum 2" }), "Termin T-302");
        mussOk(termin.zeileHinzufuegen(new String[] { "T-303", "Datenbank-Klausur", "2026-12-04", "Raum 3" }), "Termin T-303");
        mussOk(termin.zeileHinzufuegen(new String[] { "T-304", "ER-Modell-Übung", "2026-12-08", "Raum 1" }), "Termin T-304");

        Table buchung = new Table("buchung");
        buchung.getSpalten().add(new Column("buchung_id", ColumnType.TEXT, 10, true, true, false));
        buchung.getSpalten().add(new Column("person", ColumnType.TEXT, 10, false, true, false));
        buchung.getSpalten().add(new Column("termin", ColumnType.TEXT, 10, false, true, false));
        buchung.getSpalten().add(new Column("buchungstag", ColumnType.DATE, 0, false, true, false));
        Column status = new Column("status", ColumnType.TEXT, 20, false, true, false);
        status.setStandardwert("offen"); // DEFAULT, nur im Seeding; vorhandene Beispiel-Ordner bleiben unverändert
        buchung.getSpalten().add(status);
        mussOk(db.tabelleHinzufuegen(buchung), "Tabelle buchung");
        mussOk(buchung.zeileHinzufuegen(new String[] { "B-501", "P-101", "T-301", "2026-11-20", "offen" }), "Buchung B-501");
        mussOk(buchung.zeileHinzufuegen(new String[] { "B-502", "P-102", "T-301", "2026-11-21", "bestätigt" }), "Buchung B-502");
        mussOk(buchung.zeileHinzufuegen(new String[] { "B-503", "P-101", "T-302", "2026-11-22", "offen" }), "Buchung B-503");
        mussOk(buchung.zeileHinzufuegen(new String[] { "B-504", "P-103", "T-303", "2026-11-23", "bestätigt" }), "Buchung B-504");
        mussOk(buchung.zeileHinzufuegen(new String[] { "B-505", "P-104", "T-304", "2026-11-24", "offen" }), "Buchung B-505");

        // Zuerst die Elterntabellen, dann die Fremdschlüssel: Zielspalte ist jeweils der einzige PK.
        mussOk(db.fremdschluesselSetzen(buchung, buchung.getSpalten().get(buchung.spaltenIndex("person")),
                "person", "person_id", Kardinalitaet.EINS_ZU_N), "Fremdschlüssel buchung.person");
        mussOk(db.fremdschluesselSetzen(buchung, buchung.getSpalten().get(buchung.spaltenIndex("termin")),
                "termin", "termin_id", Kardinalitaet.EINS_ZU_N), "Fremdschlüssel buchung.termin");
        return db;
    }

    // ------------------------------------------------------------------
    // Beispieldatenbank "Kursbeispiel" (Menü Datenbank > Beispieldatenbank anlegen)
    // ------------------------------------------------------------------

    /** Wunschname der Beispieldatenbank mit kurs, person, termin und buchung. */
    public static final String KURS_NAME = "Kursbeispiel";

    /**
     * Legt die Beispieldatenbank kurs / person / termin / buchung mit je 10 erfundenen Zeilen an.
     * Eine vorhandene Datenbank wird nie überschrieben: Gibt es den Namen schon, wird
     * Kursbeispiel_2, Kursbeispiel_3 ... genommen.
     *
     * @return der Name der neuen Datenbank
     */
    public static String kursBeispielAnlegen(Storage speicher) throws IOException {
        String name = freierName(speicher, KURS_NAME);
        Database db = baueKursBeispiel(name);
        speicher.datenbankAnlegen(name); // wirft einen Fehler, falls es den Ordner doch schon gibt
        for (Table t : db.getTabellen()) {
            speicher.tabelleSpeichern(name, t);
        }
        speicher.speichereLayout(name, kursLayout());
        return name;
    }

    /** Der erste freie Name: basis, basis_2, basis_3 ... (Groß-/Kleinschreibung egal). */
    public static String freierName(Storage speicher, String basis) throws IOException {
        String name = basis;
        int nr = 2;
        while (enthaeltDatenbank(speicher, name)) {
            name = basis + "_" + nr++;
        }
        return name;
    }

    private static Database baueKursBeispiel(String name) throws IOException {
        Database db = new Database(name);

        Table kurs = new Table("kurs");
        kurs.getSpalten().add(new Column("kurs_id", ColumnType.TEXT, 10, true, true, false));
        kurs.getSpalten().add(new Column("titel", ColumnType.TEXT, 100, false, true, false));
        kurs.getSpalten().add(new Column("dauer_ue", ColumnType.INT, 0, false, false, false));
        mussOk(db.tabelleHinzufuegen(kurs), "Tabelle kurs");
        String[][] kurse = {
            { "K01", "Java Grundlagen", "40" }, { "K02", "SQL und MySQL", "32" },
            { "K03", "Android mit Kotlin", "48" }, { "K04", "Python Einstieg", "24" },
            { "K05", "Netzwerktechnik", "36" }, { "K06", "IT-Sicherheit", "20" },
            { "K07", "UML und Modellierung", "16" }, { "K08", "Projektmanagement", "24" },
            { "K09", "Git und GitHub", "8" }, { "K10", "Englisch für IT", "30" } };
        for (String[] z : kurse) {
            mussOk(kurs.zeileHinzufuegen(z), "Kurs " + z[0]);
        }

        Table person = new Table("person");
        person.getSpalten().add(new Column("person_id", ColumnType.TEXT, 10, true, true, false));
        person.getSpalten().add(new Column("name", ColumnType.TEXT, 100, false, true, false));
        person.getSpalten().add(new Column("kontakt", ColumnType.TEXT, 100, false, false, false));
        mussOk(db.tabelleHinzufuegen(person), "Tabelle person");
        String[][] personen = {
            { "P01", "Anna Schmidt", "anna.schmidt@example.de" }, { "P02", "Ali Rezaei", "ali.rezaei@example.de" },
            { "P03", "Maria Wagner", "0208 111111" }, { "P04", "Jonas Becker", "jonas.becker@example.de" },
            { "P05", "Sara Ahmadi", "0208 222222" }, { "P06", "Lukas Hoffmann", "lukas.h@example.de" },
            { "P07", "Elif Yilmaz", "elif.yilmaz@example.de" }, { "P08", "Tim Schulz", "0208 333333" },
            { "P09", "Nina Koch", "nina.koch@example.de" }, { "P10", "Reza Karimi", "reza.karimi@example.de" } };
        for (String[] z : personen) {
            mussOk(person.zeileHinzufuegen(z), "Person " + z[0]);
        }

        Table termin = new Table("termin");
        termin.getSpalten().add(new Column("termin_id", ColumnType.TEXT, 10, true, true, false));
        termin.getSpalten().add(new Column("kurs_id", ColumnType.TEXT, 10, false, true, false));
        termin.getSpalten().add(new Column("tag", ColumnType.DATE, 0, false, true, false));
        termin.getSpalten().add(new Column("beginn", ColumnType.TIME, 0, false, false, false));
        mussOk(db.tabelleHinzufuegen(termin), "Tabelle termin");
        String[][] termine = {
            { "T01", "K01", "2027-01-11", "08:00" }, { "T02", "K01", "2027-01-18", "08:00" },
            { "T03", "K02", "2027-01-12", "09:30" }, { "T04", "K03", "2027-01-13", "08:00" },
            { "T05", "K04", "2027-01-14", "13:00" }, { "T06", "K05", "2027-01-15", "08:00" },
            { "T07", "K06", "2027-01-19", "10:00" }, { "T08", "K07", "2027-01-20", "08:00" },
            { "T09", "K09", "2027-01-21", "14:00" }, { "T10", "K10", "2027-01-22", "08:00" } };
        for (String[] z : termine) {
            mussOk(termin.zeileHinzufuegen(z), "Termin " + z[0]);
        }

        // buchung: zusammengesetzter Primärschlüssel (person_id + termin_id), beide Spalten sind auch FK
        Table buchung = new Table("buchung");
        buchung.getSpalten().add(new Column("person_id", ColumnType.TEXT, 10, true, true, false));
        buchung.getSpalten().add(new Column("termin_id", ColumnType.TEXT, 10, true, true, false));
        mussOk(db.tabelleHinzufuegen(buchung), "Tabelle buchung");
        String[][] buchungen = {
            { "P01", "T01" }, { "P01", "T03" }, { "P02", "T01" }, { "P02", "T04" }, { "P03", "T05" },
            { "P04", "T02" }, { "P05", "T06" }, { "P06", "T07" }, { "P07", "T08" }, { "P10", "T09" } };
        for (String[] z : buchungen) {
            mussOk(buchung.zeileHinzufuegen(z), "Buchung " + z[0] + "/" + z[1]);
        }

        // Fremdschlüssel erst setzen, wenn alle Daten da sind (sie werden dabei geprüft)
        mussOk(db.fremdschluesselSetzen(termin, termin.getSpalten().get(1), "kurs", "kurs_id",
                Kardinalitaet.EINS_ZU_N), "Fremdschlüssel termin.kurs_id");
        mussOk(db.fremdschluesselSetzen(buchung, buchung.getSpalten().get(0), "person", "person_id",
                Kardinalitaet.EINS_ZU_N), "Fremdschlüssel buchung.person_id");
        mussOk(db.fremdschluesselSetzen(buchung, buchung.getSpalten().get(1), "termin", "termin_id",
                Kardinalitaet.EINS_ZU_N), "Fremdschlüssel buchung.termin_id");
        return db;
    }

    /** Positionen im ER-Diagramm: kurs - termin - buchung in einer Reihe, person unter buchung. */
    private static Map<String, Point> kursLayout() {
        Map<String, Point> p = new HashMap<>();
        p.put("kurs", new Point(40, 40));
        p.put("termin", new Point(340, 40));
        p.put("buchung", new Point(640, 40));
        p.put("person", new Point(640, 240));
        return p;
    }

    /** Positionen der Tabellenkästen, damit sie im ER-Diagramm nicht übereinander liegen. */
    private static Map<String, Point> layout() {
        Map<String, Point> p = new HashMap<>();
        p.put("person", new Point(40, 40));
        p.put("termin", new Point(420, 40));
        p.put("buchung", new Point(220, 280));
        return p;
    }

    private static void mussOk(String fehler, String was) throws IOException {
        if (fehler != null) {
            throw new IOException(was + ": " + fehler);
        }
    }
}