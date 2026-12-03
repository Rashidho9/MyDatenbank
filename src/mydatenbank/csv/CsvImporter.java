package mydatenbank.csv;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.Database;
import mydatenbank.model.Kardinalitaet;
import mydatenbank.model.Table;

/**
 * Übernimmt CSV-Datensätze in eine Tabelle.
 * Der erste Datensatz ist immer die Kopfzeile mit den Spaltennamen.
 * In der Kopfzeile sind Markierungen erlaubt, zum Beispiel:
 *   person_id[PK]
 *   person[FK:person.person_id]
 *   person[FK:person.person_id:1:1]
 * Groß- und Kleinschreibung der Wörter PK und FK ist egal, Leerzeichen auch.
 */
public final class CsvImporter {

    private CsvImporter() {
    }

    /** Ergebnis eines Imports: wie viele Zeilen geklappt haben und was schiefging. */
    public static class Ergebnis {
        public int importiert;
        public int fehlgeschlagen;
        public final List<String> fehler = new ArrayList<>();
        public String hinweis = "";
        /** Die ausgewertete Kopfzeile (nach dem Import als neue Tabelle). */
        public List<KopfFeld> kopfFelder = new ArrayList<>();
    }

    /**
     * Ein Feld der Kopfzeile: der echte Spaltenname und optionale Markierungen.
     * [PK] macht die Spalte zum Primärschlüssel. [FK:tabelle.spalte] setzt einen Fremdschlüssel
     * (Kardinalität 1:n, oder 1:1 wenn ":1:1" am Ende steht).
     */
    public static class KopfFeld {
        public String name = "";
        public boolean primaerSchluessel;
        public String fkTabelle = "";
        public String fkSpalte = "";
        public Kardinalitaet fkKardinalitaet = Kardinalitaet.EINS_ZU_N;

        public boolean hatFremdschluessel() {
            return fkTabelle != null && !fkTabelle.isEmpty() && fkSpalte != null && !fkSpalte.isEmpty();
        }
    }

    // FK:tabelle.spalte oder FK:tabelle.spalte:1:1 / 1:n, mit beliebigen Leerzeichen
    private static final Pattern FK_MUSTER = Pattern.compile(
            "^\\s*FK\\s*:\\s*([A-Za-z_][A-Za-z0-9_]*)\\s*\\.\\s*([A-Za-z_][A-Za-z0-9_]*)"
                    + "(?:\\s*:\\s*(1\\s*:\\s*[1nN]))?\\s*$",
            Pattern.CASE_INSENSITIVE);

