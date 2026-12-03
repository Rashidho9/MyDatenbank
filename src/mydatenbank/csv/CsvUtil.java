package mydatenbank.csv;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Kleine Hilfsklasse zum Lesen und Schreiben von CSV-Dateien (UTF-8).
 * Sie versteht Anführungszeichen, doppelte Anführungszeichen und Zeilenumbrüche in Feldern.
 */
public final class CsvUtil {

    private CsvUtil() {
    }

    /** Liest eine ganze Datei als UTF-8-Text (ein BOM am Anfang wird entfernt). */
    public static String liesText(Path datei) throws IOException {
        String text = new String(Files.readAllBytes(datei), StandardCharsets.UTF_8);
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
            text = text.substring(1);
        }
        return text;
    }

    /** Rät das Trennzeichen: Semikolon oder Komma, je nach erster Zeile. */
    public static char erkenneTrennzeichen(String text) {
        int ende = text.indexOf('\n');
        String erste = ende < 0 ? text : text.substring(0, ende);
        int semikolon = 0;
        int komma = 0;
        boolean inAnfuehrung = false;
        for (int i = 0; i < erste.length(); i++) {
            char c = erste.charAt(i);
            if (c == '"') {
                inAnfuehrung = !inAnfuehrung;
            } else if (!inAnfuehrung) {
                if (c == ';') {
                    semikolon++;
                } else if (c == ',') {
                    komma++;
                }
            }
        }
        return komma > semikolon ? ',' : ';';
    }

    /** Zerlegt CSV-Text in Datensätze. Ganz leere Zeilen werden übersprungen. */
    public static List<String[]> parse(String text, char trenner) {
        List<String[]> ergebnis = new ArrayList<>();
        List<String> felder = new ArrayList<>();
        StringBuilder feld = new StringBuilder();
        boolean inAnfuehrung = false;
        boolean feldWarInAnfuehrung = false;
        int n = text.length();
        for (int i = 0; i < n; i++) {
            char c = text.charAt(i);
            if (inAnfuehrung) {
                if (c == '"') {
                    if (i + 1 < n && text.charAt(i + 1) == '"') {
                        feld.append('"');
                        i++;
                    } else {
                        inAnfuehrung = false;
                    }
                } else {
                    feld.append(c);
                }
            } else if (c == '"') {
                inAnfuehrung = true;
                feldWarInAnfuehrung = true;
            } else if (c == trenner) {
                felder.add(feld.toString());
                feld.setLength(0);
                feldWarInAnfuehrung = false;
            } else if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < n && text.charAt(i + 1) == '\n') {
                    i++;
                }
                zeileAbschliessen(ergebnis, felder, feld, feldWarInAnfuehrung);
                feldWarInAnfuehrung = false;
            } else {
                feld.append(c);
            }
        }
        // letzte Zeile ohne Zeilenumbruch am Ende
        if (feld.length() > 0 || !felder.isEmpty() || feldWarInAnfuehrung) {
            zeileAbschliessen(ergebnis, felder, feld, feldWarInAnfuehrung);
        }
        return ergebnis;
    }

    private static void zeileAbschliessen(List<String[]> ergebnis, List<String> felder,
                                          StringBuilder feld, boolean warInAnfuehrung) {
        if (felder.isEmpty() && feld.length() == 0 && !warInAnfuehrung) {
            return; // leere Zeile
        }
        felder.add(feld.toString());
        ergebnis.add(felder.toArray(new String[0]));
        felder.clear();
        feld.setLength(0);
    }

    /** Baut eine CSV-Zeile aus Feldern (ohne Zeilenumbruch am Ende). */
    public static String zeile(String[] felder, char trenner) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < felder.length; i++) {
            if (i > 0) {
                sb.append(trenner);
            }
            String f = felder[i] == null ? "" : felder[i];
            boolean quote = f.indexOf(trenner) >= 0 || f.indexOf('"') >= 0
                    || f.indexOf('\n') >= 0 || f.indexOf('\r') >= 0
                    || (felder.length == 1 && f.isEmpty());
            if (quote) {
                sb.append('"').append(f.replace("\"", "\"\"")).append('"');
            } else {
                sb.append(f);
            }
        }
        return sb.toString();
    }

    /** Schreibt Datensätze als UTF-8-Datei (ohne BOM, Zeilenende \r\n). */
    public static void schreibe(Path datei, List<String[]> datensaetze, char trenner) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (String[] d : datensaetze) {
            sb.append(zeile(d, trenner)).append("\r\n");
        }
        Files.write(datei, sb.toString().getBytes(StandardCharsets.UTF_8));
    }
}