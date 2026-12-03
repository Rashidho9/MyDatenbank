package mydatenbank.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Eine Datenbank: ein Name und eine Liste von Tabellen.
 * Sie kennt auch die Beziehungen (Fremdschlüssel) zwischen den Tabellen.
 */
public class Database {

    private String name;
    private final List<Table> tabellen = new ArrayList<>();

    public Database(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<Table> getTabellen() {
        return tabellen;
    }

    /** Sucht eine Tabelle (Groß-/Kleinschreibung egal) oder gibt null zurück. */
    public Table findeTabelle(String tabellenName) {
        for (Table t : tabellen) {
            if (t.getName().equalsIgnoreCase(tabellenName)) {
                return t;
            }
        }
        return null;
    }

    /** Fügt eine Tabelle hinzu. Gibt Fehlermeldung oder null zurück. */
    public String tabelleHinzufuegen(Table t) {
        String fehler = Table.pruefeName(t.getName(), "Tabellenname");
        if (fehler != null) {
            return fehler;
        }
        if (findeTabelle(t.getName()) != null) {
            return "Eine Tabelle '" + t.getName() + "' gibt es schon.";
        }
        t.setDatenbank(this);
        tabellen.add(t);
        return null;
    }

    public void tabelleEntfernen(Table t) {
        tabellen.remove(t);
    }

    // ------------------------------------------------------------------
    // Beziehungen
    // ------------------------------------------------------------------

    /** Alle Beziehungen der Datenbank (berechnet aus den Fremdschlüsseln der Spalten). */
    public List<Relation> getRelationen() {
        List<Relation> ergebnis = new ArrayList<>();
        for (Table t : tabellen) {
            for (Column c : t.getSpalten()) {
                if (c.hatFremdschluessel()) {
                    ergebnis.add(new Relation(t.getName(), c.getName(), c.getFkTabelle(), c.getFkSpalte(),
                            c.getFkKardinalitaet()));
                }
            }
        }
        return ergebnis;
    }

    /**
     * Alle Beziehungen, die auf eine Tabelle zeigen.
     *
     * @param spaltenName nur Beziehungen auf diese Spalte, oder null für alle Spalten der Tabelle
     */
    public List<Relation> relationenZu(String tabellenName, String spaltenName) {
        List<Relation> ergebnis = new ArrayList<>();
        for (Relation r : getRelationen()) {
            if (r.getZuTabelle().equalsIgnoreCase(tabellenName)
                    && (spaltenName == null || r.getZuSpalte().equalsIgnoreCase(spaltenName))) {
                ergebnis.add(r);
            }
        }
        return ergebnis;
    }

    /**
     * Setzt einen Fremdschlüssel nach allen Prüfungen.
     * Gibt eine deutsche Fehlermeldung zurück oder null bei Erfolg.
     * Bei einem Fehler wird nichts geändert.
     */
    public String fremdschluesselSetzen(Table von, Column spalte, String zuTabelleName, String zuSpalteName,
                                        Kardinalitaet kardinalitaet) {
        Table ziel = findeTabelle(zuTabelleName);
        if (ziel == null) {
            return "Die Zieltabelle '" + zuTabelleName + "' gibt es nicht.";
        }
        int zi = ziel.spaltenIndex(zuSpalteName);
        if (zi < 0) {
            return "Die Zielspalte '" + zuSpalteName + "' gibt es in der Tabelle '" + ziel.getName() + "' nicht.";
        }
        int vi = von.getSpalten().indexOf(spalte);
        if (vi < 0) {
            return "Die Spalte gehört nicht zur Tabelle '" + von.getName() + "'.";
        }
        Column zielSpalte = ziel.getSpalten().get(zi);
        int anzahlPk = 0;
        for (Column c : ziel.getSpalten()) {
            if (c.isPrimaerSchluessel()) {
                anzahlPk++;
            }
        }
        if (!zielSpalte.isPrimaerSchluessel() || anzahlPk != 1) {
            return "Die Zielspalte muss der Primärschlüssel der Zieltabelle sein (und die Tabelle darf nur "
                    + "einen Primärschlüssel haben). '" + ziel.getName() + "." + zielSpalte.getName()
                    + "' erfüllt das nicht.";
        }
        if (spalte.isAutoZaehler()) {
            return "Eine AUTO_INCREMENT-Spalte kann kein Fremdschlüssel sein.";
        }
        if (zielSpalte.getTyp() != spalte.getTyp()) {
            return "Die Typen passen nicht: '" + spalte.getName() + "' ist " + spalte.getTyp().name()
                    + ", aber '" + ziel.getName() + "." + zielSpalte.getName() + "' ist "
                    + zielSpalte.getTyp().name() + ".";
        }
        // Vorhandene Daten prüfen
        Set<String> bekannt = new HashSet<>();
        for (String[] z : ziel.getZeilen()) {
            bekannt.add(z[zi]);
        }
        Set<String> gesehen = new HashSet<>();
        LinkedHashSet<String> unbekannt = new LinkedHashSet<>();
        for (String[] z : von.getZeilen()) {
            String wert = z[vi];
            if (wert.isEmpty()) {
                continue;
            }
            if (!bekannt.contains(wert)) {
                unbekannt.add(wert);
            }
            if (kardinalitaet == Kardinalitaet.EINS_ZU_EINS && !gesehen.add(wert) && bekannt.contains(wert)) {
                return "Für eine 1:1-Beziehung darf jeder Wert nur einmal vorkommen, aber '" + wert
                        + "' kommt mehrfach vor. Der Fremdschlüssel wurde nicht gesetzt.";
            }
        }
        if (!unbekannt.isEmpty()) {
            StringBuilder beispiele = new StringBuilder();
            int n = 0;
            for (String u : unbekannt) {
                if (n >= 5) {
                    break;
                }
                if (n > 0) {
                    beispiele.append(", ");
                }
                beispiele.append("'").append(u).append("'");
                n++;
            }
            if (unbekannt.size() > 5) {
                beispiele.append(" …");
            }
            return "Der Fremdschlüssel kann nicht gesetzt werden: " + unbekannt.size()
                    + " verschiedene Werte in Spalte '" + spalte.getName() + "' gibt es in '"
                    + ziel.getName() + "." + zielSpalte.getName() + "' nicht. Beispiele: " + beispiele
                    + ". Ändere zuerst die Daten (zum Beispiel die Elterntabelle importieren).";
        }
        spalte.setFremdschluessel(ziel.getName(), zielSpalte.getName(), kardinalitaet);
        return null;
    }

    /**
     * Eine n:m-Verbindung über eine Zwischentabelle.
     * Beispiel: person und termin sind über buchung verbunden, wenn buchung
     * zwei 1:n-Fremdschlüssel hat (einen auf person, einen auf termin).
     */
    public static class NmVerbindung {
        public final String tabelleA;
        public final String tabelleB;
        public final String zwischenTabelle;

        public NmVerbindung(String tabelleA, String tabelleB, String zwischenTabelle) {
            this.tabelleA = tabelleA;
            this.tabelleB = tabelleB;
            this.zwischenTabelle = zwischenTabelle;
        }
    }

    /** Findet alle n:m-Verbindungen (Tabellen mit mindestens zwei 1:n-Fremdschlüsseln auf verschiedene Tabellen). */
    public List<NmVerbindung> getNmVerbindungen() {
        List<NmVerbindung> ergebnis = new ArrayList<>();
        for (Table t : tabellen) {
            List<String> ziele = new ArrayList<>();
            for (Column c : t.getSpalten()) {
                if (!c.hatFremdschluessel() || c.getFkKardinalitaet() != Kardinalitaet.EINS_ZU_N) {
                    continue;
                }
                Table ziel = findeTabelle(c.getFkTabelle());
                if (ziel == null || ziel == t) {
                    continue;
                }
                boolean schonDa = false;
                for (String s : ziele) {
                    if (s.equalsIgnoreCase(ziel.getName())) {
                        schonDa = true;
                    }
                }
                if (!schonDa) {
                    ziele.add(ziel.getName());
                }
            }
            for (int i = 0; i < ziele.size(); i++) {
                for (int j = i + 1; j < ziele.size(); j++) {
                    ergebnis.add(new NmVerbindung(ziele.get(i), ziele.get(j), t.getName()));
                }
            }
        }
        return ergebnis;
    }
}