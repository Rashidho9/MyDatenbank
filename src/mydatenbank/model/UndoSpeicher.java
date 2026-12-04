package mydatenbank.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

/**
 * Ein einfaches Rückgängig (Undo) für Datenänderungen.
 * Idee: Vor jeder Änderung (Zelle ändern, Zeile hinzufügen, Zeilen löschen) merken wir uns
 * eine Kopie aller Zeilen der Tabelle. Beim Rückgängig setzen wir diese Kopie wieder ein.
 * Es werden höchstens die letzten 20 Änderungen gemerkt (Stapel, englisch: stack).
 */
public class UndoSpeicher {

    public static final int MAX_SCHRITTE = 20;

    /** Ein gemerkter Zustand: welche Tabelle, ihre Zeilen vorher und was geändert wurde. */
    private static class Eintrag {
        final Table tabelle;
        final List<String[]> zeilenVorher;
        final int spaltenAnzahl;
        final String beschreibung;

        Eintrag(Table tabelle, List<String[]> zeilenVorher, String beschreibung) {
            this.tabelle = tabelle;
            this.zeilenVorher = zeilenVorher;
            this.spaltenAnzahl = tabelle.getSpalten().size();
            this.beschreibung = beschreibung;
        }
    }

    private final Deque<Eintrag> stapel = new ArrayDeque<>();
    private String letzteBeschreibung = null;

    /** Macht eine tiefe Kopie (deep copy) aller Zeilen. So ändert eine spätere Änderung die Kopie nicht. */
    public static List<String[]> kopiereZeilen(Table t) {
        List<String[]> kopie = new ArrayList<>();
        for (String[] z : t.getZeilen()) {
            kopie.add(z.clone());
        }
        return kopie;
    }

    /**
     * Merkt sich den Zustand VOR einer erfolgreichen Änderung.
     *
     * @param zeilenVorher Kopie der Zeilen (mit kopiereZeilen gemacht, bevor geändert wurde)
     */
    public void merken(Table t, List<String[]> zeilenVorher, String beschreibung) {
        if (t == null || zeilenVorher == null) {
            return;
        }
        stapel.push(new Eintrag(t, zeilenVorher, beschreibung));
        while (stapel.size() > MAX_SCHRITTE) {
            stapel.removeLast(); // die älteste Änderung fällt weg
        }
    }

    public boolean kannRueckgaengig() {
        return !stapel.isEmpty();
    }

    /** Anzahl der gemerkten Schritte. */
    public int anzahl() {
        return stapel.size();
    }

    /** Vergisst alles (zum Beispiel beim Öffnen einer anderen Datenbank). */
    public void leeren() {
        stapel.clear();
    }

    /** Vergisst alle Schritte einer Tabelle (zum Beispiel nach dem Ändern der Spalten). */
    public void tabelleVergessen(Table t) {
        Iterator<Eintrag> it = stapel.iterator();
        while (it.hasNext()) {
            if (it.next().tabelle == t) {
                it.remove();
            }
        }
    }

    /** Beschreibung des letzten erfolgreichen Rückgängig-Schritts, zum Beispiel "Zelle geändert". */
    public String getLetzteBeschreibung() {
        return letzteBeschreibung;
    }

    /**
     * Macht die letzte Änderung rückgängig.
     * Danach wird geprüft, ob alle Fremdschlüssel noch stimmen. Würde das Rückgängig
     * neue Fehler erzeugen (zum Beispiel eine Elternzeile fehlt dann), wird nichts geändert.
     *
     * @return die geänderte Tabelle (muss danach gespeichert werden) oder null, wenn nichts ging
     * @throws IllegalStateException mit deutscher Meldung, wenn das Rückgängig nicht erlaubt ist
     */
    public Table rueckgaengig(Database db) {
        letzteBeschreibung = null;
        if (stapel.isEmpty()) {
            return null;
        }
        Eintrag e = stapel.pop();
        Table t = e.tabelle;
        if (db == null || !db.getTabellen().contains(t) || t.getSpalten().size() != e.spaltenAnzahl) {
            throw new IllegalStateException("Die Änderung \"" + e.beschreibung + "\" kann nicht mehr rückgängig "
                    + "gemacht werden, weil die Tabelle inzwischen gelöscht oder ihre Spalten geändert wurden.");
        }
        int fehlerVorher = DatenPruefung.pruefe(db).size();
        List<String[]> jetzt = kopiereZeilen(t);
        t.getZeilen().clear();
        t.getZeilen().addAll(kopiereZeilen(e.zeilenVorher));
        if (DatenPruefung.pruefe(db).size() > fehlerVorher) {
            // Zurück: Rückgängig hätte die Daten kaputt gemacht
            t.getZeilen().clear();
            t.getZeilen().addAll(jetzt);
            throw new IllegalStateException("Die Änderung \"" + e.beschreibung + "\" in der Tabelle '" + t.getName()
                    + "' kann nicht rückgängig gemacht werden: Andere Zeilen (Fremdschlüssel) brauchen den "
                    + "aktuellen Stand. Es wurde nichts geändert.");
        }
        letzteBeschreibung = e.beschreibung;
        return t;
    }

    private static List<String[]> kopiereZeilen(List<String[]> quelle) {
        List<String[]> kopie = new ArrayList<>();
        for (String[] z : quelle) {
            kopie.add(z.clone());
        }
        return kopie;
    }
}
