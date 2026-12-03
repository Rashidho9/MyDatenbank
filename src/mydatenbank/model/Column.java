package mydatenbank.model;

/**
 * Beschreibt eine Spalte einer Tabelle.
 * Ein Fremdschlüssel besteht aus fkTabelle, fkSpalte und fkKardinalitaet.
 * Ist fkTabelle leer, hat die Spalte keinen Fremdschlüssel.
 * Die Länge gilt für TEXT (Zeichen). Bei DECIMAL steht dort wahlweise p,s
 * (zum Beispiel 8,2). Der Standardwert (DEFAULT) wird bei neuen Zeilen
 * eingesetzt, wenn die Zelle leer bleibt.
 */
public class Column {

    private String name;
    private ColumnType typ;
    private int laenge;            // nur für TEXT wichtig
    private boolean primaerSchluessel;
    private boolean pflicht;       // NOT NULL
    private boolean autoZaehler;   // AUTO_INCREMENT (nur INT und Primärschlüssel)
    private String fkTabelle = ""; // Fremdschlüssel zeigt auf diese Tabelle
    private String fkSpalte = "";  // und auf diese Spalte
    private Kardinalitaet fkKardinalitaet = Kardinalitaet.EINS_ZU_N;
    private boolean eindeutig = false; // UNIQUE: jeder nicht leere Wert darf nur einmal vorkommen
    private int praezision = 0;    // DECIMAL(p,s): p, 0 = ohne Begrenzung (wie bisher)
    private int skala = 0;         // DECIMAL(p,s): Nachkommastellen
    private String standardwert = ""; // DEFAULT, leer = keiner

