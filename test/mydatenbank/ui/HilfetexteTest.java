package mydatenbank.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.Kardinalitaet;

/** Tests für die Erklärungen (Tooltips), die Hinweiszeile und die Einführung. Ohne Fenster. */
class HilfetexteTest {

    @Test
    void jederFachbegriffIstEinKurzerSatz() {
        String[] begriffe = { Hilfetexte.PK, Hilfetexte.FK, Hilfetexte.UNIQUE, Hilfetexte.NOT_NULL, Hilfetexte.DEFAULT,
                Hilfetexte.EINS_ZU_N, Hilfetexte.EINS_ZU_EINS, Hilfetexte.LAENGE, Hilfetexte.KIND, Hilfetexte.ELTERN };
        for (String b : begriffe) {
            assertTrue(b.endsWith("."), b);
            assertTrue(b.length() < 200, b);
        }
        for (ColumnType t : ColumnType.values()) {
            assertTrue(Hilfetexte.typ(t).startsWith(t.name()), t.name());
        }
    }

    @Test
    void spaltenTooltipErklaertPkUndFk() {
        Column c = new Column("kurs_id", ColumnType.TEXT, 10, true, true, false);
        c.setFremdschluessel("kurs", "kurs_id", Kardinalitaet.EINS_ZU_N);
        String tip = Hilfetexte.spaltenTooltip(c);
        assertTrue(tip.startsWith("<html>"));
        assertTrue(tip.contains("Primärschlüssel"));
        assertTrue(tip.contains("Fremdschlüssel"));
        assertTrue(tip.contains("kurs.kurs_id"));
        assertTrue(tip.contains("1:n"));
    }

    @Test
    void hinweisZeilePasstZurLage() {
        assertTrue(Hilfetexte.hinweisZeile(false, false, null, null, false, false).contains("Datenbank"));
        assertTrue(Hilfetexte.hinweisZeile(true, false, null, null, false, false).contains("Neue Tabelle"));
        assertTrue(Hilfetexte.hinweisZeile(true, true, "kurs", null, false, false).contains("'kurs' ausgewählt"));
        assertTrue(Hilfetexte.hinweisZeile(true, true, null, null, true, false).contains("Kind-Tabelle"));
        assertTrue(Hilfetexte.hinweisZeile(true, true, null, "termin", false, false).contains("Eltern-Tabelle"));
        assertTrue(Hilfetexte.hinweisZeile(true, true, null, null, false, true).contains("Strg+Z"));
        assertFalse(Hilfetexte.hinweisZeile(true, true, null, "termin", false, true).contains("Strg+Z"));
    }

    @Test
    void einfuehrungHatDreiBisFuenfSeiten() {
        assertTrue(Hilfetexte.EINFUEHRUNG.length >= 3 && Hilfetexte.EINFUEHRUNG.length <= 5);
        for (String[] seite : Hilfetexte.EINFUEHRUNG) {
            assertEquals(2, seite.length);
            assertFalse(seite[0].isEmpty());
            assertFalse(seite[1].isEmpty());
        }
    }
}