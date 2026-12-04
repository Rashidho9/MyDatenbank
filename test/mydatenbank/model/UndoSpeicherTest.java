package mydatenbank.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Tests für das einfache Rückgängig (Undo). */
class UndoSpeicherTest {

    private Database db;
    private Table kunde;
    private UndoSpeicher undo;

    @BeforeEach
    void vorbereiten() {
        db = new Database("shop");
        kunde = new Table("kunde");
        kunde.getSpalten().add(new Column("id", ColumnType.INT, 0, true, true, false));
        kunde.getSpalten().add(new Column("name", ColumnType.TEXT, 50, false, false, false));
        db.tabelleHinzufuegen(kunde);
        assertNull(kunde.zeileHinzufuegen(new String[] { "1", "Anna" }));
        undo = new UndoSpeicher();
    }

    @Test
    void zelleAendernRueckgaengig() {
        List<String[]> vorher = UndoSpeicher.kopiereZeilen(kunde);
        assertNull(kunde.zelleAendern(0, 1, "Anne"));
        undo.merken(kunde, vorher, "Zelle geändert");
        assertSame(kunde, undo.rueckgaengig(db));
        assertEquals("Anna", kunde.getZeilen().get(0)[1]);
        assertFalse(undo.kannRueckgaengig());
    }

    @Test
    void zeileHinzufuegenUndLoeschenRueckgaengig() {
        List<String[]> vorher = UndoSpeicher.kopiereZeilen(kunde);
        assertNull(kunde.zeileHinzufuegen(new String[] { "2", "Bob" }));
        undo.merken(kunde, vorher, "Zeile hinzugefügt");
        vorher = UndoSpeicher.kopiereZeilen(kunde);
        assertNull(kunde.zeilenLoeschen(List.of(0, 1)));
        undo.merken(kunde, vorher, "2 Zeilen gelöscht");

        undo.rueckgaengig(db); // Löschen zurück
        assertEquals(2, kunde.anzahlZeilen());
        undo.rueckgaengig(db); // Hinzufügen zurück
        assertEquals(1, kunde.anzahlZeilen());
        assertEquals("1", kunde.getZeilen().get(0)[0]);
    }

    @Test
    void merktSichHoechstens20Schritte() {
        for (int i = 0; i < 25; i++) {
            undo.merken(kunde, UndoSpeicher.kopiereZeilen(kunde), "Schritt " + i);
        }
        assertEquals(UndoSpeicher.MAX_SCHRITTE, undo.anzahl());
    }

    @Test
    void rueckgaengigWirdAbgelehntWennKindzeileDenWertBraucht() {
        Table bestellung = new Table("bestellung");
        bestellung.getSpalten().add(new Column("nr", ColumnType.INT, 0, true, true, true));
        bestellung.getSpalten().add(new Column("kunde_id", ColumnType.INT, 0, false, false, false));
        db.tabelleHinzufuegen(bestellung);
        assertNull(db.fremdschluesselSetzen(bestellung, bestellung.getSpalten().get(1), "kunde", "id",
                Kardinalitaet.EINS_ZU_N));

        List<String[]> vorher = UndoSpeicher.kopiereZeilen(kunde);
        assertNull(kunde.zeileHinzufuegen(new String[] { "2", "Bob" }));
        undo.merken(kunde, vorher, "Zeile hinzugefügt");
        assertNull(bestellung.zeileHinzufuegen(new String[] { "", "2" })); // Bestellung von Kunde 2

        // Kunde 2 entfernen würde die Bestellung kaputt machen -> abgelehnt
        assertThrows(IllegalStateException.class, () -> undo.rueckgaengig(db));
        assertEquals(2, kunde.anzahlZeilen());
    }

    @Test
    void rueckgaengigNachSpaltenAenderungWirdAbgelehnt() {
        undo.merken(kunde, UndoSpeicher.kopiereZeilen(kunde), "Zelle geändert");
        assertNull(kunde.spalteHinzufuegen(new Column("stadt", ColumnType.TEXT, 30, false, false, false)));
        assertThrows(IllegalStateException.class, () -> undo.rueckgaengig(db));
        assertEquals(3, kunde.getZeilen().get(0).length); // Daten unverändert
    }
}
