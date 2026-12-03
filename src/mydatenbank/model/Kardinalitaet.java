package mydatenbank.model;

/**
 * Die Kardinalität einer Beziehung zwischen zwei Tabellen.
 * Gelesen wird sie immer von der Tabelle MIT dem Fremdschlüssel aus:
 *   EINS_ZU_N    (1:n): Eine Zeile in der Zieltabelle gehört zu vielen Zeilen in der Tabelle mit dem Fremdschlüssel.
 *   EINS_ZU_EINS (1:1): Jede Zeile in der Zieltabelle gehört zu höchstens einer Zeile in der Tabelle mit dem Fremdschlüssel.
 * Eine n:m-Beziehung entsteht über eine Zwischentabelle mit zwei Fremdschlüsseln (zum Beispiel "buchung").
 */
public enum Kardinalitaet {

    EINS_ZU_EINS("1:1"),
    EINS_ZU_N("1:n");

    private final String text;

    Kardinalitaet(String text) {
        this.text = text;
    }

    /** Der Text zum Anzeigen und Speichern, zum Beispiel "1:n". */
    public String getText() {
        return text;
    }

    /** Wandelt gespeicherten Text zurück. Unbekannte oder leere Texte ergeben 1:n. */
    public static Kardinalitaet vonText(String t) {
        if (t != null && t.trim().equals("1:1")) {
            return EINS_ZU_EINS;
        }
        return EINS_ZU_N;
    }
}