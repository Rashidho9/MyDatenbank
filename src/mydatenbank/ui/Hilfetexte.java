package mydatenbank.ui;

import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;

/**
 * Alle kurzen Erklärungen für normale Nutzer an einem Ort:
 * Tooltips (Hinweis beim Darüberfahren mit der Maus) für Fachbegriffe, die Hinweiszeile
 * im ER-Diagramm und die Seiten der Einführung.
 * Hier stehen nur Texte und kleine Methoden ohne Fenster, deshalb kann man sie mit JUnit testen.
 */
public final class Hilfetexte {

    private Hilfetexte() {
    }

    // ------------------------------------------------------------------
    // Fachbegriffe (je ein einfacher Satz)
    // ------------------------------------------------------------------

    public static final String PK = "PK (Primärschlüssel, englisch primary key): Diese Spalte macht jede Zeile "
            + "eindeutig, zum Beispiel eine Kundennummer.";
    public static final String FK = "FK (Fremdschlüssel, englisch foreign key): Diese Spalte zeigt auf den "
            + "Primärschlüssel einer anderen Tabelle und verbindet so zwei Tabellen.";
    public static final String UNIQUE = "UQ / UNIQUE (eindeutig): Jeder Wert darf in dieser Spalte nur einmal "
            + "vorkommen, leere Felder sind erlaubt.";
    public static final String NOT_NULL = "NOT NULL (Pflichtfeld): In dieser Spalte darf kein Feld leer bleiben.";
    public static final String DEFAULT = "DEFAULT (Standardwert): Dieser Wert wird eingetragen, wenn du bei "
            + "einer neuen Zeile nichts eingibst.";
    public static final String EINS_ZU_N = "1:n (eins zu viele, englisch one-to-many): Eine Zeile der "
            + "Eltern-Tabelle gehört zu vielen Zeilen der Kind-Tabelle, zum Beispiel hat ein Kurs viele Termine.";
    public static final String EINS_ZU_EINS = "1:1 (eins zu eins, englisch one-to-one): Zu jeder Zeile der "
            + "Eltern-Tabelle gehört höchstens eine Zeile der Kind-Tabelle.";
    public static final String LAENGE = "Länge: Bei TEXT die größte Zahl an Zeichen (VARCHAR(n)), bei DECIMAL "
            + "Stellen und Nachkommastellen, zum Beispiel 8,2.";
    public static final String KIND = "Kind-Tabelle: Die Tabelle, die den Fremdschlüssel bekommt (die n-Seite).";
    public static final String ELTERN = "Eltern-Tabelle: Die Tabelle, auf deren Primärschlüssel der "
            + "Fremdschlüssel zeigt (die 1-Seite).";
    public static final String TABELLE = "Tabelle (im ER-Modell Entität): Ein Kasten für eine Sache, zum "
            + "Beispiel kurs oder person, mit Spalten (Attributen).";
    public static final String AUTO_INCREMENT = "AUTO_INCREMENT: Das Programm zählt die Nummer bei jeder "
            + "neuen Zeile automatisch hoch (nur bei INT und PK).";

    /** Ein Satz zu jedem Datentyp. */
    public static String typ(ColumnType t) {
        if (t == null) {
            return "";
        }
        switch (t) {
            case INT:
                return "INT: eine ganze Zahl ohne Komma, zum Beispiel 42.";
            case DECIMAL:
                return "DECIMAL: eine Zahl mit Komma, zum Beispiel 19.99 für einen Preis.";
            case TEXT:
                return "TEXT (VARCHAR): Buchstaben, Ziffern und Zeichen, zum Beispiel ein Name.";
            case DATE:
                return "DATE: ein Datum im Format JJJJ-MM-TT, zum Beispiel 2027-01-11.";
            case TIME:
                return "TIME: eine Uhrzeit, zum Beispiel 08:00.";
            case DATETIME:
                return "DATETIME: Datum und Uhrzeit zusammen, zum Beispiel 2027-01-11 08:00.";
            case BOOLEAN:
                return "BOOLEAN: nur ja oder nein (true oder false).";
            default:
                return t.name();
        }
    }

