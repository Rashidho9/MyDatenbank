package mydatenbank.editor;

import java.awt.Point;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.Database;
import mydatenbank.model.Kardinalitaet;
import mydatenbank.model.Relation;
import mydatenbank.model.Table;
import mydatenbank.storage.Storage;

/**
 * Die Logik des grafischen ER-Editors (ohne Fenster und Maus).
 * Idee "Forward Engineering": Der Benutzer zeichnet im ER-Diagramm, und diese Klasse
 * legt die echten Tabellen, Spalten und Fremdschlüssel an und speichert sie sofort.
 *
 * Alle Methoden geben bei einem Fehler eine deutsche Meldung zurück und bei Erfolg null
 * (so wie die Klassen im Paket model). Bei einem Fehler wird nichts geändert.
 * Weil hier keine Swing-Klassen vorkommen, kann man alles mit JUnit testen.
 */
public class ErEditorService {

    private final Storage speicher;
    private final Database datenbank;

    public ErEditorService(Storage speicher, Database datenbank) {
        this.speicher = speicher;
        this.datenbank = datenbank;
    }

    public Database getDatenbank() {
        return datenbank;
    }

    // ------------------------------------------------------------------
    // Tabellen (Entitäten)
    // ------------------------------------------------------------------

    /**
     * Legt eine neue Tabelle mit genau einer Primärschlüssel-Spalte an
     * und merkt sich die Position im ER-Diagramm.
     *
     * @param laenge bei TEXT die Länge (zum Beispiel "10" für VARCHAR(10)), bei DECIMAL "8,2"
     */
    public String tabelleAnlegen(String name, String pkName, ColumnType pkTyp, String laenge, Point position) {
        name = sauber(name);
        Column pk = new Column(sauber(pkName), pkTyp, 0, true, true, false); // PK ist immer Pflicht
        String fehler = pk.setzeLaengeOderDecimal(laenge);
        if (fehler != null) {
            return fehler;
        }
        List<Column> spalten = new ArrayList<>();
        spalten.add(pk);
        fehler = Table.pruefeSpalten(spalten); // Name, Länge usw. mit den Regeln aus Table prüfen
        if (fehler != null) {
            return fehler;
        }
        Table neu = new Table(name);
        neu.getSpalten().add(pk);
        fehler = datenbank.tabelleHinzufuegen(neu); // prüft Tabellenname und doppelte Namen
        if (fehler != null) {
            return fehler;
        }
        try {
            speicher.tabelleSpeichern(datenbank.getName(), neu);
            if (position != null) {
                Map<String, Point> layout = speicher.ladeLayout(datenbank.getName());
                layout.put(neu.getName(), new Point(position));
                speicher.speichereLayout(datenbank.getName(), layout);
            }
        } catch (IOException e) {
            datenbank.tabelleEntfernen(neu); // zurück: die Tabelle gibt es dann nicht
            return "Die Tabelle konnte nicht gespeichert werden:\n" + e.getMessage();
        }
        return null;
    }

    /** Benennt eine Tabelle sicher um (Storage.tabelleUmbenennen). Gesperrt, wenn ein Fremdschlüssel darauf zeigt. */
    public String tabelleUmbenennen(Table t, String neuerName) {
        neuerName = sauber(neuerName);
        if (neuerName.equals(t.getName())) {
            return null; // nichts zu tun
        }
        String fehler = Table.pruefeName(neuerName, "Tabellenname");
        if (fehler != null) {
            return fehler;
        }
        Table vorhanden = datenbank.findeTabelle(neuerName);
        if (vorhanden != null && vorhanden != t) {
            return "Eine Tabelle '" + neuerName + "' gibt es schon.";
        }
        fehler = pruefeUmbenennen(t);
        if (fehler != null) {
            return fehler;
        }
        try {
            // Erst neu speichern, dann alte Dateien löschen, Position im Diagramm mitnehmen
            speicher.tabelleUmbenennen(datenbank.getName(), t, neuerName);
        } catch (IOException e) {
            return "Das Umbenennen hat nicht geklappt:\n" + e.getMessage();
        }
        return null;
    }

