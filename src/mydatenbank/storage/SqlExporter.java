package mydatenbank.storage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.Database;
import mydatenbank.model.Kardinalitaet;
import mydatenbank.model.Table;

/**
 * Erzeugt aus einer Datenbank ein SQL-Skript für MySQL (CREATE TABLE und INSERT).
 * Die Klasse hat keine Oberfläche, deshalb kann man sie gut mit JUnit testen.
 *
 * Reihenfolge: Zuerst kommen die Elterntabellen, dann die Kindtabellen mit Fremdschlüssel.
 * So kann MySQL jeden Fremdschlüssel sofort prüfen.
 */
public final class SqlExporter {

    /** DECIMAL ohne p,s wird in MySQL als DECIMAL(20,6) angelegt (MySQL hätte sonst DECIMAL(10,0)). */
    static final String DECIMAL_OHNE_FORMAT = "DECIMAL(20,6)";
    /** Ab dieser Länge wird TEXT nicht mehr als VARCHAR(n), sondern als TEXT angelegt. */
    static final int MAX_VARCHAR = 2000;

    private SqlExporter() {
    }

    /** Schreibt das SQL-Skript als UTF-8-Datei. */
    public static void schreibe(Database db, Path datei) throws IOException {
        Files.write(datei, erzeuge(db).getBytes(StandardCharsets.UTF_8));
    }

    /** Erzeugt das ganze SQL-Skript als Text. */
    public static String erzeuge(Database db) {
        StringBuilder sb = new StringBuilder();
        List<Table> reihenfolge = new ArrayList<>();
        boolean kreis = sortiereNachFremdschluesseln(db, reihenfolge);

        sb.append("-- SQL-Export aus My Datenbank\n");
        sb.append("-- Datenbank: ").append(db.getName()).append("\n");
        sb.append("-- Für MySQL 8. Ausführen zum Beispiel in MySQL Workbench.\n\n");
        sb.append("CREATE DATABASE IF NOT EXISTS ").append(name(db.getName()))
                .append(" DEFAULT CHARACTER SET utf8mb4;\n");
        sb.append("USE ").append(name(db.getName())).append(";\n\n");
        if (kreis) {
            // Bei Fremdschlüsseln im Kreis (oder auf die eigene Tabelle) gibt es keine sichere Reihenfolge.
            sb.append("-- Hinweis: Es gibt Fremdschlüssel im Kreis. Darum wird die Prüfung kurz ausgeschaltet.\n");
            sb.append("SET FOREIGN_KEY_CHECKS = 0;\n\n");
        }

        // Alte Tabellen löschen: Kinder zuerst (umgekehrte Reihenfolge)
        for (int i = reihenfolge.size() - 1; i >= 0; i--) {
            sb.append("DROP TABLE IF EXISTS ").append(name(reihenfolge.get(i).getName())).append(";\n");
        }
        sb.append("\n");

        for (Table t : reihenfolge) {
            sb.append(createTable(t)).append("\n");
        }
        for (Table t : reihenfolge) {
            if (t.getZeilen().isEmpty()) {
                continue;
            }
            sb.append("-- Daten für ").append(t.getName()).append("\n");
            for (String[] zeile : t.getZeilen()) {
                sb.append(insert(t, zeile)).append("\n");
            }
            sb.append("\n");
        }
        if (kreis) {
            sb.append("SET FOREIGN_KEY_CHECKS = 1;\n");
        }
        return sb.toString();
    }

    /** Baut den CREATE-TABLE-Befehl für eine Tabelle. */
    public static String createTable(Table t) {
        List<String> zeilen = new ArrayList<>();
        List<String> pk = new ArrayList<>();
        for (Column c : t.getSpalten()) {
            StringBuilder s = new StringBuilder("    ");
            s.append(name(c.getName())).append(" ").append(sqlTyp(c));
            if (c.isPflicht()) {
                s.append(" NOT NULL");
            }
            if (c.isAutoZaehler()) {
                s.append(" AUTO_INCREMENT");
            }
            // UNIQUE: auch bei einer 1:1-Beziehung (jeder Wert darf nur einmal vorkommen)
            boolean einsZuEins = c.hatFremdschluessel() && c.getFkKardinalitaet() == Kardinalitaet.EINS_ZU_EINS;
            if ((c.isEindeutig() || einsZuEins) && !c.isPrimaerSchluessel()) {
                s.append(" UNIQUE");
            }
            // MySQL erlaubt bei TEXT keinen einfachen DEFAULT-Wert, deshalb nur bei anderen Typen.
            if (c.hatStandardwert() && !c.isAutoZaehler() && !sqlTyp(c).equals("TEXT")) {
                s.append(" DEFAULT ").append(wert(c, c.getStandardwert()));
            }
            zeilen.add(s.toString());
            if (c.isPrimaerSchluessel()) {
                pk.add(name(c.getName()));
            }
        }
        if (!pk.isEmpty()) {
            zeilen.add("    PRIMARY KEY (" + String.join(", ", pk) + ")");
        }
        for (Column c : t.getSpalten()) {
            if (c.hatFremdschluessel()) {
                // Das Programm prüft wie RESTRICT: benutzte Werte dürfen nicht gelöscht oder geändert werden.
                zeilen.add("    CONSTRAINT " + name("fk_" + t.getName() + "_" + c.getName())
                        + " FOREIGN KEY (" + name(c.getName()) + ") REFERENCES " + name(c.getFkTabelle())
                        + " (" + name(c.getFkSpalte()) + ") ON DELETE RESTRICT ON UPDATE RESTRICT");
            }
        }
        return "CREATE TABLE " + name(t.getName()) + " (\n" + String.join(",\n", zeilen) + "\n);\n";
    }

