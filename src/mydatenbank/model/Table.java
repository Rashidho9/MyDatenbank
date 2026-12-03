package mydatenbank.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Eine Tabelle mit Spalten und Zeilen.
 * Alle Prüfungen (Typ, Pflichtfeld, Primärschlüssel) passieren hier.
 * Methoden, die etwas ändern, geben bei einem Fehler eine deutsche Meldung zurück
 * und bei Erfolg null. So stürzt das Programm bei falschen Eingaben nicht ab.
 */
public class Table {

    private String name;
    private final List<Column> spalten = new ArrayList<>();
    private final List<String[]> zeilen = new ArrayList<>();
    private Database datenbank = null; // wird gebraucht, um Fremdschlüssel zu prüfen

    public Table(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    /** Die Spalten (Liste ist direkt veränderbar, wird beim Laden benutzt). */
    public List<Column> getSpalten() {
        return spalten;
    }

    /** Die Zeilen (jede Zeile ist ein Feld aus Texten, so lang wie die Spaltenliste). */
    public List<String[]> getZeilen() {
        return zeilen;
    }

    /** Die Datenbank, zu der die Tabelle gehört (oder null, solange sie noch in keiner ist). */
    public Database getDatenbank() {
        return datenbank;
    }

    public void setDatenbank(Database datenbank) {
        this.datenbank = datenbank;
    }

    public int anzahlZeilen() {
        return zeilen.size();
    }

    // ------------------------------------------------------------------
    // Namen und Spaltenbeschreibung prüfen
    // ------------------------------------------------------------------

    /**
     * Prüft einen Namen für Datenbank, Tabelle oder Spalte.
     * Erlaubt: Buchstaben (A-Z), Ziffern und Unterstrich, nicht mit einer Ziffer am Anfang.
     *
     * @param was zum Beispiel "Tabellenname" (für die Fehlermeldung)
     * @return Fehlermeldung oder null, wenn alles in Ordnung ist
     */
    public static String pruefeName(String name, String was) {
        if (name == null || name.trim().isEmpty()) {
            return was + " darf nicht leer sein.";
        }
        if (!name.matches("[A-Za-z_][A-Za-z0-9_]{0,59}")) {
            return was + " '" + name + "' ist nicht erlaubt. Erlaubt sind Buchstaben (ohne Umlaute), "
                    + "Ziffern und Unterstrich. Er darf nicht mit einer Ziffer beginnen (höchstens 60 Zeichen).";
        }
        return null;
    }

    /** Prüft eine ganze Liste von Spaltenbeschreibungen. Gibt Fehlermeldung oder null zurück. */
    public static String pruefeSpalten(List<Column> liste) {
        if (liste == null || liste.isEmpty()) {
            return "Eine Tabelle braucht mindestens eine Spalte.";
        }
        List<String> gesehen = new ArrayList<>();
        for (Column c : liste) {
            String fehler = pruefeEinzelneSpalte(c);
            if (fehler != null) {
                return fehler;
            }
            String klein = c.getName().toLowerCase();
            if (gesehen.contains(klein)) {
                return "Den Spaltennamen '" + c.getName() + "' gibt es doppelt.";
            }
            gesehen.add(klein);
        }
        return null;
    }

    private static String pruefeEinzelneSpalte(Column c) {
        String fehler = pruefeName(c.getName(), "Spaltenname");
        if (fehler != null) {
            return fehler;
        }
        if (c.getTyp() == ColumnType.TEXT && (c.getLaenge() < 1 || c.getLaenge() > 10000)) {
            return "Bei Spalte '" + c.getName() + "' muss die Länge zwischen 1 und 10000 liegen.";
        }
        if (c.getTyp() == ColumnType.DECIMAL && c.getPraezision() > 0) {
            if (c.getPraezision() < 1 || c.getPraezision() > 38) {
                return "Bei Spalte '" + c.getName()
                        + "' muss die Genauigkeit p von DECIMAL(p,s) zwischen 1 und 38 liegen.";
            }
            if (c.getSkala() < 0 || c.getSkala() > c.getPraezision()) {
                return "Bei Spalte '" + c.getName()
                        + "' müssen die Nachkommastellen s zwischen 0 und p liegen (Beispiel: 8,2).";
            }
        }
        if (c.isAutoZaehler() && (c.getTyp() != ColumnType.INT || !c.isPrimaerSchluessel())) {
            return "AUTO_INCREMENT geht nur bei einer INT-Spalte, die Primärschlüssel ist (Spalte '"
                    + c.getName() + "').";
        }
        if (c.hatStandardwert()) {
            try {
                String n = c.getTyp().normalisiere(c.getStandardwert(), c);
                c.setStandardwert(n);
            } catch (IllegalArgumentException e) {
                return "Der Standardwert bei Spalte '" + c.getName() + "' passt nicht: " + e.getMessage();
            }
        }
        return null;
    }

    /** Gibt die Nummer der Spalte zurück (Groß-/Kleinschreibung egal) oder -1. */
    public int spaltenIndex(String spaltenName) {
        for (int i = 0; i < spalten.size(); i++) {
            if (spalten.get(i).getName().equalsIgnoreCase(spaltenName)) {
                return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------
    // Zeilen
    // ------------------------------------------------------------------

    /** Fügt eine Zeile hinzu. Gibt Fehlermeldung oder null zurück. */
    public String zeileHinzufuegen(String[] werte) {
        try {
            String[] z = pruefeZeile(werte, -1);
            zeilen.add(z);
            return null;
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    /** Ändert eine einzelne Zelle. Gibt Fehlermeldung oder null zurück. */
    public String zelleAendern(int zeile, int spalte, String wert) {
        if (zeile < 0 || zeile >= zeilen.size() || spalte < 0 || spalte >= spalten.size()) {
            return "Diese Zelle gibt es nicht.";
        }
        try {
            String[] kopie = zeilen.get(zeile).clone();
            kopie[spalte] = wert;
            String[] z = pruefeZeile(kopie, zeile);
            // Ein Wert, den andere Tabellen noch benutzen, darf nicht geändert werden.
            String alt = zeilen.get(zeile)[spalte];
            if (!alt.equals(z[spalte])) {
                String benutzt = pruefeNochBenutzt(spalte, alt);
                if (benutzt != null) {
                    return benutzt;
                }
            }
            zeilen.set(zeile, z);
            return null;
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    /**
     * Löscht die Zeilen mit den angegebenen Nummern.
     * Zeilen, die von anderen Tabellen noch benutzt werden (Fremdschlüssel), werden nicht gelöscht.
     * Es gibt kein automatisches Mitlöschen (kein Cascade).
     *
     * @return Fehlermeldung (dann wurde nichts gelöscht) oder null bei Erfolg
     */
    public String zeilenLoeschen(List<Integer> nummern) {
        String blockiert = pruefeLoeschen(nummern);
        if (blockiert != null) {
            return blockiert;
        }
        List<Integer> sortiert = new ArrayList<>(nummern);
        Collections.sort(sortiert, Collections.reverseOrder());
        for (Integer nr : sortiert) {
            if (nr != null && nr >= 0 && nr < zeilen.size()) {
                zeilen.remove(nr.intValue());
            }
        }
        return null;
    }

    /**
     * Prüft eine Zeile und gibt sie in einheitlicher Schreibweise zurück.
     *
     * @param ignoriere Nummer einer Zeile, die bei der Primärschlüssel-Prüfung
     *                  nicht mitzählt (die Zeile, die gerade geändert wird), sonst -1
     */
    private String[] pruefeZeile(String[] werte, int ignoriere) {
        int n = spalten.size();
        String[] ergebnis = new String[n];
        for (int i = 0; i < n; i++) {
            Column c = spalten.get(i);
            String v = i < werte.length ? werte[i] : "";
            try {
                v = c.getTyp().normalisiere(v, c);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Spalte '" + c.getName() + "': " + e.getMessage());
            }
            if (v.isEmpty() && c.isAutoZaehler()) {
                v = naechsterZaehler(i);
            }
            // DEFAULT gilt nur beim Einfügen einer neuen Zeile (ignoriere == -1), nicht beim Ändern.
            if (v.isEmpty() && ignoriere < 0 && c.hatStandardwert()) {
                try {
                    v = c.getTyp().normalisiere(c.getStandardwert(), c);
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("Spalte '" + c.getName() + "': " + e.getMessage());
                }
            }
            if (v.isEmpty() && c.isPflicht()) {
                throw new IllegalArgumentException("Spalte '" + c.getName() + "' darf nicht leer sein.");
            }
            ergebnis[i] = v;
        }
        pruefeFremdschluessel(ergebnis, ignoriere);
        // Primärschlüssel muss eindeutig sein
        List<Integer> pk = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (spalten.get(i).isPrimaerSchluessel()) {
                pk.add(i);
            }
        }
        if (!pk.isEmpty()) {
            for (int j = 0; j < zeilen.size(); j++) {
                if (j == ignoriere) {
                    continue;
                }
                String[] andere = zeilen.get(j);
                boolean gleich = true;
                for (int i : pk) {
                    if (!andere[i].equals(ergebnis[i])) {
                        gleich = false;
                        break;
                    }
                }
                if (gleich) {
                    StringBuilder sb = new StringBuilder();
                    for (int i : pk) {
                        if (sb.length() > 0) {
                            sb.append(", ");
                        }
                        sb.append(spalten.get(i).getName()).append(" = ").append(ergebnis[i]);
                    }
                    throw new IllegalArgumentException("Diesen Primärschlüssel gibt es schon: " + sb);
                }
            }
        }
        // UNIQUE: leere Werte dürfen mehrfach vorkommen (wie NULL in SQL)
        for (int i = 0; i < n; i++) {
            if (!spalten.get(i).isEindeutig() || ergebnis[i].isEmpty()) {
                continue;
            }
            for (int j = 0; j < zeilen.size(); j++) {
                if (j == ignoriere) {
                    continue;
                }
                if (ergebnis[i].equals(zeilen.get(j)[i])) {
                    throw new IllegalArgumentException("Den Wert '" + ergebnis[i] + "' gibt es in der UNIQUE-Spalte '"
                            + spalten.get(i).getName() + "' schon. Jeder nicht leere Wert darf nur einmal vorkommen.");
                }
            }
        }
        return ergebnis;
    }

    /**
     * Schaltet UNIQUE für eine Spalte ein oder aus.
     * Beim Einschalten wird geprüft, ob es schon doppelte (nicht leere) Werte gibt.
     */
    public String eindeutigSetzen(int nr, boolean ein) {
        if (nr < 0 || nr >= spalten.size()) {
            return "Diese Spalte gibt es nicht.";
        }
        Column c = spalten.get(nr);
        if (c.isPrimaerSchluessel() && !ein) {
            return "Ein Primärschlüssel ist immer eindeutig. UNIQUE kann hier nicht ausgeschaltet werden.";
        }
        if (ein) {
            List<String> gesehen = new ArrayList<>();
            for (String[] z : zeilen) {
                String v = z[nr];
                if (v == null || v.isEmpty()) {
                    continue;
                }
                if (gesehen.contains(v)) {
                    return "UNIQUE kann nicht gesetzt werden: Den Wert '" + v + "' gibt es in der Spalte '"
                            + c.getName() + "' mehrfach. Entferne zuerst die Doppelten.";
                }
                gesehen.add(v);
            }
        }
        c.setEindeutig(ein);
        return null;
    }

    /**
     * Setzt oder entfernt den Standardwert (DEFAULT) einer Spalte.
     * Ein leerer Text entfernt den Standardwert. Vorhandene Zeilen werden nicht geändert.
     * Gibt eine Fehlermeldung oder null zurück.
     */
    public String standardwertSetzen(int nr, String wert) {
        if (nr < 0 || nr >= spalten.size()) {
            return "Diese Spalte gibt es nicht.";
        }
        Column c = spalten.get(nr);
        if (wert == null || wert.trim().isEmpty()) {
            c.setStandardwert("");
            return null;
        }
        try {
            String n = c.getTyp().normalisiere(wert, c);
            c.setStandardwert(n);
            return null;
        } catch (IllegalArgumentException e) {
            return "Der Standardwert passt nicht: " + e.getMessage();
        }
    }

    /**
     * Prüft die Fremdschlüssel einer Zeile: Der Wert muss in der Zieltabelle vorkommen.
     * Ein leerer Wert ist erlaubt (ob die Spalte leer sein darf, prüft schon das Pflichtfeld).
     * Bei einer 1:1-Beziehung darf der Wert außerdem in keiner anderen Zeile vorkommen.
     */
    private void pruefeFremdschluessel(String[] ergebnis, int ignoriere) {
        if (datenbank == null) {
            return;
        }
        for (int i = 0; i < spalten.size(); i++) {
            Column c = spalten.get(i);
            if (!c.hatFremdschluessel() || ergebnis[i].isEmpty()) {
                continue;
            }
            Table ziel = datenbank.findeTabelle(c.getFkTabelle());
            if (ziel == null) {
                continue;
            }
            int zi = ziel.spaltenIndex(c.getFkSpalte());
            if (zi < 0) {
                continue;
            }
            boolean gefunden = false;
            for (String[] z : ziel.getZeilen()) {
                if (z[zi].equals(ergebnis[i])) {
                    gefunden = true;
                    break;
                }
            }
            if (!gefunden) {
                throw new IllegalArgumentException("Spalte '" + c.getName() + "': Der Wert '" + ergebnis[i]
                        + "' gibt es in " + ziel.getName() + "." + ziel.getSpalten().get(zi).getName()
                        + " nicht (Fremdschlüssel). Lege zuerst diese Zeile in der Tabelle '"
                        + ziel.getName() + "' an.");
            }
            if (c.getFkKardinalitaet() == Kardinalitaet.EINS_ZU_EINS) {
                for (int j = 0; j < zeilen.size(); j++) {
                    if (j != ignoriere && zeilen.get(j)[i].equals(ergebnis[i])) {
                        throw new IllegalArgumentException("Spalte '" + c.getName()
                                + "': Bei einer 1:1-Beziehung darf der Wert '" + ergebnis[i]
                                + "' nur einmal vorkommen.");
                    }
                }
            }
        }
    }

    /** Prüft, ob Zeilen gelöscht werden dürfen. Gibt eine Fehlermeldung oder null zurück. */
    private String pruefeLoeschen(List<Integer> nummern) {
        if (datenbank == null) {
            return null;
        }
        for (Relation r : datenbank.relationenZu(name, null)) {
            Table von = datenbank.findeTabelle(r.getVonTabelle());
            if (von == null) {
                continue;
            }
            int zi = spaltenIndex(r.getZuSpalte());
            int vi = von.spaltenIndex(r.getVonSpalte());
            if (zi < 0 || vi < 0) {
                continue;
            }
            for (Integer nr : nummern) {
                if (nr == null || nr < 0 || nr >= zeilen.size()) {
                    continue;
                }
                String wert = zeilen.get(nr)[zi];
                if (wert.isEmpty()) {
                    continue;
                }
                for (int j = 0; j < von.getZeilen().size(); j++) {
                    if (von == this && nummern.contains(Integer.valueOf(j))) {
                        continue; // diese Zeile wird auch gelöscht
                    }
                    if (von.getZeilen().get(j)[vi].equals(wert)) {
                        int anzahl = 0;
                        for (int k = 0; k < von.getZeilen().size(); k++) {
                            if (von == this && nummern.contains(Integer.valueOf(k))) {
                                continue;
                            }
                            if (von.getZeilen().get(k)[vi].equals(wert)) {
                                anzahl++;
                            }
                        }
                        return "Die Zeile mit " + spalten.get(zi).getName() + " = " + wert
                                + " kann nicht gelöscht werden (ON DELETE RESTRICT): Sie wird in der Tabelle '"
                                + von.getName() + "' (Spalte " + r.getVonSpalte() + ") " + anzahl
                                + "-mal benutzt.\nLösche zuerst die abhängigen Zeilen dort. Es wurde nichts gelöscht.";
                    }
                }
            }
        }
        return null;
    }

    /** Prüft, ob ein Wert einer Spalte noch von anderen Tabellen benutzt wird (dann darf er nicht geändert werden). */
    private String pruefeNochBenutzt(int spaltenNr, String alterWert) {
        if (datenbank == null || alterWert.isEmpty()) {
            return null;
        }
        for (Relation r : datenbank.relationenZu(name, spalten.get(spaltenNr).getName())) {
            Table von = datenbank.findeTabelle(r.getVonTabelle());
            if (von == null) {
                continue;
            }
            int vi = von.spaltenIndex(r.getVonSpalte());
            if (vi < 0) {
                continue;
            }
            for (String[] z : von.getZeilen()) {
                if (z[vi].equals(alterWert)) {
                    int anzahl = 0;
                    for (String[] z2 : von.getZeilen()) {
                        if (z2[vi].equals(alterWert)) {
                            anzahl++;
                        }
                    }
                    return "Der Wert '" + alterWert + "' kann nicht geändert werden (ON UPDATE RESTRICT): "
                            + "Er wird in der Tabelle '" + von.getName() + "' (Spalte " + r.getVonSpalte()
                            + ") " + anzahl + "-mal benutzt.";
                }
            }
        }
        return null;
    }

    /** Gibt eine Fehlermeldung zurück, wenn die Spalte als Fremdschlüssel-Ziel benutzt wird, sonst null. */
    private String pruefeSpalteReferenziert(int nr) {
        if (datenbank == null) {
            return null;
        }
        List<Relation> liste = datenbank.relationenZu(name, spalten.get(nr).getName());
        if (liste.isEmpty()) {
            return null;
        }
        return "Die Spalte '" + spalten.get(nr).getName() + "' wird als Fremdschlüssel-Ziel benutzt ("
                + liste.get(0) + ").\nEntferne zuerst den Fremdschlüssel (Menü Tabelle > Fremdschlüssel entfernen...).";
    }

    /** Der nächste Wert für eine AUTO_INCREMENT-Spalte: größter Wert + 1. */
    private String naechsterZaehler(int spaltenNr) {
        long max = 0;
        for (String[] z : zeilen) {
            String s = z[spaltenNr];
            if (s != null && !s.isEmpty()) {
                try {
                    long wert = Long.parseLong(s);
                    if (wert > max) {
                        max = wert;
                    }
                } catch (NumberFormatException e) {
                    // wird ignoriert
                }
            }
        }
        return Long.toString(max + 1);
    }

    // ------------------------------------------------------------------
    // Spalten ändern
    // ------------------------------------------------------------------

    /** Fügt eine Spalte am Ende hinzu. Gibt Fehlermeldung oder null zurück. */
    public String spalteHinzufuegen(Column neu) {
        String fehler = pruefeEinzelneSpalte(neu);
        if (fehler != null) {
            return fehler;
        }
        if (spaltenIndex(neu.getName()) >= 0) {
            return "Eine Spalte '" + neu.getName() + "' gibt es schon.";
        }
        if (!zeilen.isEmpty() && neu.isPrimaerSchluessel() && !neu.isAutoZaehler()) {
            return "Die Tabelle hat schon Daten. Eine neue Spalte darf deshalb kein Primärschlüssel sein "
                    + "(außer AUTO_INCREMENT).";
        }
        if (!zeilen.isEmpty() && !neu.isAutoZaehler() && neu.isPflicht() && !neu.hatStandardwert()) {
            return "Die Tabelle hat schon Daten. Ein neues Pflichtfeld braucht einen Standardwert (DEFAULT) "
                    + "oder muss AUTO_INCREMENT sein.";
        }
        spalten.add(neu);
        int neuePos = spalten.size() - 1;
        long zaehler = 1;
        String vorgabe = "";
        if (!neu.isAutoZaehler() && neu.hatStandardwert()) {
            try {
                vorgabe = neu.getTyp().normalisiere(neu.getStandardwert(), neu);
            } catch (IllegalArgumentException e) {
                return "Der Standardwert passt nicht: " + e.getMessage();
            }
        }
        for (int i = 0; i < zeilen.size(); i++) {
            String[] alt = zeilen.get(i);
            String[] neueZeile = Arrays.copyOf(alt, alt.length + 1);
            neueZeile[neuePos] = neu.isAutoZaehler() ? Long.toString(zaehler++) : vorgabe;
            zeilen.set(i, neueZeile);
        }
        return null;
    }

    /** Benennt eine Spalte um. Gibt Fehlermeldung oder null zurück. */
    public String spalteUmbenennen(int nr, String neuerName) {
        if (nr < 0 || nr >= spalten.size()) {
            return "Diese Spalte gibt es nicht.";
        }
        String fehler = pruefeName(neuerName, "Spaltenname");
        if (fehler != null) {
            return fehler;
        }
        int vorhanden = spaltenIndex(neuerName);
        if (vorhanden >= 0 && vorhanden != nr) {
            return "Eine Spalte '" + neuerName + "' gibt es schon.";
        }
        String benutzt = pruefeSpalteReferenziert(nr);
        if (benutzt != null) {
            return benutzt;
        }
        spalten.get(nr).setName(neuerName);
        return null;
    }

    /** Löscht eine Spalte samt ihren Daten. Gibt Fehlermeldung oder null zurück. */
    public String spalteLoeschen(int nr) {
        if (nr < 0 || nr >= spalten.size()) {
            return "Diese Spalte gibt es nicht.";
        }
        if (spalten.size() == 1) {
            return "Die letzte Spalte kann nicht gelöscht werden. Lösche stattdessen die ganze Tabelle.";
        }
        String benutzt = pruefeSpalteReferenziert(nr);
        if (benutzt != null) {
            return benutzt;
        }
        spalten.remove(nr);
        for (int i = 0; i < zeilen.size(); i++) {
            String[] alt = zeilen.get(i);
            String[] neueZeile = new String[alt.length - 1];
            int p = 0;
            for (int j = 0; j < alt.length; j++) {
                if (j != nr) {
                    neueZeile[p++] = alt[j];
                }
            }
            zeilen.set(i, neueZeile);
        }
        return null;
    }
}