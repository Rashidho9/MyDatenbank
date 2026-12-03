package mydatenbank.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/**
 * Die Datentypen, die "My Datenbank" kennt.
 * Alle Werte werden intern als Text (String) gespeichert.
 * Ein leerer Text bedeutet "kein Wert" (NULL).
 */
public enum ColumnType {

    INT("INT"),
    DECIMAL("DECIMAL"),
    TEXT("TEXT"),
    DATE("DATE (yyyy-MM-dd)"),
    BOOLEAN("BOOLEAN");

    private final String anzeige;

    ColumnType(String anzeige) {
        this.anzeige = anzeige;
    }

    /** Text für die Anzeige in Listen. */
    public String getAnzeige() {
        return anzeige;
    }

    /**
     * Prüft einen Wert und gibt ihn in einheitlicher Schreibweise zurück.
     * Ein leerer Wert ist hier immer erlaubt (Pflichtfelder prüft die Tabelle).
     *
     * @param wert   der eingegebene Text
     * @param laenge maximale Länge (nur für TEXT wichtig)
     * @throws IllegalArgumentException mit einer deutschen Fehlermeldung
     */
    public String normalisiere(String wert, int laenge) {
        if (wert == null) {
            return "";
        }
        String w = wert.trim();
        // Bei TEXT bleiben Leerzeichen am Rand erhalten, nur ein ganz leerer Text zählt als leer.
        if (this == TEXT) {
            if (wert.trim().isEmpty()) {
                return "";
            }
            if (laenge > 0 && wert.length() > laenge) {
                throw new IllegalArgumentException("Der Text ist zu lang (höchstens " + laenge + " Zeichen).");
            }
            return wert;
        }
        if (w.isEmpty()) {
            return "";
        }
        switch (this) {
            case INT:
                try {
                    return Long.toString(Long.parseLong(w));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("'" + w + "' ist keine ganze Zahl.");
                }
            case DECIMAL:
                try {
                    // Ein Komma wird wie ein Punkt behandelt.
                    return new BigDecimal(w.replace(',', '.')).toPlainString();
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("'" + w + "' ist keine Dezimalzahl.");
                }
            case DATE:
                try {
                    return LocalDate.parse(w).toString();
                } catch (DateTimeParseException e) {
                    throw new IllegalArgumentException("'" + w + "' ist kein Datum. Bitte so schreiben: 2026-12-31");
                }
            case BOOLEAN:
                String k = w.toLowerCase();
                if (k.equals("true") || k.equals("wahr") || k.equals("ja") || k.equals("1")) {
                    return "true";
                }
                if (k.equals("false") || k.equals("falsch") || k.equals("nein") || k.equals("0")) {
                    return "false";
                }
                throw new IllegalArgumentException("'" + w + "' ist kein Ja/Nein-Wert. Erlaubt: true oder false.");
            default:
                return wert;
        }
    }

    /** Gibt true zurück, wenn der Wert zu diesem Typ passt. */
    public boolean passt(String wert) {
        try {
            normalisiere(wert, 0);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** Sucht den Typ zu einem gespeicherten Namen (zum Beispiel "INT"). */
    public static ColumnType vonName(String name) {
        for (ColumnType t : values()) {
            if (t.name().equalsIgnoreCase(name)) {
                return t;
            }
        }
        return TEXT;
    }
}