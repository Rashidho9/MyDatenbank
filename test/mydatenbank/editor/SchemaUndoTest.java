package mydatenbank.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Point;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import mydatenbank.model.ColumnType;
import mydatenbank.model.Database;
import mydatenbank.model.Kardinalitaet;
import mydatenbank.model.Table;
import mydatenbank.storage.Storage;

/**
 * Tests für Rückgängig bei Änderungen am Aufbau (Schnappschüsse).
 * Alles passiert in einem Temp-Ordner (@TempDir), deine echten Daten bleiben unberührt.
 */
class SchemaUndoTest {

    @TempDir
    Path ordner;

    private Storage speicher;
    private SchemaUndo undo;
    private ErEditorService service;

    @BeforeEach
    void vorbereiten() throws IOException {
        speicher = new Storage(ordner);
        speicher.datenbankAnlegen("schule");
        undo = new SchemaUndo(speicher);
        service = new ErEditorService(speicher, speicher.laden("schule"), undo);
    }

    /** Nach einem Rückgängig muss die Datenbank neu geladen werden (wie im Hauptfenster). */
    private void neuLaden() throws IOException {
        service = new ErEditorService(speicher, speicher.laden("schule"), undo);
    }

    @Test
    void neueTabelleRueckgaengigMachen() throws IOException {
        assertNull(service.tabelleAnlegen("kurs", "kurs_id", ColumnType.TEXT, "10", new Point(40, 40)));
        assertTrue(undo.kannRueckgaengig());
        assertEquals("Tabelle 'kurs' anlegen", undo.naechsteBeschreibung());
        assertEquals("Tabelle 'kurs' anlegen", undo.rueckgaengig());
        assertNull(speicher.laden("schule").findeTabelle("kurs"));
        assertFalse(undo.kannRueckgaengig());
        assertNull(undo.rueckgaengig()); // nichts mehr da
    }

    @Test
    void geloeschteTabelleKommtMitDatenZurueckUndWirdGesichert() throws IOException {
        assertNull(service.tabelleAnlegen("kurs", "kurs_id", ColumnType.TEXT, "10", new Point(120, 80)));
        Table kurs = service.getDatenbank().findeTabelle("kurs");
        assertNull(service.spalteHinzufuegen(kurs, "titel", ColumnType.TEXT, "50", false, false));
        assertNull(kurs.zeileHinzufuegen(new String[] { "K01", "Java" }));
        speicher.tabelleSpeichern("schule", kurs);

        assertNull(service.tabelleLoeschen(kurs));
        assertNull(speicher.laden("schule").findeTabelle("kurs"));
        assertEquals(1, speicher.sicherungen("schule").size()); // Sicherung vor dem Löschen
        assertTrue(Files.exists(speicher.sicherungen("schule").get(0).resolve("kurs.data.csv")));

        assertEquals("Tabelle 'kurs' löschen", undo.rueckgaengig());
        Table zurueck = speicher.laden("schule").findeTabelle("kurs");
        assertNotNull(zurueck);
        assertEquals(1, zurueck.anzahlZeilen());
        assertEquals("Java", zurueck.getZeilen().get(0)[1]);
        assertEquals(new Point(120, 80), speicher.ladeLayout("schule").get("kurs"));
        // Der Sicherungs-Ordner ist keine Datenbank
        assertEquals(1, speicher.datenbankNamen().size());
    }

    @Test
    void fehlgeschlageneAenderungWirdNichtGemerkt() {
        assertNotNull(service.tabelleAnlegen("1falsch", "id", ColumnType.TEXT, "10", null));
        assertFalse(undo.kannRueckgaengig());
    }

    @Test
    void mehrereSchritteInUmgekehrterReihenfolge() throws IOException {
        assertNull(service.tabelleAnlegen("kurs", "kurs_id", ColumnType.TEXT, "10", null));
        assertNull(service.tabelleAnlegen("termin", "termin_id", ColumnType.TEXT, "10", null));
        Database db = service.getDatenbank();
        assertNull(service.beziehungAnlegen(db.findeTabelle("termin"), db.findeTabelle("kurs"), "kurs_id",
                Kardinalitaet.EINS_ZU_N));
        assertEquals(3, undo.anzahl());

        undo.rueckgaengig(); // Beziehung weg, Spalte kurs_id auch
        Database geladen = speicher.laden("schule");
        assertTrue(geladen.getRelationen().isEmpty());
        assertEquals(1, geladen.findeTabelle("termin").getSpalten().size());

        undo.rueckgaengig(); // termin weg
        assertNull(speicher.laden("schule").findeTabelle("termin"));
        assertNotNull(speicher.laden("schule").findeTabelle("kurs"));
    }

    @Test
    void hoechstensZwanzigSchritte() {
        for (int i = 0; i < SchemaUndo.MAX_SCHRITTE + 5; i++) {
            assertNull(service.tabelleAnlegen("t" + i, "id", ColumnType.TEXT, "10", null));
        }
        assertEquals(SchemaUndo.MAX_SCHRITTE, undo.anzahl());
    }

    @Test
    void merktWennSeitherDatenGeaendertWurden() throws IOException {
        assertNull(service.tabelleAnlegen("kurs", "kurs_id", ColumnType.TEXT, "10", new Point(10, 10)));
        assertFalse(undo.seitherGeaendert());
        // Nur ein Kasten verschoben: zählt nicht
        speicher.speichereLayout("schule", java.util.Map.of("kurs", new Point(300, 300)));
        assertFalse(undo.seitherGeaendert());
        // Eine Zeile im Reiter "Daten": zählt
        Table kurs = service.getDatenbank().findeTabelle("kurs");
        assertNull(kurs.zeileHinzufuegen(new String[] { "K01" }));
        speicher.tabelleSpeichern("schule", kurs);
        assertTrue(undo.seitherGeaendert());
    }

    @Test
    void umbenennenNurGrossKleinschreibungRueckgaengig() throws IOException {
        assertNull(service.tabelleAnlegen("kurs", "kurs_id", ColumnType.TEXT, "10", null));
        neuLaden();
        Table kurs = service.getDatenbank().findeTabelle("kurs");
        assertNull(service.tabelleUmbenennen(kurs, "Kurs"));
        assertNotNull(speicher.laden("schule").findeTabelle("Kurs"));
        undo.rueckgaengig();
        Database geladen = speicher.laden("schule");
        assertEquals(1, geladen.getTabellen().size());
        assertEquals("kurs", geladen.getTabellen().get(0).getName()); // auch die Schreibweise stimmt wieder
    }
}