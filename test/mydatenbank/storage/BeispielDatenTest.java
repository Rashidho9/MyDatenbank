package mydatenbank.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import mydatenbank.model.Column;
import mydatenbank.model.DatenPruefung;
import mydatenbank.model.Database;
import mydatenbank.model.Table;

/**
 * Tests für die Beispieldatenbank mit einem Klick (kurs, person, termin, buchung).
 * Alles passiert in einem Temp-Ordner (@TempDir), deine echten Daten bleiben unberührt.
 */
class BeispielDatenTest {

    @TempDir
    Path ordner;

    private Storage speicher;

    @BeforeEach
    void vorbereiten() {
        speicher = new Storage(ordner);
    }

    @Test
    void kursBeispielHatVierTabellenMitJeZehnZeilenUndBeziehungen() throws IOException {
        String name = BeispielDaten.kursBeispielAnlegen(speicher);
        assertEquals(BeispielDaten.KURS_NAME, name);
        Database db = speicher.laden(name);
        assertEquals(4, db.getTabellen().size());
        for (String t : new String[] { "kurs", "person", "termin", "buchung" }) {
            assertNotNull(db.findeTabelle(t), t);
            assertEquals(10, db.findeTabelle(t).anzahlZeilen(), t);
        }
        // PKs sind VARCHAR(10)
        assertEquals("VARCHAR(10)", db.findeTabelle("kurs").getSpalten().get(0).typAnzeige());
        // buchung: zusammengesetzter PK, beide Spalten sind auch FK
        Table buchung = db.findeTabelle("buchung");
        for (Column c : buchung.getSpalten()) {
            assertTrue(c.isPrimaerSchluessel(), c.getName());
            assertTrue(c.hatFremdschluessel(), c.getName());
        }
        assertEquals("kurs", db.findeTabelle("termin").getSpalten().get(1).getFkTabelle());
        assertEquals(3, db.getRelationen().size());
        assertTrue(DatenPruefung.pruefe(db).isEmpty(), "keine Fehler in den Beispieldaten");
        // Jede Tabelle hat einen Platz im ER-Diagramm
        assertEquals(4, speicher.ladeLayout(name).size());
    }

    @Test
    void vorhandeneDatenbankWirdNichtUeberschrieben() throws IOException {
        speicher.datenbankAnlegen("kursbeispiel"); // gleicher Name, andere Schreibweise
        String name = BeispielDaten.kursBeispielAnlegen(speicher);
        assertEquals(BeispielDaten.KURS_NAME + "_2", name);
        assertTrue(speicher.laden("kursbeispiel").getTabellen().isEmpty(), "die alte Datenbank bleibt leer");
        assertEquals(BeispielDaten.KURS_NAME + "_3", BeispielDaten.kursBeispielAnlegen(speicher));
    }
}