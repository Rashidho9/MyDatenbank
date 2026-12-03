package mydatenbank.model;

/**
 * Eine Beziehung (Fremdschlüssel) zwischen zwei Tabellen:
 * vonTabelle.vonSpalte zeigt auf zuTabelle.zuSpalte.
 * Die Relationen werden nicht extra gespeichert, sondern aus den Spalten berechnet
 * (siehe Database.getRelationen()).
 */
public class Relation {

    private final String vonTabelle;
    private final String vonSpalte;
    private final String zuTabelle;
    private final String zuSpalte;
    private final Kardinalitaet kardinalitaet;

    public Relation(String vonTabelle, String vonSpalte, String zuTabelle, String zuSpalte,
                    Kardinalitaet kardinalitaet) {
        this.vonTabelle = vonTabelle;
        this.vonSpalte = vonSpalte;
        this.zuTabelle = zuTabelle;
        this.zuSpalte = zuSpalte;
        this.kardinalitaet = kardinalitaet;
    }

    public String getVonTabelle() {
        return vonTabelle;
    }

    public String getVonSpalte() {
        return vonSpalte;
    }

    public String getZuTabelle() {
        return zuTabelle;
    }

    public String getZuSpalte() {
        return zuSpalte;
    }

    public Kardinalitaet getKardinalitaet() {
        return kardinalitaet;
    }

    /** Beschriftung am Ende bei der Tabelle MIT Fremdschlüssel: "n" bei 1:n, "1" bei 1:1. */
    public String getTextVonSeite() {
        return kardinalitaet == Kardinalitaet.EINS_ZU_EINS ? "1" : "n";
    }

    /** Beschriftung am Ende bei der Zieltabelle: immer "1". */
    public String getTextZuSeite() {
        return "1";
    }

    @Override
    public String toString() {
        return vonTabelle + "." + vonSpalte + " -> " + zuTabelle + "." + zuSpalte + " (" + kardinalitaet.getText() + ")";
    }
}