    /** Prüft vor dem Umbenennen, ob ein Fremdschlüssel auf die Tabelle zeigt. Meldung oder null. */
    public String pruefeUmbenennen(Table t) {
        List<Relation> benutzt = datenbank.relationenZu(t.getName(), null);
        if (!benutzt.isEmpty()) {
            return "Die Tabelle '" + t.getName() + "' wird von einem Fremdschlüssel benutzt (" + benutzt.get(0)
                    + ").\nEntferne zuerst die Beziehung (Rechtsklick auf die Kind-Tabelle > Beziehung entfernen...).";
        }
        return null;
    }

    /** Prüft vor dem Löschen die Regel RESTRICT: Zeigt eine andere Tabelle auf diese? Meldung oder null. */
    public String pruefeLoeschen(Table t) {
        for (Relation r : datenbank.relationenZu(t.getName(), null)) {
            if (!r.getVonTabelle().equalsIgnoreCase(t.getName())) {
                return "Die Tabelle '" + t.getName() + "' kann nicht gelöscht werden (RESTRICT): Die Tabelle '"
                        + r.getVonTabelle() + "' hat einen Fremdschlüssel darauf (" + r + ").\n"
                        + "Entferne zuerst diese Beziehung (Rechtsklick auf '" + r.getVonTabelle()
                        + "' > Beziehung entfernen...).";
            }
        }
        return null;
    }

    /** Löscht eine Tabelle. Gesperrt (RESTRICT), wenn eine andere Tabelle einen Fremdschlüssel darauf hat. */
    public String tabelleLoeschen(Table t) {
        String fehler = pruefeLoeschen(t);
        if (fehler != null) {
            return fehler;
        }
        try {
            speicher.tabelleLoeschen(datenbank.getName(), t.getName());
            Map<String, Point> layout = speicher.ladeLayout(datenbank.getName());
            if (layout.remove(t.getName()) != null) {
                speicher.speichereLayout(datenbank.getName(), layout);
            }
        } catch (IOException e) {
            return "Das Löschen hat nicht geklappt:\n" + e.getMessage();
        }
        datenbank.tabelleEntfernen(t);
        return null;
    }

    // ------------------------------------------------------------------
    // Spalten (Attribute)
    // ------------------------------------------------------------------

    /** Fügt eine Spalte hinzu. Die Regeln (Name, doppelt, Daten vorhanden) prüft Table.spalteHinzufuegen. */
    public String spalteHinzufuegen(Table t, String name, ColumnType typ, String laenge, boolean pk, boolean unique) {
        Column neu = new Column(sauber(name), typ, 0, pk, pk, false);
        String fehler = neu.setzeLaengeOderDecimal(laenge);
        if (fehler != null) {
            return fehler;
        }
        neu.setEindeutig(unique && !pk); // ein PK ist sowieso eindeutig
        fehler = t.spalteHinzufuegen(neu);
        if (fehler != null) {
            return fehler;
        }
        return speichern(t);
    }