    /** Baut einen INSERT-Befehl für eine Zeile. Leere Werte werden zu NULL. */
    public static String insert(Table t, String[] zeile) {
        List<String> spalten = new ArrayList<>();
        List<String> werte = new ArrayList<>();
        for (int i = 0; i < t.getSpalten().size(); i++) {
            Column c = t.getSpalten().get(i);
            spalten.add(name(c.getName()));
            String w = i < zeile.length ? zeile[i] : "";
            werte.add(wert(c, w));
        }
        return "INSERT INTO " + name(t.getName()) + " (" + String.join(", ", spalten) + ") VALUES ("
                + String.join(", ", werte) + ");";
    }

    /** Übersetzt den Typ von My Datenbank in einen MySQL-Typ. */
    public static String sqlTyp(Column c) {
        switch (c.getTyp()) {
            case INT:
                return "INT";
            case DECIMAL:
                return c.hatDecimalFormat() ? "DECIMAL(" + c.getPraezision() + "," + c.getSkala() + ")"
                        : DECIMAL_OHNE_FORMAT;
            case TEXT:
                int n = c.getLaenge() > 0 ? c.getLaenge() : 255;
                // Schlüssel-Spalten brauchen in MySQL VARCHAR (TEXT geht dort nicht ohne Präfix)
                boolean schluessel = c.isPrimaerSchluessel() || c.isEindeutig() || c.hatFremdschluessel();
                if (n > MAX_VARCHAR && !schluessel) {
                    return "TEXT";
                }
                return "VARCHAR(" + n + ")";
            case DATE:
                return "DATE";
            case TIME:
                return "TIME";
            case DATETIME:
                return "DATETIME";
            case BOOLEAN:
                return "BOOLEAN";
            default:
                return "TEXT";
        }
    }

    /** Schreibt einen Wert als SQL: Zahlen ohne Anführungszeichen, Text mit '...', leer = NULL. */
    static String wert(Column c, String w) {
        if (w == null || w.trim().isEmpty()) {
            return "NULL";
        }
        ColumnType typ = c.getTyp();
        if (typ == ColumnType.INT || typ == ColumnType.DECIMAL) {
            String zahl = w.trim().replace(',', '.');
            if (zahl.matches("-?[0-9]+(\\.[0-9]+)?")) {
                return zahl;
            }
        }
        if (typ == ColumnType.BOOLEAN) {
            String k = w.trim().toLowerCase();
            if (k.equals("true") || k.equals("1") || k.equals("ja") || k.equals("wahr")) {
                return "TRUE";
            }
            if (k.equals("false") || k.equals("0") || k.equals("nein") || k.equals("falsch")) {
                return "FALSE";
            }
        }
        return text(w);
    }

    /**
     * Setzt einen Text in einfache Anführungszeichen und maskiert (escape) Sonderzeichen.
     * Wichtig gegen kaputte Befehle: ' wird zu '' und \ wird zu \\.
     */
    static String text(String w) {
        StringBuilder sb = new StringBuilder("'");
        for (int i = 0; i < w.length(); i++) {
            char ch = w.charAt(i);
            switch (ch) {
                case '\'':
                    sb.append("''");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\0':
                    sb.append("\\0");
                    break;
                default:
                    sb.append(ch);
            }
        }
        return sb.append("'").toString();
    }

    /** Setzt einen Namen in Backticks, zum Beispiel `kunde`. */
    static String name(String n) {
        return "`" + n.replace("`", "``") + "`";
    }

    /**
     * Sortiert die Tabellen so, dass jede Tabelle nach den Tabellen kommt, auf die sie zeigt.
     * (Das nennt man topologische Sortierung.)
     *
     * @return true, wenn es Fremdschlüssel im Kreis oder auf die eigene Tabelle gibt
     */
    static boolean sortiereNachFremdschluesseln(Database db, List<Table> ergebnis) {
        List<Table> offen = new ArrayList<>(db.getTabellen());
        boolean kreis = false;
        while (!offen.isEmpty()) {
            Table naechste = null;
            for (Table t : offen) {
                if (alleElternSchonDa(db, t, ergebnis)) {
                    naechste = t;
                    break;
                }
            }
            if (naechste == null) {
                // Kreis: die erste offene Tabelle trotzdem nehmen
                kreis = true;
                naechste = offen.get(0);
            }
            ergebnis.add(naechste);
            offen.remove(naechste);
        }
        // Ein Fremdschlüssel auf die eigene Tabelle zählt auch als Kreis
        for (Table t : db.getTabellen()) {
            for (Column c : t.getSpalten()) {
                if (c.hatFremdschluessel() && c.getFkTabelle().equalsIgnoreCase(t.getName())) {
                    kreis = true;
                }
            }
        }
        return kreis;
    }

    private static boolean alleElternSchonDa(Database db, Table t, List<Table> schonDa) {
        for (Column c : t.getSpalten()) {
            if (!c.hatFremdschluessel()) {
                continue;
            }
            Table eltern = db.findeTabelle(c.getFkTabelle());
            if (eltern == null || eltern == t) {
                continue; // fehlende Tabelle oder eigene Tabelle blockiert nicht
            }
            if (!schonDa.contains(eltern)) {
                return false;
            }
        }
        return true;
    }
}
