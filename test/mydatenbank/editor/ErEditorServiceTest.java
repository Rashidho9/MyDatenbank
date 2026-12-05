package mydatenbank.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Point;
import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.Database;
import mydatenbank.model.Kardinalitaet;
import mydatenbank.model.Table;
import mydatenbank.storage.Storage;

/**
 * Tests für die Logik des ER-Editors (ohne Fenster).
 * Alles passiert in einem Temp-Ordner (@TempDir), deine echten Daten bleiben unberührt.
 */
class ErEditorServiceTest {

    @TempDir
    Path ordner;

    private Storage speicher;
    private Database db;
    private ErEditorService service;

    @BeforeEach
    void vorbereiten() throws IOException {
        speicher = new Storage(ordner);
        speicher.datenbankAnlegen("kurs");
        db = speicher.laden("kurs");
        service = new ErEditorService(speicher, db);
    }

    /** Legt termin(termin_nr VARCHAR(10)) und buchung(buchung_nr VARCHAR(10)) an. */
    private void zweiTabellen() {
        assertNull(service.tabelleAnlegen("termin", "termin_nr", ColumnType.TEXT, "10", new Point(40, 40)));
        assertNull(service.tabelleAnlegen("buchung", "buchung_nr", ColumnType.TEXT, "10", new Point(400, 40)));
    }

    @Test
    void neueTabelleHatPkUndWirdMitPositionGespeichert() throws IOException {
        assertNull(service.tabelleAnlegen("termin", "termin_nr", ColumnType.TEXT, "10", new Point(120, 80)));
        Database neuGeladen = speicher.laden("kurs");
        Table t = neuGeladen.findeTabelle("termin");
        assertNotNull(t);
        assertEquals(1, t.getSpalten().size());
        Column pk = t.getSpalten().get(0);
        assertTrue(pk.isPrimaerSchluessel());
        assertEquals("VARCHAR(10)", pk.typAnzeige());
        assertEquals(new Point(120, 80), speicher.ladeLayout("kurs").get("termin"));
    }

    @Test
    void falscherOderDoppelterTabellennameWirdAbgelehnt() {
        assertNotNull(service.tabelleAnlegen("1falsch", "id", ColumnType.TEXT, "10", null));
        assertNull(service.tabelleAnlegen("termin", "id", ColumnType.TEXT, "10", null));
        assertNotNull(service.tabelleAnlegen("TERMIN", "id", ColumnType.TEXT, "10", null));
        assertNotNull(service.tabelleAnlegen("raum", "id", ColumnType.TEXT, "abc", null)); // Länge keine Zahl
        assertEquals(1, db.getTabellen().size());
    }

    @Test
    void spalteHinzufuegenUndDoppelterNameAbgelehnt() {
        zweiTabellen();
        Table termin = db.findeTabelle("termin");
        assertNull(service.spalteHinzufuegen(termin, "datum", ColumnType.DATE, "", false, false));
        assertNull(service.spalteHinzufuegen(termin, "titel", ColumnType.TEXT, "50", false, true));
        assertNotNull(service.spalteHinzufuegen(termin, "Datum", ColumnType.TEXT, "20", false, false));
        assertEquals(3, termin.getSpalten().size());
        assertTrue(termin.getSpalten().get(2).isEindeutig());
    }

    @Test
    void letzterPrimaerschluesselDarfNichtWeg() {
        zweiTabellen();
        Table termin = db.findeTabelle("termin");
        assertNotNull(service.spalteLoeschen(termin, 0));
        assertNotNull(service.spalteAendern(termin, 0, "termin_nr", ColumnType.TEXT, "10", false, false));
        assertTrue(termin.getSpalten().get(0).isPrimaerSchluessel());
    }

    @Test
    void beziehungMitNeuerSpalteUebernimmtDenPkTyp() throws IOException {
        zweiTabellen();
        Table termin = db.findeTabelle("termin");
        Table buchung = db.findeTabelle("buchung");
        assertEquals("termin_nr", ErEditorService.vorschlagFkName(buchung, termin));
        assertNull(service.beziehungAnlegen(buchung, termin, "termin_nr", Kardinalitaet.EINS_ZU_N));
        Column fk = buchung.getSpalten().get(buchung.spaltenIndex("termin_nr"));
        assertEquals("VARCHAR(10)", fk.typAnzeige());
        assertEquals("termin", fk.getFkTabelle());
        // Nach dem Neuladen ist der Fremdschlüssel noch da
        Table geladen = speicher.laden("kurs").findeTabelle("buchung");
        assertTrue(geladen.getSpalten().get(geladen.spaltenIndex("termin_nr")).hatFremdschluessel());
        assertEquals(1, db.getRelationen().size());
    }