    /**
     * Ändert eine Spalte: Name, Typ, PK und UNIQUE.
     * Typ und PK dürfen nur geändert werden, solange die Tabelle noch keine Zeilen hat
     * (sonst müssten vorhandene Werte umgewandelt werden).
     */
    public String spalteAendern(Table t, int nr, String name, ColumnType typ, String laenge, boolean pk, boolean unique) {
        if (nr < 0 || nr >= t.getSpalten().size()) {
            return "Diese Spalte gibt es nicht.";
        }
        Column alt = t.getSpalten().get(nr);
        name = sauber(name);
        // Pflicht: ein PK ist immer Pflicht; wird der PK entfernt, ist die Spalte danach freiwillig
        boolean pflicht = pk || (!alt.isPrimaerSchluessel() && alt.isPflicht());
        boolean auto = alt.isAutoZaehler() && pk && typ == ColumnType.INT;
        Column neu = new Column(name, typ, 0, pk, pflicht, auto);
        String fehler = neu.setzeLaengeOderDecimal(laenge);
        if (fehler != null) {
            return fehler;
        }
        boolean typGeaendert = !neu.typAnzeige().equals(alt.typAnzeige());
        boolean pkGeaendert = pk != alt.isPrimaerSchluessel();
        boolean nameGeaendert = !name.equals(alt.getName());
        if ((typGeaendert || pkGeaendert) && t.anzahlZeilen() > 0) {
            return "Typ und Primärschlüssel kann man nur ändern, solange die Tabelle leer ist.\n"
                    + "Die Tabelle '" + t.getName() + "' hat schon " + t.anzahlZeilen() + " Zeile(n).";
        }
        List<Relation> benutzt = datenbank.relationenZu(t.getName(), alt.getName());
        if (!benutzt.isEmpty() && (typGeaendert || (pkGeaendert && !pk) || nameGeaendert)) {
            return "Die Spalte '" + alt.getName() + "' ist Ziel eines Fremdschlüssels (" + benutzt.get(0) + ").\n"
                    + "Name, Typ und PK bleiben deshalb gesperrt. Entferne zuerst die Beziehung.";
        }
        if (typGeaendert && alt.hatFremdschluessel()) {
            return "Die Spalte '" + alt.getName() + "' ist ein Fremdschlüssel. Ihr Typ muss zum Primärschlüssel von '"
                    + alt.getFkTabelle() + "' passen. Entferne zuerst die Beziehung, wenn du den Typ ändern willst.";
        }
        // Alles Übrige von der alten Spalte übernehmen
        neu.setFremdschluessel(alt.getFkTabelle(), alt.getFkSpalte(), alt.getFkKardinalitaet());
        neu.setStandardwert(alt.getStandardwert());
        neu.setEindeutig(alt.isEindeutig() && !pk);
        List<Column> probe = new ArrayList<>(t.getSpalten());
        probe.set(nr, neu);
        fehler = Table.pruefeSpalten(probe); // Namen, doppelte Namen, Längen, Standardwert
        if (fehler != null) {
            return fehler;
        }
        if (!hatPrimaerschluessel(probe)) {
            return "Eine Tabelle im ER-Editor braucht mindestens einen Primärschlüssel (PK).";
        }
        t.getSpalten().set(nr, neu);
        boolean uniqueSoll = unique && !pk;
        if (uniqueSoll != neu.isEindeutig()) {
            fehler = t.eindeutigSetzen(nr, uniqueSoll); // prüft doppelte Werte in den Daten
            if (fehler != null) {
                t.getSpalten().set(nr, alt); // zurück zum alten Stand
                return fehler;
            }
        }
        return speichern(t);
    }

    /** Löscht eine Spalte. Der letzte Primärschlüssel darf nicht gelöscht werden. */
    public String spalteLoeschen(Table t, int nr) {
        if (nr < 0 || nr >= t.getSpalten().size()) {
            return "Diese Spalte gibt es nicht.";
        }
        List<Column> probe = new ArrayList<>(t.getSpalten());
        probe.remove(nr);
        if (t.getSpalten().get(nr).isPrimaerSchluessel() && !hatPrimaerschluessel(probe)) {
            return "Das ist der letzte Primärschlüssel. Eine Tabelle braucht mindestens einen PK.";
        }
        String fehler = t.spalteLoeschen(nr); // prüft auch, ob ein Fremdschlüssel darauf zeigt
        if (fehler != null) {
            return fehler;
        }
        return speichern(t);
    }

    // ------------------------------------------------------------------
    // Beziehungen (Fremdschlüssel)
    // ------------------------------------------------------------------

    /** Der einzige Primärschlüssel einer Tabelle oder null (keiner oder mehrere). */
    public static Column einzigerPrimaerschluessel(Table t) {
        Column gefunden = null;
        for (Column c : t.getSpalten()) {
            if (c.isPrimaerSchluessel()) {
                if (gefunden != null) {
                    return null; // zusammengesetzter PK: kein einfacher Fremdschlüssel möglich
                }
                gefunden = c;
            }
        }
        return gefunden;
    }

    /** Vorschlag für den Namen der Fremdschlüssel-Spalte, zum Beispiel "termin_nr". */
    public static String vorschlagFkName(Table kind, Table eltern) {
        Column pk = einzigerPrimaerschluessel(eltern);
        if (pk == null) {
            return "";
        }
        if (kind.spaltenIndex(pk.getName()) < 0) {
            return pk.getName();
        }
        String vorschlag = eltern.getName() + "_" + pk.getName();
        return vorschlag.length() > 60 ? vorschlag.substring(0, 60) : vorschlag;
    }

