package mydatenbank.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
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
    TIME("TIME (HH:mm oder HH:mm:ss)"),
    DATETIME("DATETIME (yyyy-MM-dd HH:mm)"),
    BOOLEAN("BOOLEAN");

    private static final DateTimeFormatter ZEIT_AUSGABE = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter DATUM_ZEIT_AUSGABE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter[] ZEIT_FORMATTE = {
            DateTimeFormatter.ofPattern("H:mm:ss"),
            DateTimeFormatter.ofPattern("H:mm"),
            DateTimeFormatter.ofPattern("HH:mm:ss"),
            DateTimeFormatter.ofPattern("HH:mm")
    };
    private static final DateTimeFormatter[] DATUM_ZEIT_FORMATTE = {
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    };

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
     * Nutzt Länge (TEXT) und DECIMAL(p,s), wenn die Spalte das vorgibt.
     *
     * @throws IllegalArgumentException mit einer deutschen Fehlermeldung
     */
    public String normalisiere(String wert, Column spalte) {
        if (this == TEXT) {
            int laenge = spalte == null ? 0 : spalte.getLaenge();
            return normalisiere(wert, laenge);
        }
        if (this == DECIMAL) {
            int p = 0;
            int s = 0;
            if (spalte != null && spalte.hatDecimalFormat()) {
                p = spalte.getPraezision();
                s = spalte.getSkala();
            }
            return normalisiereDecimal(wert, p, s);
        }
        return normalisiere(wert, 0);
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
                return normalisiereDecimal(w, 0, 0);
            case DATE:
                try {
                    return LocalDate.parse(w).toString();
                } catch (DateTimeParseException e) {
                    throw new IllegalArgumentException("'" + w + "' ist kein Datum. Bitte so schreiben: 2026-12-31");
                }
            case TIME:
                return parseZeit(w).format(ZEIT_AUSGABE);
            case DATETIME:
                return parseDatumZeit(w).format(DATUM_ZEIT_AUSGABE);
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

    /**
     * Prüft eine Dezimalzahl. Ohne p (p <= 0) gilt wie bisher: jede gültige Zahl ist erlaubt.
     * Mit DECIMAL(p,s) darf die Zahl höchstens p Ziffern insgesamt und s Nachkommastellen haben.
     */
    public static String normalisiereDecimal(String wert, int praezision, int skala) {
        if (wert == null) {
            return "";
        }
        String w = wert.trim();
        if (w.isEmpty()) {
            return "";
        }
        BigDecimal zahl;
        try {
            zahl = new BigDecimal(w.replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("'" + w + "' ist keine Dezimalzahl.");
        }
        if (praezision <= 0) {
            return zahl.toPlainString();
        }
        // Überzählige Nullen am Ende (1.200) zählen nicht als extra Nachkommastellen.
        int echteNachkomma = zahl.stripTrailingZeros().scale();
        if (echteNachkomma < 0) {
            echteNachkomma = 0;
        }
        if (echteNachkomma > skala) {
            throw new IllegalArgumentException("Die Zahl '" + w + "' hat zu viele Nachkommastellen (höchstens "
                    + skala + " bei DECIMAL(" + praezision + "," + skala + ")).");
        }
        BigDecimal gesetzt = zahl.setScale(skala, RoundingMode.UNNECESSARY);
        if (gesetzt.precision() > praezision) {
            int vorKomma = praezision - skala;
            throw new IllegalArgumentException("Die Zahl '" + w + "' passt nicht in DECIMAL("
                    + praezision + "," + skala + "). Erlaubt sind höchstens " + vorKomma
                    + " Stellen vor dem Komma und " + skala + " Stellen danach.");
        }
        return gesetzt.toPlainString();
    }

    /** Liest eine Uhrzeit (14:30 oder 14:30:00). */
    public static LocalTime parseZeit(String wert) {
        String w = wert == null ? "" : wert.trim();
        for (DateTimeFormatter f : ZEIT_FORMATTE) {
            try {
                return LocalTime.parse(w, f);
            } catch (DateTimeParseException e) {
                // nächstes Format versuchen
            }
        }
        try {
            return LocalTime.parse(w);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("'" + w + "' ist keine Uhrzeit. Bitte so schreiben: 14:30 oder 14:30:00");
        }
    }

    /** Liest ein Datum mit Uhrzeit (2026-12-04 08:00 oder 2026-12-04 08:00:00, auch mit T). */
    public static LocalDateTime parseDatumZeit(String wert) {
        String w = wert == null ? "" : wert.trim().replace('T', ' ');
        for (DateTimeFormatter f : DATUM_ZEIT_FORMATTE) {
            try {
                return LocalDateTime.parse(w, f);
            } catch (DateTimeParseException e) {
                // nächstes Format versuchen
            }
        }
        throw new IllegalArgumentException("'" + w
                + "' ist kein Datum mit Uhrzeit. Bitte so schreiben: 2026-12-04 08:00 oder 2026-12-04 08:00:00");
    }

    /** Gibt true zurück, wenn der Wert zu diesem Typ passt (ohne DECIMAL-Stellenprüfung). */
    public boolean passt(String wert) {
        try {
            normalisiere(wert, 0);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Vergleicht zwei Werte typgerecht (für Filter).
     * @return negativ, 0 oder positiv; null, wenn der Vergleich nicht möglich ist
     */
    public Integer vergleicheWerte(String zelle, String wert) {
        if (zelle == null) {
            zelle = "";
        }
        if (wert == null) {
            wert = "";
        }
        try {
            switch (this) {
                case INT:
                case DECIMAL:
                    return Integer.valueOf(new BigDecimal(zelle.trim().replace(',', '.'))
                            .compareTo(new BigDecimal(wert.trim().replace(',', '.'))));
                case DATE:
                    return Integer.valueOf(LocalDate.parse(zelle.trim()).compareTo(LocalDate.parse(wert.trim())));
                case TIME:
                    return Integer.valueOf(parseZeit(zelle).compareTo(parseZeit(wert)));
                case DATETIME:
                    return Integer.valueOf(parseDatumZeit(zelle).compareTo(parseDatumZeit(wert)));
                case BOOLEAN:
                    return Integer.valueOf(Boolean.compare(istWahr(zelle), istWahr(wert)));
                default:
                    return Integer.valueOf(zelle.compareToIgnoreCase(wert));
            }
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Vergleich zum Sortieren: leere Werte zuerst, sonst typgerecht. */
    public int vergleicheZumSortieren(String a, String b) {
        boolean aLeer = a == null || a.trim().isEmpty() || "null".equalsIgnoreCase(a);
        boolean bLeer = b == null || b.trim().isEmpty() || "null".equalsIgnoreCase(b);
        if (aLeer && bLeer) {
            return 0;
        }
        if (aLeer) {
            return -1;
        }
        if (bLeer) {
            return 1;
        }
        Integer v = vergleicheWerte(a, b);
        if (v == null) {
            return a.compareToIgnoreCase(b);
        }
        return v.intValue();
    }

    private static boolean istWahr(String s) {
        if (s == null) {
            return false;
        }
        String k = s.trim().toLowerCase();
        return k.equals("true") || k.equals("wahr") || k.equals("ja") || k.equals("1");
    }

    /** Sucht den Typ zu einem gespeicherten Namen (zum Beispiel "INT"). */
    public static ColumnType vonName(String name) {
        if (name == null) {
            return TEXT;
        }
        String n = name.trim();
        // Auch Anzeigenamen wie "DATE (yyyy-MM-dd)" oder "DATETIME (...)" erkennen.
        for (ColumnType t : values()) {
            if (t.name().equalsIgnoreCase(n)) {
                return t;
            }
        }
        for (ColumnType t : values()) {
            if (n.toUpperCase().startsWith(t.name())) {
                return t;
            }
        }
        return TEXT;
    }
}