    @Test
    void beziehungMitFalschemTypWirdAbgelehnt() {
        zweiTabellen();
        Table termin = db.findeTabelle("termin");
        Table buchung = db.findeTabelle("buchung");
        assertNull(service.spalteHinzufuegen(buchung, "termin_nr", ColumnType.TEXT, "50", false, false));
        String fehler = service.beziehungAnlegen(buchung, termin, "termin_nr", Kardinalitaet.EINS_ZU_N);
        assertNotNull(fehler);
        assertTrue(fehler.contains("VARCHAR(50)"));
        assertTrue(db.getRelationen().isEmpty());
    }

    @Test
    void loeschenUndUmbenennenGesperrtSolangeEinFkDaraufZeigt() throws IOException {
        zweiTabellen();
        Table termin = db.findeTabelle("termin");
        Table buchung = db.findeTabelle("buchung");
        assertNull(service.beziehungAnlegen(buchung, termin, "termin_nr", Kardinalitaet.EINS_ZU_N));
        assertNotNull(service.tabelleLoeschen(termin));
        assertNotNull(service.tabelleUmbenennen(termin, "veranstaltung"));
        assertNotNull(db.findeTabelle("termin"));
        // Nach dem Entfernen der Beziehung geht beides
        assertNull(service.beziehungEntfernen(buchung, "termin_nr"));
        assertNull(service.tabelleUmbenennen(termin, "veranstaltung"));
        assertNotNull(speicher.ladeLayout("kurs").get("veranstaltung"));
        assertNull(service.tabelleLoeschen(termin));
        assertNull(db.findeTabelle("veranstaltung"));
        assertNull(speicher.laden("kurs").findeTabelle("veranstaltung"));
        assertFalse(speicher.ladeLayout("kurs").containsKey("veranstaltung"));
    }

    @Test
    void typAendernNurBeiLeererTabelle() {
        zweiTabellen();
        Table termin = db.findeTabelle("termin");
        assertNull(service.spalteHinzufuegen(termin, "plaetze", ColumnType.TEXT, "5", false, false));
        // leer: Typ ändern geht
        assertNull(service.spalteAendern(termin, 1, "plaetze", ColumnType.INT, "", false, false));
        assertEquals(ColumnType.INT, termin.getSpalten().get(1).getTyp());
        // mit Daten: Typ ändern ist gesperrt, UNIQUE und Name gehen
        assertNull(termin.zeileHinzufuegen(new String[] { "T1", "12" }));
        assertNotNull(service.spalteAendern(termin, 1, "plaetze", ColumnType.TEXT, "5", false, false));
        assertNull(service.spalteAendern(termin, 1, "anzahl_plaetze", ColumnType.INT, "", false, true));
        assertEquals("anzahl_plaetze", termin.getSpalten().get(1).getName());
        assertTrue(termin.getSpalten().get(1).isEindeutig());
        assertEquals("12", termin.getZeilen().get(0)[1]);
    }

    @Test
    void uniqueMitDoppeltenWertenWirdAbgelehnt() {
        zweiTabellen();
        Table termin = db.findeTabelle("termin");
        assertNull(service.spalteHinzufuegen(termin, "ort", ColumnType.TEXT, "20", false, false));
        assertNull(termin.zeileHinzufuegen(new String[] { "T1", "Essen" }));
        assertNull(termin.zeileHinzufuegen(new String[] { "T2", "Essen" }));
        assertNotNull(service.spalteAendern(termin, 1, "ort", ColumnType.TEXT, "20", false, true));
        assertFalse(termin.getSpalten().get(1).isEindeutig());
    }

    // ------------------------------------------------------------------
    // NOT NULL und DEFAULT im selben Formular (Punkt 5)
    // ------------------------------------------------------------------

