package mydatenbank.model;

/**
 * Beschreibt eine Spalte einer Tabelle.
 * Ein Fremdschlüssel besteht aus fkTabelle, fkSpalte und fkKardinalitaet.
 * Ist fkTabelle leer, hat die Spalte keinen Fremdschlüssel.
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
        sb.append(" (").append(typ.name());
        if (typ == ColumnType.TEXT && laenge > 0) {
            sb.append("(").append(laenge).append(")");
        }
        if (primaerSchluessel) {
            sb.append(", PK");
        }
        if (eindeutig && !primaerSchluessel) {
            sb.append(", UQ");
        }
        if (hatFremdschluessel()) {
            sb.append(", FK");
        }
        sb.append(")");
        return sb.toString();
    }
}