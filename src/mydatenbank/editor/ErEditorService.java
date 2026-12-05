package mydatenbank.editor;

import java.awt.Point;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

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

    /** Jede Meldung, die erklärt, was man stattdessen tun kann, enthält diesen Text. */
    public static final String WAS_TUN = "Was du tun kannst: ";

    private final Storage speicher;
    private final Database datenbank;
    private final SchemaUndo undo; // kann null sein (dann ohne Rückgängig)

    public ErEditorService(Storage speicher, Database datenbank) {
        this(speicher, datenbank, null);
    }

    /** @param undo merkt sich vor jeder Änderung einen Schnappschuss für Rückgängig (oder null) */
    public ErEditorService(Storage speicher, Database datenbank, SchemaUndo undo) {
        this.speicher = speicher;
        this.datenbank = datenbank;
        this.undo = undo;
    }

    /**
     * Führt eine Änderung aus und merkt sie sich für Rückgängig.
     * Vorher wird ein Schnappschuss gemacht; nur bei Erfolg kommt er auf den Stapel.
     */
    private String mitRueckgaengig(String beschreibung, boolean sichern, Supplier<String> aenderung) {
        SchemaUndo.Schnappschuss s = undo == null ? null : undo.vorher(datenbank.getName());
        String fehler = aenderung.get();
        if (fehler == null && undo != null) {
            undo.nachher(s, beschreibung, sichern);
        }
        return fehler;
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
        return mitRueckgaengig("Tabelle '" + sauber(name) + "' anlegen", false,
                () -> tabelleAnlegenIntern(name, pkName, pkTyp, laenge, position));
    }

    private String tabelleAnlegenIntern(String name, String pkName, ColumnType pkTyp, String laenge, Point position) {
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
        return mitRueckgaengig("Tabelle '" + t.getName() + "' umbenennen", false,
                () -> tabelleUmbenennenIntern(t, neuerName));
    }

    private String tabelleUmbenennenIntern(Table t, String neuerName) {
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
            Relation r = benutzt.get(0);
            return "Die Tabelle '" + t.getName() + "' kann nicht umbenannt werden, weil ein Fremdschlüssel auf sie zeigt ("
                    + r + ").\n" + WAS_TUN + "Entferne zuerst diese Beziehung (Rechtsklick auf '" + r.getVonTabelle()
                    + "' > Beziehung entfernen...), benenne dann um und lege die Beziehung danach neu an.";
        }
        return null;
    }

    /** Prüft vor dem Löschen die Regel RESTRICT: Zeigt eine andere Tabelle auf diese? Meldung oder null. */
    public String pruefeLoeschen(Table t) {
        for (Relation r : datenbank.relationenZu(t.getName(), null)) {
            if (!r.getVonTabelle().equalsIgnoreCase(t.getName())) {
                return "Die Tabelle '" + t.getName() + "' kann nicht gelöscht werden (RESTRICT): Die Tabelle '"
                        + r.getVonTabelle() + "' hat einen Fremdschlüssel darauf (" + r + ").\n"
                        + WAS_TUN + "Entferne zuerst diese Beziehung (Rechtsklick auf '" + r.getVonTabelle()
                        + "' > Beziehung entfernen...) und lösche dann die Tabelle.\n"
                        + "Mit Rückgängig (Strg+Z im ER-Diagramm) kannst du beides wieder zurücknehmen.";
            }
        }
        return null;
    }

    /** Löscht eine Tabelle. Gesperrt (RESTRICT), wenn eine andere Tabelle einen Fremdschlüssel darauf hat. */
    public String tabelleLoeschen(Table t) {
        return mitRueckgaengig("Tabelle '" + t.getName() + "' löschen", true, () -> tabelleLoeschenIntern(t));
    }

    private String tabelleLoeschenIntern(Table t) {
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

    /** Fügt eine Spalte ohne NOT NULL und ohne DEFAULT hinzu (ein PK ist trotzdem immer Pflicht). */
    public String spalteHinzufuegen(Table t, String name, ColumnType typ, String laenge, boolean pk, boolean unique) {
        return spalteHinzufuegen(t, name, typ, laenge, pk, unique, false, "");
    }

    /**
     * Fügt eine Spalte mit allen Einstellungen hinzu: Typ, Länge, PK, UNIQUE, NOT NULL und DEFAULT.
     * Die Regeln (Name, doppelt, Daten vorhanden) prüft Table.spalteHinzufuegen.
     * Ein Standardwert wird in alle vorhandenen Zeilen eingetragen.
     */
    public String spalteHinzufuegen(Table t, String name, ColumnType typ, String laenge, boolean pk, boolean unique,
            boolean pflicht, String standardwert) {
        return mitRueckgaengig("Spalte '" + sauber(name) + "' in '" + t.getName() + "' hinzufügen", false,
                () -> spalteHinzufuegenIntern(t, name, typ, laenge, pk, unique, pflicht, standardwert));
    }

    private String spalteHinzufuegenIntern(Table t, String name, ColumnType typ, String laenge, boolean pk,
            boolean unique, boolean pflicht, String standardwert) {
        Column neu = new Column(sauber(name), typ, 0, pk, pk || pflicht, false);
        String fehler = neu.setzeLaengeOderDecimal(laenge);
        if (fehler != null) {
            return fehler;
        }
        neu.setEindeutig(unique && !pk); // ein PK ist sowieso eindeutig
        neu.setStandardwert(sauber(standardwert));
        if (t.anzahlZeilen() > 0 && pk) {
            return "Die Tabelle '" + t.getName() + "' hat schon Daten. Eine neue Spalte kann deshalb kein "
                    + "Primärschlüssel (PK) sein, denn die vorhandenen Zeilen hätten dort keinen Wert.\n"
                    + WAS_TUN + "Lege die Spalte ohne PK an. Einen PK legt man am besten fest, solange die Tabelle "
                    + "noch leer ist.";
        }
        if (t.anzahlZeilen() > 0 && pflicht && !neu.hatStandardwert()) {
            return "Die Tabelle '" + t.getName() + "' hat schon Daten. Ein neues Pflichtfeld (NOT NULL) wäre in den "
                    + "vorhandenen Zeilen leer.\n" + WAS_TUN + "Trag einen Standardwert (DEFAULT) ein. Er wird dann in "
                    + "alle vorhandenen Zeilen geschrieben. Oder lass den Haken bei NOT NULL weg.";
        }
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
        // Pflicht: ein PK ist immer Pflicht; wird der PK entfernt, ist die Spalte danach freiwillig
        boolean pflicht = !alt.isPrimaerSchluessel() && alt.isPflicht();
        return spalteAendern(t, nr, name, typ, laenge, pk, unique, pflicht, alt.getStandardwert());
    }

    /**
     * Ändert eine Spalte mit allen Einstellungen: Name, Typ, Länge, PK, UNIQUE, NOT NULL und DEFAULT.
     * Typ und PK dürfen nur geändert werden, solange die Tabelle noch keine Zeilen hat.
     * NOT NULL geht nur, wenn kein Feld der Spalte leer ist.
     */
    public String spalteAendern(Table t, int nr, String name, ColumnType typ, String laenge, boolean pk, boolean unique,
            boolean pflichtFeld, String standardwert) {
        String beschreibung = nr >= 0 && nr < t.getSpalten().size()
                ? "Spalte '" + t.getSpalten().get(nr).getName() + "' in '" + t.getName() + "' ändern"
                : "Spalte ändern";
        return mitRueckgaengig(beschreibung, false,
                () -> spalteAendernIntern(t, nr, name, typ, laenge, pk, unique, pflichtFeld, standardwert));
    }

    private String spalteAendernIntern(Table t, int nr, String name, ColumnType typ, String laenge, boolean pk,
            boolean unique, boolean pflichtFeld, String standardwert) {
        if (nr < 0 || nr >= t.getSpalten().size()) {
            return "Diese Spalte gibt es nicht.";
        }
        Column alt = t.getSpalten().get(nr);
        name = sauber(name);
        boolean pflicht = pk || pflichtFeld; // ein PK ist immer Pflicht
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
                    + "Die Tabelle '" + t.getName() + "' hat schon " + t.anzahlZeilen() + " Zeile(n).\n"
                    + WAS_TUN + "Lege eine neue Spalte mit dem gewünschten Typ an, übertrage die Werte im Reiter "
                    + "\"Daten\" und lösche danach die alte Spalte. Name, UNIQUE, NOT NULL und DEFAULT kannst du "
                    + "auch jetzt ändern.";
        }
        if (pflicht && !pk) {
            int leer = ersteLeereZeile(t, nr);
            if (leer >= 0) {
                return "NOT NULL (Pflichtfeld) geht hier noch nicht: In der Spalte '" + alt.getName()
                        + "' ist mindestens ein Feld leer (Zeile " + (leer + 1) + ").\n" + WAS_TUN
                        + "Fülle zuerst alle leeren Felder dieser Spalte im Reiter \"Daten\" aus und setze dann "
                        + "den Haken bei NOT NULL noch einmal.";
            }
        }
        List<Relation> benutzt = datenbank.relationenZu(t.getName(), alt.getName());
        if (!benutzt.isEmpty() && (typGeaendert || (pkGeaendert && !pk) || nameGeaendert)) {
            return "Die Spalte '" + alt.getName() + "' ist Ziel eines Fremdschlüssels (" + benutzt.get(0) + ").\n"
                    + "Name, Typ und PK bleiben deshalb gesperrt.\n" + WAS_TUN + "Entferne zuerst die Beziehung "
                    + "(Rechtsklick auf '" + benutzt.get(0).getVonTabelle() + "' > Beziehung entfernen...), "
                    + "ändere dann die Spalte und lege die Beziehung neu an.";
        }
        if (typGeaendert && alt.hatFremdschluessel()) {
            return "Die Spalte '" + alt.getName() + "' ist ein Fremdschlüssel. Ihr Typ muss zum Primärschlüssel von '"
                    + alt.getFkTabelle() + "' passen.\n" + WAS_TUN + "Entferne zuerst die Beziehung "
                    + "(Rechtsklick auf '" + t.getName() + "' > Beziehung entfernen...), wenn du den Typ ändern willst.";
        }
        // Alles Übrige von der alten Spalte übernehmen
        neu.setFremdschluessel(alt.getFkTabelle(), alt.getFkSpalte(), alt.getFkKardinalitaet());
        neu.setStandardwert(sauber(standardwert));
        neu.setEindeutig(alt.isEindeutig() && !pk);
        List<Column> probe = new ArrayList<>(t.getSpalten());
        probe.set(nr, neu);
        fehler = Table.pruefeSpalten(probe); // Namen, doppelte Namen, Längen, Standardwert
        if (fehler != null) {
            return fehler;
        }
        if (!hatPrimaerschluessel(probe)) {
            return "Eine Tabelle im ER-Editor braucht mindestens einen Primärschlüssel (PK).\n" + WAS_TUN
                    + "Markiere zuerst eine andere Spalte als PK. Danach kannst du den PK hier entfernen.";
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

    /** Löscht eine Spalte. Der letzte Primärschlüssel darf nicht gelöscht werden. Vorher wird gesichert. */
    public String spalteLoeschen(Table t, int nr) {
        String beschreibung = nr >= 0 && nr < t.getSpalten().size()
                ? "Spalte '" + t.getSpalten().get(nr).getName() + "' in '" + t.getName() + "' löschen"
                : "Spalte löschen";
        return mitRueckgaengig(beschreibung, true, () -> spalteLoeschenIntern(t, nr));
    }

    private String spalteLoeschenIntern(Table t, int nr) {
        if (nr < 0 || nr >= t.getSpalten().size()) {
            return "Diese Spalte gibt es nicht.";
        }
        List<Column> probe = new ArrayList<>(t.getSpalten());
        probe.remove(nr);
        if (t.getSpalten().get(nr).isPrimaerSchluessel() && !hatPrimaerschluessel(probe)) {
            return "Das ist der letzte Primärschlüssel. Eine Tabelle braucht mindestens einen PK.\n" + WAS_TUN
                    + "Markiere zuerst eine andere Spalte als PK oder lösche die ganze Tabelle.";
        }
        List<Relation> benutzt = datenbank.relationenZu(t.getName(), t.getSpalten().get(nr).getName());
        String fehler = t.spalteLoeschen(nr); // prüft auch, ob ein Fremdschlüssel darauf zeigt
        if (fehler != null) {
            if (!benutzt.isEmpty() && !fehler.contains(WAS_TUN)) {
                fehler += "\n" + WAS_TUN + "Entferne zuerst die Beziehung (Rechtsklick auf '"
                        + benutzt.get(0).getVonTabelle() + "' > Beziehung entfernen...) und lösche dann die Spalte.";
            }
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
                    + ".\nEin Fremdschlüssel braucht genau denselben Typ wie der Primärschlüssel.\n" + WAS_TUN
                    + "Tippe einen neuen Spaltennamen ein. Dann legt das Programm die Spalte automatisch mit dem Typ "
                    + elternPk.typAnzeige() + " an. Oder ändere den Typ der Spalte (geht nur, solange die Tabelle leer ist).";
        }
        return null;
    }

    /**
     * Legt eine Beziehung an: kind.spalte -> eltern.PK.
     * Gibt es die Spalte im Kind noch nicht, wird sie neu angelegt, mit genau dem Typ des Eltern-PK.
     */
    public String beziehungAnlegen(Table kind, Table eltern, String spaltenName, Kardinalitaet k) {
        return mitRueckgaengig("Beziehung " + kind.getName() + " -> " + eltern.getName() + " anlegen", false,
                () -> beziehungAnlegenIntern(kind, eltern, spaltenName, k));
    }

    /**
     * Prüft, ob eine Tabelle Eltern-Tabelle einer Beziehung sein kann (genau ein PK).
     * Gibt eine Meldung mit Hinweis, was man tun kann, oder null zurück.
     */
    public static String pruefeElternFuerFk(Table eltern) {
        List<String> pks = new ArrayList<>();
        for (Column c : eltern.getSpalten()) {
            if (c.isPrimaerSchluessel()) {
                pks.add(c.getName());
            }
        }
        if (pks.isEmpty()) {
            return "Die Tabelle '" + eltern.getName() + "' hat keinen Primärschlüssel (PK). Ein Fremdschlüssel "
                    + "braucht einen PK als Ziel.\n" + WAS_TUN + "Öffne die Spalten von '" + eltern.getName()
                    + "' (Doppelklick) und markiere eine Spalte als PK.";
        }
        if (pks.size() > 1) {
            return "Die Tabelle '" + eltern.getName() + "' hat einen zusammengesetzten Primärschlüssel ("
                    + String.join(" + ", pks) + "). Ein Fremdschlüssel kann in MyDatenbank nur auf genau eine "
                    + "PK-Spalte zeigen.\n" + WAS_TUN + "Prüfe die Richtung: Ziehe immer von der Kind-Tabelle "
                    + "(bekommt den FK) zur Eltern-Tabelle. Oder gib '" + eltern.getName() + "' eine eigene "
                    + "ID-Spalte als einzigen PK (das geht nur, solange die Tabelle leer ist).";
        }
        return null;
    }

    private String beziehungAnlegenIntern(Table kind, Table eltern, String spaltenName, Kardinalitaet k) {
        String gesperrt = pruefeElternFuerFk(eltern);
        if (gesperrt != null) {
            return gesperrt;
        }
        Column pk = einzigerPrimaerschluessel(eltern);
        spaltenName = sauber(spaltenName);
        int nr = kind.spaltenIndex(spaltenName);
        boolean neuAngelegt = false;
        Column spalte;
        if (nr >= 0) {
            // Vorhandene Spalte benutzen
            spalte = kind.getSpalten().get(nr);
            if (spalte.hatFremdschluessel()) {
                return "Die Spalte '" + spalte.getName() + "' ist schon ein Fremdschlüssel auf '"
                        + spalte.getFkTabelle() + "'.\n" + WAS_TUN + "Wähle einen anderen Spaltennamen oder "
                        + "entferne zuerst die vorhandene Beziehung (Rechtsklick > Beziehung entfernen...).";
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
        return mitRueckgaengig("Beziehung " + kind.getName() + "." + spaltenName + " entfernen", false,
                () -> beziehungEntfernenIntern(kind, spaltenName));
    }

    private String beziehungEntfernenIntern(Table kind, String spaltenName) {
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

    /** Nummer der ersten Zeile, in der die Spalte leer ist, oder -1. */
    private static int ersteLeereZeile(Table t, int spalte) {
        for (int i = 0; i < t.getZeilen().size(); i++) {
            String[] z = t.getZeilen().get(i);
            if (spalte >= z.length || z[spalte] == null || z[spalte].isEmpty()) {
                return i;
            }
        }
        return -1;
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