    @Test
    void neueSpalteMitNotNullUndDefaultFuelltVorhandeneZeilen() throws IOException {
        zweiTabellen();
        Table termin = db.findeTabelle("termin");
        assertNull(termin.zeileHinzufuegen(new String[] { "T1" }));
        // Pflichtfeld ohne Standardwert geht nicht, weil es schon eine Zeile gibt
        String fehler = service.spalteHinzufuegen(termin, "status", ColumnType.TEXT, "20", false, false, true, "");
        assertNotNull(fehler);
        assertTrue(fehler.contains(ErEditorService.WAS_TUN));
        // Mit Standardwert klappt es, und die vorhandene Zeile bekommt den Wert
        assertNull(service.spalteHinzufuegen(termin, "status", ColumnType.TEXT, "20", false, false, true, "offen"));
        Column status = termin.getSpalten().get(1);
        assertTrue(status.isPflicht());
        assertEquals("offen", status.getStandardwert());
        assertEquals("offen", termin.getZeilen().get(0)[1]);
        // Nach dem Neuladen ist alles noch da
        Column geladen = speicher.laden("kurs").findeTabelle("termin").getSpalten().get(1);
        assertTrue(geladen.isPflicht());
        assertEquals("offen", geladen.getStandardwert());
    }

    @Test
    void notNullUndDefaultAendern() {
        zweiTabellen();
        Table termin = db.findeTabelle("termin");
        assertNull(service.spalteHinzufuegen(termin, "plaetze", ColumnType.INT, "", false, false));
        assertNull(termin.zeileHinzufuegen(new String[] { "T1", "" }));
        // Ein leeres Feld: NOT NULL wird abgelehnt, mit Hinweis
        String fehler = service.spalteAendern(termin, 1, "plaetze", ColumnType.INT, "", false, false, true, "");
        assertNotNull(fehler);
        assertTrue(fehler.contains("Zeile 1"));
        assertTrue(fehler.contains(ErEditorService.WAS_TUN));
        assertFalse(termin.getSpalten().get(1).isPflicht());
        // Wert eintragen, dann klappt NOT NULL; DEFAULT wird geprüft (INT braucht eine Zahl)
        assertNull(termin.zelleAendern(0, 1, "20"));
        assertNotNull(service.spalteAendern(termin, 1, "plaetze", ColumnType.INT, "", false, false, true, "viele"));
        assertNull(service.spalteAendern(termin, 1, "plaetze", ColumnType.INT, "", false, false, true, "12"));
        assertTrue(termin.getSpalten().get(1).isPflicht());
        assertEquals("12", termin.getSpalten().get(1).getStandardwert());
    }

    // ------------------------------------------------------------------
    // Meldungen erklären, was man tun kann (Punkt 6)
    // ------------------------------------------------------------------

    @Test
    void meldungenSagenWasManTunKann() {
        zweiTabellen();
        Table termin = db.findeTabelle("termin");
        Table buchung = db.findeTabelle("buchung");
        // Typ ändern bei vorhandenen Daten
        assertNull(service.spalteHinzufuegen(termin, "ort", ColumnType.TEXT, "20", false, false));
        assertNull(termin.zeileHinzufuegen(new String[] { "T1", "Essen" }));
        assertTrue(service.spalteAendern(termin, 1, "ort", ColumnType.INT, "", false, false)
                .contains(ErEditorService.WAS_TUN));
        // RESTRICT beim Löschen und Umbenennen
        assertNull(service.beziehungAnlegen(buchung, termin, "termin_nr", Kardinalitaet.EINS_ZU_N));
        assertTrue(service.tabelleLoeschen(termin).contains(ErEditorService.WAS_TUN));
        assertTrue(service.tabelleUmbenennen(termin, "veranstaltung").contains(ErEditorService.WAS_TUN));
        // Letzter PK
        assertTrue(service.spalteLoeschen(buchung, 0).contains(ErEditorService.WAS_TUN));
    }

    @Test
    void elternMitZusammengesetztemPkWirdMitHinweisAbgelehnt() {
        zweiTabellen();
        Table buchung = db.findeTabelle("buchung");
        Table termin = db.findeTabelle("termin");
        assertNull(service.spalteHinzufuegen(buchung, "person_nr", ColumnType.TEXT, "10", true, false));
        String fehler = service.beziehungAnlegen(termin, buchung, "buchung_nr", Kardinalitaet.EINS_ZU_N);
        assertNotNull(fehler);
        assertTrue(fehler.contains("zusammengesetzt"));
        assertTrue(fehler.contains(ErEditorService.WAS_TUN));
        assertTrue(fehler.contains("Kind-Tabelle"));
        assertTrue(db.getRelationen().isEmpty());
    }
}