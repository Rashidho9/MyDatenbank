package mydatenbank.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Tests für die Prüfung beim Öffnen einer Datenbank. Die Zeilen werden absichtlich ohne Prüfung eingefügt. */
class DatenPruefungTest {

    private static boolean enthaelt(List<String> probleme, String text) {
        for (String p : probleme) {
            if (p.contains(text)) {
                return true;
            }
        }
        return false;
    }

    @Test
    void saubereDatenbankHatKeineProbleme() {
        Database db = new Database("ok");
        Table t = new Table("kunde");
        t.getSpalten().add(new Column("id", ColumnType.INT, 0, true, true, false));
        db.tabelleHinzufuegen(t);
        t.getZeilen().add(new String[] { "1" });
        t.getZeilen().add(new String[] { "2" });
        assertTrue(DatenPruefung.pruefe(db).isEmpty());
    }

    @Test
    void findetKaputteZeilen() {
        Database db = new Database("kaputt");
        Table t = new Table("kunde");
        t.getSpalten().add(new Column("id", ColumnType.INT, 0, true, true, false));
        t.getSpalten().add(new Column("name", ColumnType.TEXT, 50, false, true, false));
        Column mail = new Column("email", ColumnType.TEXT, 50, false, false, false);
        mail.setEindeutig(true);
        t.getSpalten().add(mail);
        db.tabelleHinzufuegen(t);
        // direkt in die Liste, so wie es eine von Hand geänderte CSV-Datei machen würde
        t.getZeilen().add(new String[] { "1", "Anna", "a@x.de" });
        t.getZeilen().add(new String[] { "1", "Bob", "a@x.de" });  // PK doppelt, UNIQUE doppelt
        t.getZeilen().add(new String[] { "abc", "", "" });         // keine Zahl, Pflichtfeld leer

        List<String> probleme = DatenPruefung.pruefe(db);
        assertTrue(enthaelt(probleme, "Primärschlüssel id = 1"), probleme.toString());
        assertTrue(enthaelt(probleme, "(UNIQUE)"), probleme.toString());
        assertTrue(enthaelt(probleme, "keine ganze Zahl"), probleme.toString());
        assertTrue(enthaelt(probleme, "Pflichtfeld (NOT NULL)"), probleme.toString());
        assertEquals(3, t.anzahlZeilen()); // die Prüfung löscht nichts
    }

    @Test
    void findetFehlendeZieltabelleUndUnbekannteWerte() {
        Database db = new Database("fk");
        Table kunde = new Table("kunde");
        kunde.getSpalten().add(new Column("id", ColumnType.INT, 0, true, true, false));
        Table bestellung = new Table("bestellung");
        bestellung.getSpalten().add(new Column("nr", ColumnType.INT, 0, true, true, false));
        Column kundeId = new Column("kunde_id", ColumnType.INT, 0, false, false, false);
        kundeId.setFremdschluessel("kunde", "id");
        bestellung.getSpalten().add(kundeId);
        Column lieferant = new Column("lieferant_id", ColumnType.INT, 0, false, false, false);
        lieferant.setFremdschluessel("lieferant", "id"); // diese Tabelle gibt es nicht
        bestellung.getSpalten().add(lieferant);
        db.tabelleHinzufuegen(kunde);
        db.tabelleHinzufuegen(bestellung);
        kunde.getZeilen().add(new String[] { "1" });
        bestellung.getZeilen().add(new String[] { "10", "1", "" });
        bestellung.getZeilen().add(new String[] { "11", "7", "" }); // Kunde 7 gibt es nicht

        List<String> probleme = DatenPruefung.pruefe(db);
        assertTrue(enthaelt(probleme, "Die Zieltabelle 'lieferant' gibt es nicht"), probleme.toString());
        assertTrue(enthaelt(probleme, "Den Wert '7' gibt es in der Zieltabelle nicht"), probleme.toString());
        assertEquals(2, probleme.size(), probleme.toString());
    }
}