    /**
     * Liest den Spaltennamen und die Markierungen [PK] / [FK:...] aus einem Kopf-Feld.
     * Unbekannte Klammern werden abgetrennt und ignoriert. Der Name bleibt ohne Klammern übrig.
     */
    public static KopfFeld parseKopfFeld(String roh) {
        KopfFeld feld = new KopfFeld();
        if (roh == null) {
            return feld;
        }
        String s = roh.trim();
        StringBuilder nameTeil = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            int auf = s.indexOf('[', i);
            if (auf < 0) {
                nameTeil.append(s.substring(i));
                break;
            }
            nameTeil.append(s.substring(i, auf));
            int zu = s.indexOf(']', auf + 1);
            if (zu < 0) {
                // keine schließende Klammer: Rest gehört zum Namen
                nameTeil.append(s.substring(auf));
                break;
            }
            wendeMarkerAn(feld, s.substring(auf + 1, zu));
            i = zu + 1;
        }
        feld.name = nameTeil.toString().trim();
        return feld;
    }

    /** Wertet eine einzelne Markierung zwischen den eckigen Klammern aus. */
    private static void wendeMarkerAn(KopfFeld feld, String inhalt) {
        String m = inhalt.trim();
        if (m.equalsIgnoreCase("PK")) {
            feld.primaerSchluessel = true;
            return;
        }
        Matcher treffer = FK_MUSTER.matcher(m);
        if (treffer.matches()) {
            feld.fkTabelle = treffer.group(1);
            feld.fkSpalte = treffer.group(2);
            String k = treffer.group(3);
            if (k != null && k.replaceAll("\\s+", "").equalsIgnoreCase("1:1")) {
                feld.fkKardinalitaet = Kardinalitaet.EINS_ZU_EINS;
            } else {
                feld.fkKardinalitaet = Kardinalitaet.EINS_ZU_N;
            }
        }
        // unbekannte Markierungen werden still ignoriert
    }

    /** Baut den Kopftext für den Export, zum Beispiel "person_id[PK]" oder "person[FK:person.person_id]". */
    public static String kopfMitMarkern(Column c) {
        StringBuilder sb = new StringBuilder(c.getName());
        if (c.isPrimaerSchluessel()) {
            sb.append("[PK]");
        }
        if (c.hatFremdschluessel()) {
            sb.append("[FK:").append(c.getFkTabelle()).append('.').append(c.getFkSpalte());
            if (c.getFkKardinalitaet() == Kardinalitaet.EINS_ZU_EINS) {
                sb.append(":1:1");
            }
            sb.append(']');
        }
        return sb.toString();
    }

    /**
     * Importiert Datensätze in eine bestehende Tabelle.
     * Die Spalten der CSV-Datei werden über die Namen zugeordnet (Groß-/Kleinschreibung egal).
     * Markierungen wie [PK] oder [FK:...] in der Kopfzeile werden vorher entfernt.
     * Spalten der Tabelle, die in der CSV fehlen, bleiben leer.
     */
    public static Ergebnis importiereInTabelle(Table tabelle, List<String[]> datensaetze) {
        Ergebnis erg = new Ergebnis();
        if (datensaetze.isEmpty()) {
            erg.hinweis = "Die Datei ist leer.";
            return erg;
        }
        String[] kopf = datensaetze.get(0);
        int[] zuordnung = new int[kopf.length]; // CSV-Spalte -> Tabellen-Spalte (oder -1)
        int treffer = 0;
        StringBuilder unbekannt = new StringBuilder();
        for (int i = 0; i < kopf.length; i++) {
            KopfFeld kf = parseKopfFeld(kopf[i]);
            zuordnung[i] = tabelle.spaltenIndex(kf.name);
            if (zuordnung[i] >= 0) {
                treffer++;
            } else {
                if (unbekannt.length() > 0) {
                    unbekannt.append(", ");
                }
                unbekannt.append(kopf[i]);
            }
        }
        if (treffer == 0) {
            erg.hinweis = "Kein Spaltenname in der Kopfzeile passt zur Tabelle '" + tabelle.getName() + "'.";
            return erg;
        }
        if (unbekannt.length() > 0) {
            erg.hinweis = "Diese Spalten der Datei gibt es in der Tabelle nicht und wurden ignoriert: " + unbekannt;
        }
        int anzahlSpalten = tabelle.getSpalten().size();
        for (int z = 1; z < datensaetze.size(); z++) {
            String[] satz = datensaetze.get(z);
            String[] werte = new String[anzahlSpalten];
            for (int i = 0; i < werte.length; i++) {
                werte[i] = "";
            }
            for (int i = 0; i < satz.length && i < zuordnung.length; i++) {
                if (zuordnung[i] >= 0) {
                    werte[zuordnung[i]] = satz[i];
                }
            }
            String fehler = tabelle.zeileHinzufuegen(werte);
            if (fehler == null) {
                erg.importiert++;
            } else {
                erg.fehlgeschlagen++;
                if (erg.fehler.size() < 10) {
                    erg.fehler.add("Zeile " + (z + 1) + ": " + fehler);
                }
            }
        }
        return erg;
    }

    /**
     * Baut aus den Datensätzen eine neue Tabelle. Die Kopfzeile liefert die Spaltennamen,
     * die Typen werden aus den Werten erraten (INT, DECIMAL, DATE, BOOLEAN, sonst TEXT).
     * [PK] in der Kopfzeile macht die Spalte zum Primärschlüssel (und zum Pflichtfeld).
     * Fremdschlüssel aus [FK:...] werden erst nach dem Einfügen in die Datenbank gesetzt
     * (siehe wendeFremdschluesselAn).
     * Entscheidung zur referentiellen Integrität beim Import:
     * Beim Import in eine bestehende Tabelle prüft zeileHinzufuegen jeden Wert sofort
     * (FK, UNIQUE, PK). Verletzungen stehen in erg.fehler (die ersten 10), die Tabelle bleibt erhalten.
     * Beim Import als neue Tabelle werden die Zeilen zuerst ohne FK-Prüfung geladen
     * (die Tabelle ist noch in keiner Datenbank). Die FK-Prüfung kommt danach in
     * wendeFremdschluesselAn. So bleibt die Reihenfolge person/termin vor buchung gültig:
     * Zuerst die Elterntabellen importieren, dann die Kind-Tabelle. Fehlt die Elterntabelle
     * oder ein Wert, wird der Fremdschlüssel nicht gesetzt, die Daten bleiben aber erhalten.
     */
    public static Table neueTabelleAusCsv(String tabellenName, List<String[]> datensaetze, Ergebnis erg) {
        Table tabelle = new Table(tabellenName);
        if (datensaetze.isEmpty()) {
            erg.hinweis = "Die Datei ist leer.";
            return null;
        }
        String[] kopf = datensaetze.get(0);
        List<String> namen = new ArrayList<>();
        List<KopfFeld> felder = new ArrayList<>();
        for (int i = 0; i < kopf.length; i++) {
            KopfFeld kf = parseKopfFeld(kopf[i]);
            kf.name = saubererName(kf.name, i, namen);
            namen.add(kf.name);
            felder.add(kf);
        }
        erg.kopfFelder = felder;
        for (int i = 0; i < namen.size(); i++) {
            ColumnType typ = rateTyp(datensaetze, i);
            int laenge = 0;
            if (typ == ColumnType.TEXT) {
                int max = 0;
                for (int z = 1; z < datensaetze.size(); z++) {
                    String[] satz = datensaetze.get(z);
                    if (i < satz.length && satz[i].length() > max) {
                        max = satz[i].length();
                    }
                }
                laenge = Math.max(50, Math.min(10000, max));
            }
            boolean pk = felder.get(i).primaerSchluessel;
            tabelle.getSpalten().add(new Column(namen.get(i), typ, laenge, pk, pk, false));
        }
        int anzahlSpalten = namen.size();
        for (int z = 1; z < datensaetze.size(); z++) {
            String[] satz = datensaetze.get(z);
            String[] werte = new String[anzahlSpalten];
            for (int i = 0; i < anzahlSpalten; i++) {
                werte[i] = i < satz.length ? satz[i] : "";
            }
            String fehler = tabelle.zeileHinzufuegen(werte);
            if (fehler == null) {
                erg.importiert++;
            } else {
                erg.fehlgeschlagen++;
                if (erg.fehler.size() < 10) {
                    erg.fehler.add("Zeile " + (z + 1) + ": " + fehler);
                }
            }
        }
        return tabelle;
    }

    /**
     * Setzt die Fremdschlüssel aus der Kopfzeile, nachdem die Tabelle in der Datenbank liegt.
     * Fehlt die Zieltabelle (oder passt der Schlüssel nicht), bleibt die Tabelle erhalten.
     * Der Hinweis in erg sagt dann, welcher Fremdschlüssel nicht gesetzt werden konnte.
     */
    public static void wendeFremdschluesselAn(Database db, Table tabelle, Ergebnis erg) {
        if (db == null || tabelle == null || erg == null || erg.kopfFelder == null) {
            return;
        }
        List<String> hinweise = new ArrayList<>();
        if (erg.hinweis != null && !erg.hinweis.isEmpty()) {
            hinweise.add(erg.hinweis);
        }
        for (KopfFeld kf : erg.kopfFelder) {
            if (!kf.hatFremdschluessel()) {
                continue;
            }
            int nr = tabelle.spaltenIndex(kf.name);
            if (nr < 0) {
                continue;
            }
            Column c = tabelle.getSpalten().get(nr);
            String f = db.fremdschluesselSetzen(tabelle, c, kf.fkTabelle, kf.fkSpalte, kf.fkKardinalitaet);
            if (f != null) {
                hinweise.add("Der Fremdschlüssel für die Spalte '" + kf.name + "' (zeigt auf "
                        + kf.fkTabelle + "." + kf.fkSpalte + ") konnte nicht gesetzt werden: " + f
                        + " Importiere zuerst die Elterntabelle '" + kf.fkTabelle
                        + "' (mit Primärschlüssel '" + kf.fkSpalte
                        + "') und setze den Fremdschlüssel danach über das Menü Tabelle > Fremdschlüssel festlegen..., "
                        + "oder importiere die Tabellen in dieser Reihenfolge: zuerst die Elterntabellen, dann diese Datei.");
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < hinweise.size(); i++) {
            if (i > 0) {
                sb.append("\n");
            }
            sb.append(hinweise.get(i));
        }
        erg.hinweis = sb.toString();
    }

    /** Macht aus einer Kopfzeile einen erlaubten, eindeutigen Spaltennamen. */
    private static String saubererName(String roh, int nr, List<String> schonVergeben) {
        String name = roh == null ? "" : roh.trim().replaceAll("[^A-Za-z0-9_]", "_");
        if (name.isEmpty()) {
            name = "Spalte" + (nr + 1);
        }
        if (!Character.isLetter(name.charAt(0)) && name.charAt(0) != '_') {
            name = "_" + name;
        }
        if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) {
            name = "Spalte" + (nr + 1);
        }
        if (name.length() > 60) {
            name = name.substring(0, 60);
        }
        String kandidat = name;
        int zaehler = 2;
        while (enthaeltIgnoriereGross(schonVergeben, kandidat)) {
            kandidat = name + "_" + zaehler++;
        }
        return kandidat;
    }

    private static boolean enthaeltIgnoriereGross(List<String> liste, String s) {
        for (String x : liste) {
            if (x.equalsIgnoreCase(s)) {
                return true;
            }
        }
        return false;
    }

    /** Rät den Typ einer CSV-Spalte: der erste Typ, zu dem alle nicht leeren Werte passen. */
    private static ColumnType rateTyp(List<String[]> datensaetze, int spalte) {
        ColumnType[] reihenfolge = { ColumnType.INT, ColumnType.DECIMAL, ColumnType.DATE, ColumnType.TIME,
                ColumnType.DATETIME, ColumnType.BOOLEAN };
        boolean hatWerte = false;
        for (int z = 1; z < datensaetze.size(); z++) {
            String[] satz = datensaetze.get(z);
            if (spalte < satz.length && !satz[spalte].trim().isEmpty()) {
                hatWerte = true;
                break;
            }
        }
        if (!hatWerte) {
            return ColumnType.TEXT;
        }
        for (ColumnType typ : reihenfolge) {
            boolean alleOk = true;
            for (int z = 1; z < datensaetze.size() && alleOk; z++) {
                String[] satz = datensaetze.get(z);
                if (spalte < satz.length && !satz[spalte].trim().isEmpty() && !typ.passt(satz[spalte])) {
                    alleOk = false;
                }
            }
            if (alleOk) {
                return typ;
            }
        }
        return ColumnType.TEXT;
    }
}