    public Column(String name, ColumnType typ, int laenge,
                  boolean primaerSchluessel, boolean pflicht, boolean autoZaehler) {
        this.name = name;
        this.typ = typ;
        this.laenge = laenge;
        this.primaerSchluessel = primaerSchluessel;
        this.pflicht = pflicht;
        this.autoZaehler = autoZaehler;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public ColumnType getTyp() {
        return typ;
    }

    public int getLaenge() {
        return laenge;
    }

    public boolean isPrimaerSchluessel() {
        return primaerSchluessel;
    }

    /** Ein Primärschlüssel ist immer ein Pflichtfeld. */
    public boolean isPflicht() {
        return pflicht || primaerSchluessel;
    }

    public boolean isAutoZaehler() {
        return autoZaehler;
    }

    /** Die Eigenschaft UNIQUE (ein Primärschlüssel ist unabhängig davon immer eindeutig). */
    public boolean isEindeutig() {
        return eindeutig;
    }

    public void setEindeutig(boolean eindeutig) {
        this.eindeutig = eindeutig;
    }

    public int getPraezision() {
        return praezision;
    }

    public int getSkala() {
        return skala;
    }

    /** Setzt DECIMAL(p,s). p = 0 bedeutet: ohne Stellenbegrenzung. */
    public void setDecimalFormat(int p, int s) {
        this.praezision = p;
        this.skala = s;
    }

    /** Gibt true zurück, wenn ein DECIMAL(p,s) festgelegt ist. */
    public boolean hatDecimalFormat() {
        return typ == ColumnType.DECIMAL && praezision > 0;
    }

    public String getStandardwert() {
        return standardwert == null ? "" : standardwert;
    }

    public void setStandardwert(String wert) {
        this.standardwert = wert == null ? "" : wert;
    }

    /** Gibt true zurück, wenn ein Standardwert (DEFAULT) gesetzt ist. */
    public boolean hatStandardwert() {
        return standardwert != null && !standardwert.isEmpty();
    }

    /**
     * Typ-Text für ER-Diagramm und SQL-Anzeige.
     * TEXT mit Länge erscheint als VARCHAR(n), DECIMAL mit p,s als DECIMAL(p,s).
     */
    public String typAnzeige() {
        if (typ == ColumnType.TEXT && laenge > 0) {
            return "VARCHAR(" + laenge + ")";
        }
        if (hatDecimalFormat()) {
            return "DECIMAL(" + praezision + "," + skala + ")";
        }
        return typ.name();
    }

    /**
     * Inhalt des Schema-Feldes „Länge“:
     * bei DECIMAL(p,s) die Zeichenkette p,s, sonst die TEXT-Länge (oder 0).
     */
    public String getLaengeFeld() {
        if (hatDecimalFormat()) {
            return praezision + "," + skala;
        }
        return Integer.toString(laenge);
    }

    /**
     * Liest das Längen-Feld beim Laden einer Schema-Datei.
     * Alte Dateien haben nur eine Zahl. Fehler werden still ignoriert,
     * damit vorhandene Dateien weiter ladbar bleiben.
     */
    public void setzeLaengeFeldBeimLaden(String feld) {
        if (feld == null) {
            return;
        }
        String t = feld.trim();
        if (t.isEmpty()) {
            return;
        }
        if (t.indexOf(',') >= 0 || t.indexOf(';') >= 0) {
            String[] teile = t.split("[,;]");
            try {
                int p = Integer.parseInt(teile[0].trim());
                int s = teile.length > 1 ? Integer.parseInt(teile[1].trim()) : 0;
                if (p > 0) {
                    praezision = p;
                    skala = s;
                    laenge = 0;
                }
            } catch (NumberFormatException e) {
                // unerwarteter Inhalt: Länge bleibt 0
            }
            return;
        }
        try {
            laenge = Integer.parseInt(t);
        } catch (NumberFormatException e) {
            laenge = 0;
        }
    }

    /**
     * Setzt Länge (TEXT) oder DECIMAL(p,s) aus einem Eingabefeld.
     *
     * @return Fehlermeldung oder null
     */
    public String setzeLaengeOderDecimal(String feld) {
        String t = feld == null ? "" : feld.trim();
        if (typ == ColumnType.TEXT) {
            try {
                laenge = Integer.parseInt(t);
            } catch (NumberFormatException e) {
                return "Bei Spalte '" + name + "' muss die Länge eine ganze Zahl sein, zum Beispiel 50.";
            }
            return null;
        }
        if (typ == ColumnType.DECIMAL) {
            praezision = 0;
            skala = 0;
            if (t.isEmpty()) {
                return null; // ohne Begrenzung, wie in älteren Dateien
            }
            String[] teile = t.split("[,;]");
            try {
                if (teile.length == 1) {
                    praezision = Integer.parseInt(teile[0].trim());
                    skala = 0;
                } else if (teile.length == 2) {
                    praezision = Integer.parseInt(teile[0].trim());
                    skala = Integer.parseInt(teile[1].trim());
                } else {
                    return "Bei Spalte '" + name + "' bitte DECIMAL so schreiben: 8,2 (Genauigkeit, Nachkommastellen).";
                }
            } catch (NumberFormatException e) {
                return "Bei Spalte '" + name + "' bitte DECIMAL so schreiben: 8,2 (Genauigkeit, Nachkommastellen).";
            }
            return null;
        }
        return null;
    }

    public String getFkTabelle() {
        return fkTabelle;
    }

    public String getFkSpalte() {
        return fkSpalte;
    }

    public Kardinalitaet getFkKardinalitaet() {
        return fkKardinalitaet;
    }

    /** Gibt true zurück, wenn die Spalte ein Fremdschlüssel ist. */
    public boolean hatFremdschluessel() {
        return fkTabelle != null && !fkTabelle.isEmpty() && fkSpalte != null && !fkSpalte.isEmpty();
    }

    /** Setzt den Fremdschlüssel (Kardinalität 1:n). Wird für alte Schema-Dateien ohne Kardinalität benutzt. */
    public void setFremdschluessel(String tabelle, String spalte) {
        setFremdschluessel(tabelle, spalte, Kardinalitaet.EINS_ZU_N);
    }

    /** Setzt den Fremdschlüssel mit Kardinalität. */
    public void setFremdschluessel(String tabelle, String spalte, Kardinalitaet kardinalitaet) {
        this.fkTabelle = tabelle == null ? "" : tabelle;
        this.fkSpalte = spalte == null ? "" : spalte;
        this.fkKardinalitaet = kardinalitaet == null ? Kardinalitaet.EINS_ZU_N : kardinalitaet;
    }

    /** Entfernt den Fremdschlüssel. */
    public void entferneFremdschluessel() {
        this.fkTabelle = "";
        this.fkSpalte = "";
        this.fkKardinalitaet = Kardinalitaet.EINS_ZU_N;
    }

    /** Kurze Beschreibung für die Spaltenüberschrift, zum Beispiel "id (INT, PK)". */
    public String getKopfText() {
        StringBuilder sb = new StringBuilder(name);
        sb.append(" (").append(typAnzeige());
        if (primaerSchluessel) {
            sb.append(", PK");
        }
        if (eindeutig && !primaerSchluessel) {
            sb.append(", UQ");
        }
        if (hatFremdschluessel()) {
            sb.append(", FK");
        }
        if (hatStandardwert()) {
            sb.append(", DEFAULT");
        }
        sb.append(")");
        return sb.toString();
    }
}
