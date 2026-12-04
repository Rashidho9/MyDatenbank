package mydatenbank.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests für die Klasse Table: Primärschlüssel, Pflichtfeld, UNIQUE, DEFAULT,
 * AUTO_INCREMENT und Fremdschlüssel (RESTRICT).
 * Regel im Projekt: Eine Methode gibt bei Erfolg null zurück, sonst eine deutsche Fehlermeldung.
 */
class TableTest {

    private Table kunde;

    /** Wird vor jedem Test neu ausgeführt: eine frische Tabelle kunde. */
    @BeforeEach
    void vorbereiten() {
        kunde = new Table("kunde");
        kunde.getSpalten().add(new Column("id", ColumnType.INT, 0, true, true, false));        // PK
        kunde.getSpalten().add(new Column("name", ColumnType.TEXT, 50, false, true, false));   // NOT NULL
        Column email = new Column("email", ColumnType.TEXT, 100, false, false, false);
        email.setEindeutig(true);                                                               // UNIQUE
        kunde.getSpalten().add(email);
        Column land = new Column("land", ColumnType.TEXT, 20, false, false, false);
        land.setStandardwert("DE");                                                             // DEFAULT 'DE'
        kunde.getSpalten().add(land);
    }

    @Test
    void zeileMitGueltigenWertenWirdEingefuegt() {
        assertNull(kunde.zeileHinzufuegen(new String[] { "1", "Anna", "anna@test.de", "AT" }));
        assertEquals(1, kunde.anzahlZeilen());
    }

    @Test
    void doppelterPrimaerschluesselWirdAbgelehnt() {
        assertNull(kunde.zeileHinzufuegen(new String[] { "1", "Anna", "", "" }));
        String fehler = kunde.zeileHinzufuegen(new String[] { "1", "Bob", "", "" });
        assertNotNull(fehler);
        assertTrue(fehler.contains("Primärschlüssel"), fehler);
        assertEquals(1, kunde.anzahlZeilen()); // die zweite Zeile wurde nicht eingefügt
    }

    @Test
    void leererPrimaerschluesselWirdAbgelehnt() {
        String fehler = kunde.zeileHinzufuegen(new String[] { "", "Anna", "", "" });
        assertNotNull(fehler);
        assertTrue(fehler.contains("darf nicht leer"), fehler);
    }

    @Test
    void leeresPflichtfeldWirdAbgelehnt() {
        String fehler = kunde.zeileHinzufuegen(new String[] { "1", "", "", "" });
        assertNotNull(fehler);
        assertTrue(fehler.contains("name"), fehler);
    }

    @Test
    void falscherTypWirdAbgelehnt() {
        String fehler = kunde.zeileHinzufuegen(new String[] { "abc", "Anna", "", "" });
        assertNotNull(fehler);
        assertTrue(fehler.contains("keine ganze Zahl"), fehler);
    }

    @Test
    void uniqueVerbietetDoppelteWerte() {
        assertNull(kunde.zeileHinzufuegen(new String[] { "1", "Anna", "a@test.de", "" }));
        String fehler = kunde.zeileHinzufuegen(new String[] { "2", "Bob", "a@test.de", "" });
        assertNotNull(fehler);
        assertTrue(fehler.contains("UNIQUE"), fehler);
    }

    @Test
    void uniqueErlaubtMehrereLeereWerte() {
        // Leer bedeutet NULL, und NULL darf in einer UNIQUE-Spalte mehrfach vorkommen
        assertNull(kunde.zeileHinzufuegen(new String[] { "1", "Anna", "", "" }));
        assertNull(kunde.zeileHinzufuegen(new String[] { "2", "Bob", "", "" }));
    }

    @Test
    void uniqueGiltAuchBeimAendern() {
        assertNull(kunde.zeileHinzufuegen(new String[] { "1", "Anna", "a@test.de", "" }));
        assertNull(kunde.zeileHinzufuegen(new String[] { "2", "Bob", "b@test.de", "" }));
        assertNotNull(kunde.zelleAendern(1, 2, "a@test.de"));
        assertEquals("b@test.de", kunde.getZeilen().get(1)[2]); // unverändert
    }