    /** Alle Datentypen als Tooltip (HTML, eine Zeile pro Typ). */
    public static String alleTypen() {
        StringBuilder sb = new StringBuilder("<html><b>Datentypen</b>");
        for (ColumnType t : ColumnType.values()) {
            sb.append("<br>").append(escape(typ(t)));
        }
        return sb.append("</html>").toString();
    }

    /** Macht aus einem langen Satz einen Tooltip mit Zeilenumbruch. */
    public static String tooltip(String... saetze) {
        StringBuilder sb = new StringBuilder("<html><div style='width:320px'>");
        for (int i = 0; i < saetze.length; i++) {
            if (i > 0) {
                sb.append("<br>");
            }
            sb.append(escape(saetze[i]));
        }
        return sb.append("</div></html>").toString();
    }

    /** Tooltip für eine Spalte im ER-Diagramm: Name, Typ und was PK, FK, UQ, NOT NULL, DEFAULT bedeuten. */
    public static String spaltenTooltip(Column c) {
        StringBuilder sb = new StringBuilder("<html><div style='width:340px'><b>");
        sb.append(escape(c.getName())).append("</b> – ").append(escape(c.typAnzeige()));
        if (c.isPrimaerSchluessel()) {
            sb.append("<br>").append(escape(PK));
        } else if (c.isEindeutig()) {
            sb.append("<br>").append(escape(UNIQUE));
        }
        if (c.hatFremdschluessel()) {
            sb.append("<br>").append(escape(FK));
            sb.append("<br>Zeigt auf: <b>").append(escape(c.getFkTabelle() + "." + c.getFkSpalte())).append("</b> (")
                    .append(escape(c.getFkKardinalitaet().getText())).append(")");
        }
        if (c.isPflicht() && !c.isPrimaerSchluessel()) {
            sb.append("<br>").append(escape(NOT_NULL));
        }
        if (c.hatStandardwert()) {
            sb.append("<br>").append(escape(DEFAULT)).append(" Hier: ").append(escape(c.getStandardwert()));
        }
        sb.append("<br><i>").append(escape(typ(c.getTyp()))).append("</i>");
        return sb.append("</div></html>").toString();
    }