    /**
     * Prüft, ob eine Spalte als Fremdschlüssel auf den PK passt.
     * Der Typ muss genau gleich sein, auch die Länge (VARCHAR(10) passt nicht zu VARCHAR(50)).
     */
    public static String pruefeFkTyp(Column kindSpalte, Column elternPk) {
        if (!kindSpalte.typAnzeige().equals(elternPk.typAnzeige())) {
            return "Die Typen passen nicht: '" + kindSpalte.getName() + "' ist " + kindSpalte.typAnzeige()
                    + ", aber der Primärschlüssel '" + elternPk.getName() + "' ist " + elternPk.typAnzeige()
                    + ".\nEin Fremdschlüssel braucht genau denselben Typ wie der Primärschlüssel.";
        }
        return null;
    }

    /**
     * Legt eine Beziehung an: kind.spalte -> eltern.PK.
     * Gibt es die Spalte im Kind noch nicht, wird sie neu angelegt, mit genau dem Typ des Eltern-PK.
     */
    public String beziehungAnlegen(Table kind, Table eltern, String spaltenName, Kardinalitaet k) {
        Column pk = einzigerPrimaerschluessel(eltern);
        if (pk == null) {
            return "Die Tabelle '" + eltern.getName() + "' braucht genau einen Primärschlüssel, "
                    + "damit ein Fremdschlüssel darauf zeigen kann.";
        }
        spaltenName = sauber(spaltenName);
        int nr = kind.spaltenIndex(spaltenName);
        boolean neuAngelegt = false;
        Column spalte;
        if (nr >= 0) {
            // Vorhandene Spalte benutzen
            spalte = kind.getSpalten().get(nr);
            if (spalte.hatFremdschluessel()) {
                return "Die Spalte '" + spalte.getName() + "' ist schon ein Fremdschlüssel auf '"
                        + spalte.getFkTabelle() + "'. Entferne zuerst diese Beziehung.";
            }
            String fehler = pruefeFkTyp(spalte, pk);
            if (fehler != null) {
                return fehler;
            }
        } else {
            // Neue Spalte mit genau dem Typ des Primärschlüssels
            spalte = new Column(spaltenName, pk.getTyp(), pk.getLaenge(), false, false, false);
            spalte.setDecimalFormat(pk.getPraezision(), pk.getSkala());
            String fehler = kind.spalteHinzufuegen(spalte);
            if (fehler != null) {
                return fehler;
            }
            neuAngelegt = true;
        }
        String fehler = datenbank.fremdschluesselSetzen(kind, spalte, eltern.getName(), pk.getName(), k);
        if (fehler != null) {
            if (neuAngelegt) {
                kind.spalteLoeschen(kind.getSpalten().indexOf(spalte)); // zurück: neue Spalte wieder weg
            }
            return fehler;
        }
        return speichern(kind);
    }

    /** Entfernt den Fremdschlüssel einer Spalte. Die Spalte und ihre Daten bleiben. */
    public String beziehungEntfernen(Table kind, String spaltenName) {
        int nr = kind.spaltenIndex(spaltenName);
        if (nr < 0 || !kind.getSpalten().get(nr).hatFremdschluessel()) {
            return "Die Spalte '" + spaltenName + "' ist kein Fremdschlüssel.";
        }
        kind.getSpalten().get(nr).entferneFremdschluessel();
        return speichern(kind);
    }

    // ------------------------------------------------------------------
    // Hilfsmethoden
    // ------------------------------------------------------------------

    private static boolean hatPrimaerschluessel(List<Column> spalten) {
        for (Column c : spalten) {
            if (c.isPrimaerSchluessel()) {
                return true;
            }
        }
        return false;
    }

    private static String sauber(String text) {
        return text == null ? "" : text.trim();
    }

    private String speichern(Table t) {
        try {
            speicher.tabelleSpeichern(datenbank.getName(), t);
            return null;
        } catch (IOException e) {
            return "Die Änderung ist im Programm, konnte aber nicht gespeichert werden:\n" + e.getMessage();
        }
    }
}