    @Test
    void defaultWirdBeiLeeremFeldEingesetzt() {
        assertNull(kunde.zeileHinzufuegen(new String[] { "1", "Anna", "", "" }));
        assertEquals("DE", kunde.getZeilen().get(0)[3]);
    }

    @Test
    void autoIncrementZaehltHoch() {
        Table t = new Table("artikel");
        t.getSpalten().add(new Column("id", ColumnType.INT, 0, true, true, true)); // PK + AUTO_INCREMENT
        t.getSpalten().add(new Column("bezeichnung", ColumnType.TEXT, 50, false, false, false));
        assertNull(t.zeileHinzufuegen(new String[] { "", "Stift" }));
        assertNull(t.zeileHinzufuegen(new String[] { "", "Heft" }));
        assertEquals("1", t.getZeilen().get(0)[0]);
        assertEquals("2", t.getZeilen().get(1)[0]);
    }

    // ------------------------------------------------------------------
    // Fremdschlüssel (RESTRICT)
    // ------------------------------------------------------------------

    /** Baut eine Datenbank: bestellung.kunde_id zeigt auf kunde.id. */
    private Database datenbankMitFremdschluessel() {
        Database db = new Database("shop");
        Table k = new Table("kunde");
        k.getSpalten().add(new Column("id", ColumnType.INT, 0, true, true, false));
        k.getSpalten().add(new Column("name", ColumnType.TEXT, 50, false, false, false));
        Table b = new Table("bestellung");
        b.getSpalten().add(new Column("nr", ColumnType.INT, 0, true, true, true));
        b.getSpalten().add(new Column("kunde_id", ColumnType.INT, 0, false, false, false));
        assertNull(db.tabelleHinzufuegen(k));
        assertNull(db.tabelleHinzufuegen(b));
        assertNull(k.zeileHinzufuegen(new String[] { "1", "Anna" }));
        assertNull(db.fremdschluesselSetzen(b, b.getSpalten().get(1), "kunde", "id", Kardinalitaet.EINS_ZU_N));
        return db;
    }

    @Test
    void fremdschluesselVerbietetUnbekanntenWert() {
        Database db = datenbankMitFremdschluessel();
        Table b = db.findeTabelle("bestellung");
        String fehler = b.zeileHinzufuegen(new String[] { "", "99" });
        assertNotNull(fehler);
        assertTrue(fehler.contains("Fremdschlüssel"), fehler);
        assertNull(b.zeileHinzufuegen(new String[] { "", "1" })); // Kunde 1 gibt es
        assertNull(b.zeileHinzufuegen(new String[] { "", "" }));  // leer (NULL) ist erlaubt
    }

    @Test
    void elternzeileMitKindKannNichtGeloeschtWerden() {
        Database db = datenbankMitFremdschluessel();
        Table k = db.findeTabelle("kunde");
        Table b = db.findeTabelle("bestellung");
        assertNull(b.zeileHinzufuegen(new String[] { "", "1" }));
        String fehler = k.zeilenLoeschen(List.of(0));
        assertNotNull(fehler);
        assertTrue(fehler.contains("ON DELETE RESTRICT"), fehler);
        assertEquals(1, k.anzahlZeilen());
        // Erst das Kind löschen, dann geht auch die Elternzeile
        assertNull(b.zeilenLoeschen(List.of(0)));
        assertNull(k.zeilenLoeschen(List.of(0)));
        assertEquals(0, k.anzahlZeilen());
    }

    @Test
    void benutzterSchluesselKannNichtGeaendertWerden() {
        Database db = datenbankMitFremdschluessel();
        Table k = db.findeTabelle("kunde");
        assertNull(db.findeTabelle("bestellung").zeileHinzufuegen(new String[] { "", "1" }));
        String fehler = k.zelleAendern(0, 0, "5");
        assertNotNull(fehler);
        assertTrue(fehler.contains("ON UPDATE RESTRICT"), fehler);
        assertEquals("1", k.getZeilen().get(0)[0]);
    }
}