    private static String escape(String text) {
        return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // ------------------------------------------------------------------
    // Hinweiszeile im ER-Diagramm: Was kann ich gerade tun?
    // ------------------------------------------------------------------

    /**
     * Der Text der Hinweiszeile unter dem ER-Diagramm, passend zur Lage.
     *
     * @param dbOffen          ist eine Datenbank geöffnet?
     * @param hatTabellen      hat sie schon Tabellen?
     * @param ausgewaehlt      Name der ausgewählten Tabelle oder null
     * @param beziehungVon     Kind-Tabelle, wenn gerade eine Beziehung gezogen wird, sonst null
     * @param kindWaehlen      true = Knopf "Beziehung" gedrückt, jetzt die Kind-Tabelle anklicken
     * @param kannRueckgaengig gibt es eine Änderung am Aufbau, die man zurücknehmen kann?
     */
    public static String hinweisZeile(boolean dbOffen, boolean hatTabellen, String ausgewaehlt, String beziehungVon,
            boolean kindWaehlen, boolean kannRueckgaengig) {
        String text;
        if (!dbOffen) {
            return "Öffne zuerst eine Datenbank (Menü Datenbank) oder lege die Beispieldatenbank an "
                    + "(Datenbank > Beispieldatenbank anlegen).";
        } else if (kindWaehlen) {
            text = "Beziehung, Schritt 1: Klicke auf die Kind-Tabelle (sie bekommt den Fremdschlüssel). Esc = abbrechen.";
        } else if (beziehungVon != null) {
            text = "Beziehung, Schritt 2: Klicke jetzt auf die Eltern-Tabelle, auf die '" + beziehungVon
                    + "' zeigen soll. Esc = abbrechen.";
        } else if (!hatTabellen) {
            text = "Noch keine Tabelle: Klicke oben auf \"Neue Tabelle\" oder mache einen Rechtsklick auf die freie Fläche.";
        } else if (ausgewaehlt != null) {
            text = "Tabelle '" + ausgewaehlt + "' ausgewählt: Enter = Spalten, F2 = umbenennen, Entf = löschen, "
                    + "\"Beziehung\" = mit einer Eltern-Tabelle verbinden.";
        } else {
            text = "Klicke auf eine Tabelle, um sie auszuwählen. Doppelklick = Spalten, Rechtsklick = Menü, "
                    + "Maus über PK/FK = Erklärung.";
        }
        if (kannRueckgaengig && beziehungVon == null && !kindWaehlen) {
            text += " Strg+Z = letzte Änderung am Aufbau zurücknehmen.";
        }
        return text;
    }

    // ------------------------------------------------------------------
    // Einführung beim ersten Start (Titel und Text jeder Seite)
    // ------------------------------------------------------------------

    public static final String[][] EINFUEHRUNG = {
        { "Willkommen bei MyDatenbank",
          "Mit MyDatenbank baust du eine Datenbank ohne SQL-Befehle, nur mit Maus und Tastatur.<br><br>"
          + "Links siehst du deine Datenbanken und Tabellen. Rechts gibt es zwei Reiter:<br>"
          + "<b>Daten</b> (die Zeilen einer Tabelle) und <b>ER-Diagramm</b> (der Aufbau mit Kästen und Linien).<br><br>"
          + "Tipp: Mit <b>Datenbank &gt; Beispieldatenbank anlegen</b> bekommst du eine fertige Datenbank "
          + "zum Ausprobieren (kurs, person, termin, buchung)." },
        { "1. Eine Tabelle anlegen",
          "Öffne den Reiter <b>ER-Diagramm</b> und klicke oben auf <b>Neue Tabelle</b> "
          + "(oder Rechtsklick auf die freie Fläche).<br><br>"
          + "Gib den Namen ein, zum Beispiel <i>kurs</i>, und den <b>Primärschlüssel (PK)</b>, "
          + "zum Beispiel <i>kurs_id</i>. Der PK macht jede Zeile eindeutig.<br><br>"
          + "Danach öffnet sich das Fenster <b>Spalten bearbeiten</b>. Dort legst du weitere Spalten an, "
          + "mit Typ, NOT NULL (Pflichtfeld) und DEFAULT (Standardwert)." },
        { "2. Tabellen verbinden (Beziehung)",
          "Eine Beziehung verbindet eine <b>Kind-Tabelle</b> mit einer <b>Eltern-Tabelle</b>.<br>"
          + "Beispiel: Ein Kurs hat viele Termine. termin ist das Kind, kurs die Eltern.<br><br>"
          + "So geht es: Klicke oben auf <b>Beziehung</b>, dann auf das Kind (termin), dann auf die Eltern (kurs).<br>"
          + "Für Geübte: Shift gedrückt halten und vom Kind zu den Eltern ziehen.<br><br>"
          + "Das Kind bekommt dann eine Spalte mit <b>FK</b> (Fremdschlüssel)." },
        { "3. Daten eingeben",
          "Klicke links auf eine Tabelle. Der Reiter <b>Daten</b> zeigt ihre Zeilen.<br><br>"
          + "<b>Zeile hinzufügen</b> (Strg+R) legt eine neue Zeile an. Mit einem Doppelklick auf eine Zelle "
          + "änderst du einen Wert.<br><br>"
          + "Wichtig: Trag zuerst die Eltern ein (kurs), dann die Kinder (termin). "
          + "Ein FK-Wert muss in der Eltern-Tabelle schon vorhanden sein." },
        { "4. Rückgängig und Hilfe",
          "<b>Strg+Z</b> nimmt die letzte Änderung zurück:<br>"
          + "– im Reiter <b>Daten</b> die letzte Datenänderung,<br>"
          + "– im Reiter <b>ER-Diagramm</b> die letzte Änderung am Aufbau (Tabelle, Spalte, Beziehung).<br><br>"
          + "Vor dem Löschen einer Tabelle oder Spalte legt das Programm zusätzlich eine Sicherung an.<br><br>"
          + "Fährst du mit der Maus über PK, FK oder einen Knopf, erscheint eine kurze Erklärung. "
          + "Diese Einführung findest du jederzeit wieder unter <b>Hilfe &gt; Einführung anzeigen</b>." }
    };
}