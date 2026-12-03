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