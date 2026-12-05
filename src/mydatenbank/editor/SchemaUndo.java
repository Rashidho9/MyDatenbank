package mydatenbank.editor;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.Map;

import mydatenbank.storage.Storage;

/**
 * Rückgängig (Undo) für Änderungen am Aufbau (Schema): Tabellen, Spalten und Beziehungen.
 *
 * Idee "Schnappschuss" (englisch snapshot): Vor jeder Änderung lesen wir alle Dateien der
 * Datenbank (Schema, Daten, Layout) in den Arbeitsspeicher. Hat die Änderung geklappt,
 * kommt dieser Stand auf einen Stapel. Rückgängig schreibt den letzten Stand zurück.
 * Es werden höchstens die letzten 20 Änderungen gemerkt.
 *
 * Bei gefährlichen Änderungen (Tabelle oder Spalte löschen) wird zusätzlich eine
 * Sicherung auf der Festplatte angelegt (Ordner .sicherungen im Datenordner).
 * Diese Klasse kennt keine Fenster und kann deshalb mit JUnit getestet werden.
 */
public class SchemaUndo {

    public static final int MAX_SCHRITTE = 20;

    /** Ein gemerkter Stand: die Dateien vorher und nachher und was geändert wurde. */
    public static final class Schnappschuss {
        private final String datenbank;
        private final Map<String, byte[]> vorher;
        private Map<String, byte[]> nachher;
        private String beschreibung;

        private Schnappschuss(String datenbank, Map<String, byte[]> vorher) {
            this.datenbank = datenbank;
            this.vorher = vorher;
        }

        public String getDatenbank() {
            return datenbank;
        }

        public String getBeschreibung() {
            return beschreibung;
        }
    }

    private final Storage speicher;
    private final Deque<Schnappschuss> stapel = new ArrayDeque<>();
    private Path letzteSicherung = null;

    public SchemaUndo(Storage speicher) {
        this.speicher = speicher;
    }

    /**
     * Merkt sich den Stand VOR einer Änderung.
     * Gibt null zurück, wenn die Dateien nicht gelesen werden konnten (dann gibt es für diese Änderung kein Rückgängig).
     */
    public Schnappschuss vorher(String datenbank) {
        try {
            return new Schnappschuss(datenbank, speicher.dateienLesen(datenbank));
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Wird NACH einer erfolgreichen Änderung aufgerufen.
     * Nur wenn sich wirklich etwas geändert hat, kommt der Schnappschuss auf den Stapel.
     *
     * @param sichern true = zusätzlich eine Sicherung auf der Festplatte (vor dem Löschen)
     * @return true, wenn die Änderung jetzt rückgängig gemacht werden kann
     */
    public boolean nachher(Schnappschuss s, String beschreibung, boolean sichern) {
        if (s == null) {
            return false;
        }
        Map<String, byte[]> jetzt;
        try {
            jetzt = speicher.dateienLesen(s.datenbank);
        } catch (IOException e) {
            return false;
        }
        if (gleich(s.vorher, jetzt)) {
            return false; // nichts geändert, zum Beispiel Abbrechen gedrückt
        }
        if (!stapel.isEmpty() && !stapel.peek().datenbank.equals(s.datenbank)) {
            stapel.clear(); // Rückgängig gilt nur für eine Datenbank
        }
        s.nachher = jetzt;
        s.beschreibung = beschreibung;
        stapel.push(s);
        while (stapel.size() > MAX_SCHRITTE) {
            stapel.removeLast(); // der älteste Schritt fällt weg
        }
        if (sichern) {
            try {
                letzteSicherung = speicher.sicherungSchreiben(s.datenbank, s.vorher);
            } catch (IOException e) {
                letzteSicherung = null; // Rückgängig geht trotzdem, nur die Kopie auf der Festplatte fehlt
            }
        }
        return true;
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

    /** Beschreibung des Schritts, der als Nächstes rückgängig gemacht würde, oder null. */
    public String naechsteBeschreibung() {
        return stapel.isEmpty() ? null : stapel.peek().beschreibung;
    }

    /** Der Ordner der letzten Sicherung auf der Festplatte oder null. */
    public Path getLetzteSicherung() {
        return letzteSicherung;
    }

    /**
     * Prüft, ob seit dem letzten gemerkten Schritt noch etwas anderes geändert wurde,
     * zum Beispiel Daten im Reiter "Daten". Diese Änderungen würden beim Rückgängig auch zurückgesetzt.
     * (Verschobene Kästen im ER-Diagramm zählen nicht.)
     */
    public boolean seitherGeaendert() {
        if (stapel.isEmpty()) {
            return false;
        }
        Schnappschuss s = stapel.peek();
        try {
            return !gleich(s.nachher, speicher.dateienLesen(s.datenbank));
        } catch (IOException e) {
            return true;
        }
    }

    /**
     * Macht die letzte Änderung am Aufbau rückgängig: Die Dateien bekommen den Stand von vorher.
     * Danach muss die Datenbank neu geladen werden.
     *
     * @return die Beschreibung des Schritts oder null, wenn es nichts gab
     */
    public String rueckgaengig() throws IOException {
        if (stapel.isEmpty()) {
            return null;
        }
        Schnappschuss s = stapel.peek();
        speicher.dateienZurueckschreiben(s.datenbank, s.vorher);
        stapel.pop(); // erst nach Erfolg vom Stapel nehmen
        return s.beschreibung;
    }

    /** Vergleicht zwei Stände. Das Layout (Position der Kästen) wird dabei nicht beachtet. */
    private static boolean gleich(Map<String, byte[]> a, Map<String, byte[]> b) {
        for (String name : a.keySet()) {
            if (!name.equals(Storage.LAYOUT_DATEI) && (!b.containsKey(name) || !Arrays.equals(a.get(name), b.get(name)))) {
                return false;
            }
        }
        for (String name : b.keySet()) {
            if (!name.equals(Storage.LAYOUT_DATEI) && !a.containsKey(name)) {
                return false;
            }
        }
        return true;
    }
}