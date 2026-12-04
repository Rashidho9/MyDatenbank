package mydatenbank.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Prüft alle Daten einer Datenbank, zum Beispiel direkt nach dem Öffnen.
 * Geprüft werden Datentyp, Pflichtfeld (NOT NULL), Primärschlüssel, UNIQUE und Fremdschlüssel.
 * Die Prüfung ändert und löscht nichts. Sie gibt nur eine Liste mit deutschen Meldungen zurück.
 * Eine leere Liste bedeutet: alles in Ordnung.
 */
public final class DatenPruefung {

    private DatenPruefung() {
    }

    /** Prüft alle Tabellen der Datenbank. Zeilennummern beginnen bei 1 (wie in der Anzeige). */
    public static List<String> pruefe(Database db) {
        List<String> probleme = new ArrayList<>();
        if (db == null) {
            return probleme;
        }
        for (Table t : db.getTabellen()) {
            pruefeTabelle(db, t, probleme);
        }
        return probleme;
    }

    private static void pruefeTabelle(Database db, Table t, List<String> probleme) {
        List<Column> spalten = t.getSpalten();
        List<String[]> zeilen = t.getZeilen();
        String tab = "Tabelle '" + t.getName() + "'";

        // 1. Jede Zelle: passt der Typ? Ist ein Pflichtfeld leer?
        for (int z = 0; z < zeilen.size(); z++) {
            String[] zeile = zeilen.get(z);
            for (int s = 0; s < spalten.size(); s++) {
                Column c = spalten.get(s);
                String wert = s < zeile.length && zeile[s] != null ? zeile[s] : "";
                String ort = tab + ", Zeile " + (z + 1) + ", Spalte '" + c.getName() + "': ";
                if (wert.trim().isEmpty()) {
                    if (c.isPflicht()) {
                        probleme.add(ort + "Der Wert fehlt, aber die Spalte ist ein Pflichtfeld (NOT NULL).");
                    }
                    continue;
                }
                try {
                    c.getTyp().normalisiere(wert, c);
                } catch (IllegalArgumentException e) {
                    probleme.add(ort + e.getMessage());
                }
            }
        }

        // 2. Primärschlüssel: kein Wert darf doppelt vorkommen (bei mehreren PK-Spalten zählt die Kombination)
        List<Integer> pk = new ArrayList<>();
        for (int s = 0; s < spalten.size(); s++) {
            if (spalten.get(s).isPrimaerSchluessel()) {
                pk.add(s);
            }
        }
        if (!pk.isEmpty()) {
            Map<String, Integer> gesehen = new HashMap<>();
            for (int z = 0; z < zeilen.size(); z++) {
                StringBuilder schluessel = new StringBuilder();
                for (int s : pk) {
                    schluessel.append(wert(zeilen.get(z), s)).append('\u0000');
                }
                Integer erste = gesehen.putIfAbsent(schluessel.toString(), z + 1);
                if (erste != null) {
                    probleme.add(tab + ", Zeile " + (z + 1) + ": Den Primärschlüssel "
                            + pkText(t, pk, zeilen.get(z)) + " gibt es schon in Zeile " + erste + ".");
                }
            }
        }

        // 3. UNIQUE: nicht leere Werte dürfen nur einmal vorkommen
        for (int s = 0; s < spalten.size(); s++) {
            Column c = spalten.get(s);
            if (!c.isEindeutig() || (c.isPrimaerSchluessel() && pk.size() == 1)) {
                continue; // ein einzelner PK wurde oben schon geprüft
            }
            Map<String, Integer> gesehen = new HashMap<>();
            for (int z = 0; z < zeilen.size(); z++) {
                String w = wert(zeilen.get(z), s);
                if (w.isEmpty()) {
                    continue;
                }
                Integer erste = gesehen.putIfAbsent(w, z + 1);
                if (erste != null) {
                    probleme.add(tab + ", Zeile " + (z + 1) + ", Spalte '" + c.getName() + "': Den Wert '" + w
                            + "' gibt es schon in Zeile " + erste + " (UNIQUE).");
                }
            }
        }

        // 4. Fremdschlüssel: gibt es die Zieltabelle, die Zielspalte und den Wert?
        for (int s = 0; s < spalten.size(); s++) {
            Column c = spalten.get(s);
            if (!c.hatFremdschluessel()) {
                continue;
            }
            String fk = tab + ", Spalte '" + c.getName() + "' (Fremdschlüssel auf " + c.getFkTabelle() + "."
                    + c.getFkSpalte() + "): ";
            Table ziel = db.findeTabelle(c.getFkTabelle());
            if (ziel == null) {
                probleme.add(fk + "Die Zieltabelle '" + c.getFkTabelle() + "' gibt es nicht. "
                        + "Die Werte können nicht geprüft werden.");
                continue;
            }
            int zi = ziel.spaltenIndex(c.getFkSpalte());
            if (zi < 0) {
                probleme.add(fk + "Die Zielspalte '" + c.getFkSpalte() + "' gibt es in '" + ziel.getName() + "' nicht.");
                continue;
            }
            Set<String> bekannt = new HashSet<>();
            for (String[] zz : ziel.getZeilen()) {
                bekannt.add(wert(zz, zi));
            }
            Map<String, Integer> gesehen = new HashMap<>();
            for (int z = 0; z < zeilen.size(); z++) {
                String w = wert(zeilen.get(z), s);
                if (w.isEmpty()) {
                    continue; // leer ist erlaubt (NULL)
                }
                if (!bekannt.contains(w)) {
                    probleme.add(fk + "Zeile " + (z + 1) + ": Den Wert '" + w + "' gibt es in der Zieltabelle nicht.");
                }
                // Bei 1:1 darf jeder Wert nur einmal vorkommen
                Integer erste = gesehen.putIfAbsent(w, z + 1);
                if (erste != null && c.getFkKardinalitaet() == Kardinalitaet.EINS_ZU_EINS) {
                    probleme.add(fk + "Zeile " + (z + 1) + ": Bei einer 1:1-Beziehung kommt der Wert '" + w
                            + "' mehrfach vor (zuerst in Zeile " + erste + ").");
                }
            }
        }
    }

    private static String wert(String[] zeile, int s) {
        return s < zeile.length && zeile[s] != null ? zeile[s] : "";
    }

    private static String pkText(Table t, List<Integer> pk, String[] zeile) {
        StringBuilder sb = new StringBuilder();
        for (int s : pk) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(t.getSpalten().get(s).getName()).append(" = ").append(wert(zeile, s));
        }
        return sb.toString();
    }
}
