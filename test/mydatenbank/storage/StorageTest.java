package mydatenbank.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Point;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.Database;
import mydatenbank.model.Table;

/**
 * Tests für Speichern, Laden und sicheres Umbenennen.
 * JUnit legt mit @TempDir einen leeren Temp-Ordner an, deine echten Daten bleiben unberührt.
 */
class StorageTest {

    @TempDir
    Path ordner;

    private Storage speicher;
    private Table kunde;

    @BeforeEach
    void vorbereiten() throws IOException {
        speicher = new Storage(ordner);
        speicher.datenbankAnlegen("shop");
        kunde = new Table("kunde");
        kunde.getSpalten().add(new Column("id", ColumnType.INT, 0, true, true, false));
        Column name = new Column("name", ColumnType.TEXT, 50, false, true, false);
        kunde.getSpalten().add(name);
        Column land = new Column("land", ColumnType.TEXT, 20, false, false, false);
        land.setStandardwert("DE");
        land.setEindeutig(true);
        kunde.getSpalten().add(land);
        assertNull(kunde.zeileHinzufuegen(new String[] { "1", "Anna; \"die Erste\"", "AT" }));
        assertNull(kunde.zeileHinzufuegen(new String[] { "2", "Bob", "" }));
        speicher.tabelleSpeichern("shop", kunde);
    }

    @Test
    void speichernUndLadenErgibtDieselbenDaten() throws IOException {
        Database db = speicher.laden("shop");
        Table t = db.findeTabelle("kunde");
        assertNotNull(t);
        assertEquals(2, t.anzahlZeilen());
        assertEquals("Anna; \"die Erste\"", t.getZeilen().get(0)[1]); // Semikolon und Anführungszeichen bleiben
        assertEquals("DE", t.getSpalten().get(2).getStandardwert());
        assertTrue(t.getSpalten().get(2).isEindeutig());
        assertTrue(t.getSpalten().get(0).isPrimaerSchluessel());
        assertTrue(speicher.getLadeHinweise().isEmpty());
    }

    @Test
    void umbenennenSpeichertNeuUndLoeschtAlt() throws IOException {
        Map<String, Point> layout = new HashMap<>();
        layout.put("kunde", new Point(100, 200));
        speicher.speichereLayout("shop", layout);

        speicher.tabelleUmbenennen("shop", kunde, "kunden");

        Path db = ordner.resolve("shop");
        assertEquals("kunden", kunde.getName());
        assertTrue(Files.exists(db.resolve("kunden.schema.csv")));
        assertTrue(Files.exists(db.resolve("kunden.data.csv")));
        assertFalse(Files.exists(db.resolve("kunde.schema.csv")));
        assertFalse(Files.exists(db.resolve("kunde.data.csv")));
        // Die Position im ER-Diagramm wurde mitgenommen
        Map<String, Point> neu = speicher.ladeLayout("shop");
        assertEquals(new Point(100, 200), neu.get("kunden"));
        assertFalse(neu.containsKey("kunde"));
        // Nach dem Laden ist alles unter dem neuen Namen da
        Database geladen = speicher.laden("shop");
        assertEquals(1, geladen.getTabellen().size());
        assertEquals(2, geladen.findeTabelle("kunden").anzahlZeilen());
    }

    @Test
    void umbenennenNurGrossKleinschreibung() throws IOException {
        speicher.tabelleUmbenennen("shop", kunde, "Kunde");
        Database geladen = speicher.laden("shop");
        assertEquals(1, geladen.getTabellen().size());
        assertEquals("Kunde", geladen.getTabellen().get(0).getName());
        assertEquals(2, geladen.getTabellen().get(0).anzahlZeilen());
    }

    @Test
    void fehlerBeimUmbenennenBehaeltDieAltenDateien() throws IOException {
        Path db = ordner.resolve("shop");
        // Ein Ordner mit dem Namen der Hilfsdatei lässt das Speichern der Daten scheitern
        Files.createDirectories(db.resolve("neu.data.csv.tmp"));

        assertThrows(IOException.class, () -> speicher.tabelleUmbenennen("shop", kunde, "neu"));

        assertEquals("kunde", kunde.getName()); // alter Name zurück
        assertTrue(Files.exists(db.resolve("kunde.schema.csv")));
        assertTrue(Files.exists(db.resolve("kunde.data.csv")));
        assertFalse(Files.exists(db.resolve("neu.schema.csv"))); // halbe neue Datei wurde entfernt
        assertEquals(2, speicher.laden("shop").findeTabelle("kunde").anzahlZeilen());
    }

    @Test
    void ladenMeldetZeilenMitZuVielenWerten() throws IOException {
        Path datei = ordner.resolve("shop").resolve("kunde.data.csv");
        String text = "id;name;land\r\n1;Anna;AT;zu viel\r\n";
        Files.write(datei, text.getBytes(StandardCharsets.UTF_8));
        speicher.laden("shop");
        assertEquals(1, speicher.getLadeHinweise().size());
        assertTrue(speicher.getLadeHinweise().get(0).contains("überzähligen"));
    }
}
