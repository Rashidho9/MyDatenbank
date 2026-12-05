package mydatenbank.ui;

import java.awt.GridLayout;
import java.awt.Point;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

import javax.swing.AbstractAction;
import javax.swing.InputMap;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import mydatenbank.editor.ErEditorService;
import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.Database;
import mydatenbank.model.Kardinalitaet;
import mydatenbank.model.Table;
import mydatenbank.storage.Storage;

/**
 * Macht aus dem ER-Diagramm einen Editor (Forward Engineering):
 * Maus und Tastatur im ErPanel werden hier ausgewertet, die Logik steckt im ErEditorService.
 *
 * Maus:  Rechtsklick frei = Neue Tabelle hier, Doppelklick = Spalten bearbeiten,
 *        Shift + Ziehen von Kind zu Eltern = Beziehung (Fremdschlüssel).
 * Tasten: Entf = Tabelle löschen, F2 = umbenennen, Enter = Spalten, Esc = abbrechen.
 */
public class ErEditorSteuerung {

    /** Das Hauptfenster bekommt Bescheid, damit Baum, Daten und Diagramm neu angezeigt werden. */
    public interface Rueckruf {
        Database datenbank();              // die geöffnete Datenbank oder null

        void vorAenderung();               // zum Beispiel Bearbeitung im Daten-Reiter beenden

        void nachAenderung(Table geaendert); // Aufbau einer Tabelle hat sich geändert

        void tabelleEntfernt(Table t);

        void status(String text);
    }

    private final Window fenster;
    private final ErPanel panel;
    private final Storage speicher;
    private final Rueckruf rueckruf;

    private String beziehungVon = null;  // Kind-Tabelle, solange eine Beziehung gezogen wird
    private boolean shiftZiehen = false; // true = mit Shift gezogen, false = Modus aus dem Kontextmenü

    public ErEditorSteuerung(Window fenster, ErPanel panel, Storage speicher, Rueckruf rueckruf) {
        this.fenster = fenster;
        this.panel = panel;
        this.speicher = speicher;
        this.rueckruf = rueckruf;
        mausEinrichten();
        tastenEinrichten();
    }

    /** Ein Service für die gerade geöffnete Datenbank (oder null mit Hinweis). */
    private ErEditorService service() {
        Database db = rueckruf.datenbank();
        if (db == null) {
            hinweis("Bitte zuerst eine Datenbank anlegen oder öffnen (Menü Datenbank).");
            return null;
        }
        return new ErEditorService(speicher, db);
    }

    // ------------------------------------------------------------------
    // Maus
    // ------------------------------------------------------------------

    private void mausEinrichten() {
        MouseAdapter maus = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                panel.requestFocusInWindow(); // damit die Tasten danach hier ankommen
                String name = panel.tabelleBei(e.getPoint());
                if (beziehungVon != null && !shiftZiehen) {
                    // Modus "Beziehung ziehen": dieser Klick wählt die Eltern-Tabelle
                    String von = beziehungVon;
                    beziehungAbbrechen();
                    if (name != null && SwingUtilities.isLeftMouseButton(e)) {
                        beziehungDialog(von, name);
                    } else {
                        rueckruf.status("Beziehung ziehen abgebrochen.");
                    }
                    return;
                }
                panel.setAusgewaehlt(name);
                if (e.isPopupTrigger()) {
                    zeigeMenue(e);
                } else if (SwingUtilities.isLeftMouseButton(e) && e.isShiftDown() && name != null) {
                    beziehungVon = name; // Shift + Ziehen beginnt
                    shiftZiehen = true;
                    panel.setHilfslinie(panel.mitteVon(name), e.getPoint());
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (beziehungVon != null && shiftZiehen) {
                    panel.setHilfslinie(panel.mitteVon(beziehungVon), e.getPoint());
                }
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                if (beziehungVon != null && !shiftZiehen) {
                    panel.setHilfslinie(panel.mitteVon(beziehungVon), e.getPoint());
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (beziehungVon != null && shiftZiehen) {
                    String von = beziehungVon;
                    String ziel = panel.tabelleBei(e.getPoint());
                    beziehungAbbrechen();
                    if (ziel == null) {
                        rueckruf.status("Beziehung abgebrochen: Bitte über einer Eltern-Tabelle loslassen.");
                    } else if (ziel.equals(von)) {
                        rueckruf.status("Für eine Beziehung mit Shift von der Kind-Tabelle zur Eltern-Tabelle ziehen.");
                    } else {
                        beziehungDialog(von, ziel);
                    }
                    return;
                }
                if (e.isPopupTrigger()) {
                    zeigeMenue(e); // unter Windows kommt das Kontextmenü beim Loslassen
                }
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e) && e.getClickCount() == 2) {
                    String name = panel.tabelleBei(e.getPoint());
                    if (name != null) {
                        spaltenBearbeiten(name);
                    }
                }
            }
        };
        panel.addMouseListener(maus);
        panel.addMouseMotionListener(maus);
    }

    /** Kontextmenü: auf einem Kasten Tabellen-Befehle, auf der freien Fläche "Neue Tabelle hier". */
    private void zeigeMenue(MouseEvent e) {
        String name = panel.tabelleBei(e.getPoint());
        Point punkt = e.getPoint();
        JPopupMenu menue = new JPopupMenu();
        if (name == null) {
            menue.add(eintrag("Neue Tabelle hier...", () -> neueTabelle(punkt)));
            menue.addSeparator();
            menue.add(eintrag("Hilfe zum ER-Editor", this::hilfe));
        } else {
            menue.add(eintrag("Spalten bearbeiten... (Doppelklick / Enter)", () -> spaltenBearbeiten(name)));
            menue.add(eintrag("Beziehung ziehen von hier (dann Eltern-Tabelle anklicken)", () -> beziehungStarten(name)));
            menue.add(eintrag("Beziehung entfernen...", () -> beziehungEntfernen(name)));
            menue.addSeparator();
            menue.add(eintrag("Umbenennen... (F2)", () -> umbenennen(name)));
            menue.add(eintrag("Löschen... (Entf)", () -> loeschen(name)));
        }
        menue.show(panel, e.getX(), e.getY());
    }

    private static JMenuItem eintrag(String text, Runnable aufgabe) {
        JMenuItem m = new JMenuItem(text);
        m.addActionListener(e -> aufgabe.run());
        return m;
    }

    // ------------------------------------------------------------------
    // Tastatur (nur wenn das Diagramm den Fokus hat)
    // ------------------------------------------------------------------

    private void tastenEinrichten() {
        int strg = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        taste(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "erLoeschen", () -> mitAuswahl(this::loeschen));
        taste(KeyStroke.getKeyStroke(KeyEvent.VK_F2, 0), "erUmbenennen", () -> mitAuswahl(this::umbenennen));
        taste(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "erSpalten", () -> mitAuswahl(this::spaltenBearbeiten));
        taste(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "erAbbrechen", () -> {
            beziehungAbbrechen();
            panel.setAusgewaehlt(null);
        });
        // Strg+Z: ehrlich sagen, dass Änderungen am Aufbau (Schema) nicht rückgängig gehen
        taste(KeyStroke.getKeyStroke(KeyEvent.VK_Z, strg), "erUndo", () -> hinweis(
                "Rückgängig (Strg+Z) gibt es im ER-Editor noch nicht.\n"
                + "Änderungen am Aufbau (Tabellen, Spalten, Beziehungen) werden sofort gespeichert\n"
                + "und können nicht automatisch zurückgenommen werden.\n\n"
                + "Strg+Z funktioniert weiter für Datenänderungen im Reiter \"Daten\"."));
    }

    /** Legt eine Taste fest, die nur gilt, wenn das ER-Diagramm den Fokus hat (hat Vorrang vor dem Menü). */
    private void taste(KeyStroke k, String name, Runnable aufgabe) {
        InputMap im = panel.getInputMap(JComponent.WHEN_FOCUSED);
        im.put(k, name);
        panel.getActionMap().put(name, new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                aufgabe.run();
            }
        });
    }

    /** Führt die Aufgabe mit der ausgewählten Tabelle aus oder gibt einen Hinweis. */
    private void mitAuswahl(java.util.function.Consumer<String> aufgabe) {
        String name = panel.getAusgewaehlt();
        if (name == null) {
            rueckruf.status("Bitte zuerst einen Tabellen-Kasten anklicken.");
            return;
        }
        aufgabe.accept(name);
    }

    // ------------------------------------------------------------------
    // Tabellen
    // ------------------------------------------------------------------

    /** Rechtsklick auf die freie Fläche > Neue Tabelle hier... */
    private void neueTabelle(Point position) {
        ErEditorService s = service();
        if (s == null) {
            return;
        }
        JTextField nameFeld = new JTextField(15);
        JTextField pkFeld = new JTextField("id", 15);
        JComboBox<ColumnType> typBox = new JComboBox<>(ColumnType.values());
        typBox.setSelectedItem(ColumnType.TEXT);
        JTextField laengeFeld = new JTextField("10", 6);
        JPanel p = new JPanel(new GridLayout(0, 2, 8, 6));
        p.add(new JLabel("Name der Tabelle (Entität):"));
        p.add(nameFeld);
        p.add(new JLabel("Primärschlüssel (PK) - Spaltenname:"));
        p.add(pkFeld);
        p.add(new JLabel("PK-Typ:"));
        p.add(typBox);
        p.add(new JLabel("Länge (TEXT = VARCHAR(n)):"));
        p.add(laengeFeld);
        // Bei einem Fehler das Formular mit denselben Eingaben noch einmal zeigen
        while (JOptionPane.showConfirmDialog(fenster, p, "Neue Tabelle hier",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            rueckruf.vorAenderung();
            String name = nameFeld.getText().trim();
            String fehler = s.tabelleAnlegen(name, pkFeld.getText(), (ColumnType) typBox.getSelectedItem(),
                    laengeFeld.getText(), position);
            if (fehler != null) {
                fehler(fehler);
                continue;
            }
            Table neu = s.getDatenbank().findeTabelle(name);
            panel.setPosition(neu.getName(), position); // Kasten genau an der Mausposition
            rueckruf.nachAenderung(neu);
            panel.setAusgewaehlt(neu.getName());
            rueckruf.status("Tabelle '" + neu.getName() + "' wurde angelegt. Jetzt die Spalten ergänzen.");
            spaltenBearbeiten(neu.getName()); // gleich weiter mit den Spalten
            return;
        }
    }

    private void umbenennen(String name) {
        ErEditorService s = service();
        Table t = s == null ? null : s.getDatenbank().findeTabelle(name);
        if (t == null) {
            return;
        }
        String gesperrt = s.pruefeUmbenennen(t); // erst prüfen, dann nach dem Namen fragen
        if (gesperrt != null) {
            fehler(gesperrt);
            return;
        }
        Object neu = JOptionPane.showInputDialog(fenster, "Neuer Name der Tabelle:", "Tabelle umbenennen",
                JOptionPane.QUESTION_MESSAGE, null, null, t.getName());
        if (neu == null) {
            return;
        }
        rueckruf.vorAenderung();
        String alt = t.getName();
        String fehler = s.tabelleUmbenennen(t, neu.toString());
        if (fehler != null) {
            fehler(fehler);
            return;
        }
        panel.positionUmbenennen(alt, t.getName()); // Kasten bleibt an seinem Platz
        rueckruf.nachAenderung(t);
        rueckruf.status("Tabelle '" + alt + "' heißt jetzt '" + t.getName() + "'.");
    }

    private void loeschen(String name) {
        ErEditorService s = service();
        Table t = s == null ? null : s.getDatenbank().findeTabelle(name);
        if (t == null) {
            return;
        }
        String gesperrt = s.pruefeLoeschen(t); // RESTRICT: erst prüfen, dann fragen
        if (gesperrt != null) {
            fehler(gesperrt);
            return;
        }
        int antwort = JOptionPane.showConfirmDialog(fenster, "Tabelle '" + t.getName() + "' mit allen "
                + t.anzahlZeilen() + " Zeile(n) wirklich löschen?\nDas kann man nicht rückgängig machen.",
                "Tabelle löschen", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (antwort != JOptionPane.YES_OPTION) {
            return;
        }
        rueckruf.vorAenderung();
        String fehler = s.tabelleLoeschen(t);
        if (fehler != null) {
            fehler(fehler);
            return;
        }
        panel.setAusgewaehlt(null);
        rueckruf.tabelleEntfernt(t);
        rueckruf.status("Tabelle '" + t.getName() + "' wurde gelöscht.");
    }

    private void spaltenBearbeiten(String name) {
        ErEditorService s = service();
        Table t = s == null ? null : s.getDatenbank().findeTabelle(name);
        if (t == null) {
            return;
        }
        rueckruf.vorAenderung();
        new SpaltenEditorDialog(fenster, s, t, () -> rueckruf.nachAenderung(t)).setVisible(true);
    }

    // ------------------------------------------------------------------
    // Beziehungen
    // ------------------------------------------------------------------

    /** Kontextmenü "Beziehung ziehen von hier": danach die Eltern-Tabelle anklicken. */
    private void beziehungStarten(String kind) {
        beziehungVon = kind;
        shiftZiehen = false;
        panel.setHilfslinie(panel.mitteVon(kind), panel.mitteVon(kind));
        rueckruf.status("Beziehung von '" + kind + "': Klicke jetzt auf die Eltern-Tabelle (Esc = abbrechen).");
    }

    private void beziehungAbbrechen() {
        beziehungVon = null;
        shiftZiehen = false;
        panel.setHilfslinie(null, null);
    }

    /** Fragt nach der Fremdschlüssel-Spalte im Kind und legt die Beziehung an. */
    private void beziehungDialog(String kindName, String elternName) {
        ErEditorService s = service();
        if (s == null) {
            return;
        }
        Table kind = s.getDatenbank().findeTabelle(kindName);
        Table eltern = s.getDatenbank().findeTabelle(elternName);
        if (kind == null || eltern == null) {
            return;
        }
        Column pk = ErEditorService.einzigerPrimaerschluessel(eltern);
        if (pk == null) {
            fehler("Die Tabelle '" + eltern.getName() + "' braucht genau einen Primärschlüssel,\n"
                    + "damit ein Fremdschlüssel darauf zeigen kann.");
            return;
        }
        // Auswahl: Vorschlag für eine neue Spalte und alle passenden vorhandenen Spalten
        List<String> auswahl = new ArrayList<>();
        String vorschlag = ErEditorService.vorschlagFkName(kind, eltern);
        int gleich = kind.spaltenIndex(pk.getName());
        if (gleich >= 0 && ErEditorService.pruefeFkTyp(kind.getSpalten().get(gleich), pk) == null
                && !kind.getSpalten().get(gleich).hatFremdschluessel()) {
            vorschlag = kind.getSpalten().get(gleich).getName(); // gleichnamige Spalte passt schon
        }
        auswahl.add(vorschlag);
        for (Column c : kind.getSpalten()) {
            if (!c.getName().equals(vorschlag) && !c.hatFremdschluessel() && ErEditorService.pruefeFkTyp(c, pk) == null) {
                auswahl.add(c.getName());
            }
        }
        JComboBox<String> spalteBox = new JComboBox<>(auswahl.toArray(new String[0]));
        spalteBox.setEditable(true); // eigener Name = neue Spalte
        JComboBox<String> kardBox = new JComboBox<>(new String[] { "1:n", "1:1" });
        JPanel p = new JPanel(new GridLayout(0, 2, 8, 6));
        p.add(new JLabel("Kind-Tabelle (bekommt den FK):"));
        p.add(new JLabel(kind.getName()));
        p.add(new JLabel("zeigt auf (Eltern-PK):"));
        p.add(new JLabel(eltern.getName() + "." + pk.getName() + "  " + pk.typAnzeige()));
        p.add(new JLabel("FK-Spalte in " + kind.getName() + ":"));
        p.add(spalteBox);
        p.add(new JLabel("Kardinalität:"));
        p.add(kardBox);
        p.add(new JLabel("Vorhandene Spalte wählen oder neuen Namen tippen."));
        p.add(new JLabel("Eine neue Spalte bekommt den Typ " + pk.typAnzeige() + "."));
        while (JOptionPane.showConfirmDialog(fenster, p, "Beziehung anlegen: " + kind.getName() + " -> " + eltern.getName(),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            rueckruf.vorAenderung();
            String spalte = String.valueOf(spalteBox.getSelectedItem()).trim();
            Kardinalitaet k = Kardinalitaet.vonText(String.valueOf(kardBox.getSelectedItem()));
            String fehler = s.beziehungAnlegen(kind, eltern, spalte, k);
            if (fehler != null) {
                fehler(fehler);
                continue;
            }
            rueckruf.nachAenderung(kind);
            rueckruf.status("Beziehung " + kind.getName() + "." + spalte + " -> " + eltern.getName() + "."
                    + pk.getName() + " (" + k.getText() + ") wurde angelegt.");
            return;
        }
    }

    private void beziehungEntfernen(String kindName) {
        ErEditorService s = service();
        Table kind = s == null ? null : s.getDatenbank().findeTabelle(kindName);
        if (kind == null) {
            return;
        }
        List<String> fks = new ArrayList<>();
        for (Column c : kind.getSpalten()) {
            if (c.hatFremdschluessel()) {
                fks.add(c.getName() + " -> " + c.getFkTabelle() + "." + c.getFkSpalte());
            }
        }
        if (fks.isEmpty()) {
            hinweis("Die Tabelle '" + kind.getName() + "' hat keinen Fremdschlüssel.\n"
                    + "(Eine Beziehung entfernt man immer bei der Kind-Tabelle, also dort, wo FK steht.)");
            return;
        }
        Object wahl = JOptionPane.showInputDialog(fenster, "Welche Beziehung entfernen? Die Spalte und ihre Daten bleiben.",
                "Beziehung entfernen", JOptionPane.QUESTION_MESSAGE, null, fks.toArray(new String[0]), fks.get(0));
        if (wahl == null) {
            return;
        }
        String spalte = wahl.toString().substring(0, wahl.toString().indexOf(" -> "));
        rueckruf.vorAenderung();
        String fehler = s.beziehungEntfernen(kind, spalte);
        if (fehler != null) {
            fehler(fehler);
            return;
        }
        rueckruf.nachAenderung(kind);
        rueckruf.status("Beziehung " + wahl + " wurde entfernt. Die Spalte bleibt.");
    }

    // ------------------------------------------------------------------
    // Hilfe und Meldungen
    // ------------------------------------------------------------------

    private void hilfe() {
        hinweis(hilfeText());
    }

    /** Der Hilfe-Text für den ER-Editor (wird auch im Menü Hilfe angezeigt). */
    public static String hilfeText() {
        return "ER-Editor (erst das Modell, dann die Tabellen):\n"
                + " - Rechtsklick auf eine freie Fläche > \"Neue Tabelle hier...\": Name und PK eingeben\n"
                + " - Doppelklick auf einen Kasten (oder Enter): Spalten hinzufügen, ändern, löschen\n"
                + " - Shift gedrückt halten und von der Kind-Tabelle zur Eltern-Tabelle ziehen:\n"
                + "   Beziehung (Fremdschlüssel). Oder: Rechtsklick > \"Beziehung ziehen von hier\"\n"
                + " - Kasten anklicken, dann Entf = löschen, F2 = umbenennen, Esc = abbrechen\n"
                + " - Kasten ohne Shift ziehen: verschieben (Position wird gespeichert)\n"
                + " - Strg+Z gilt nur für Datenänderungen, nicht für den Aufbau (Schema)";
    }

    private void hinweis(String text) {
        JOptionPane.showMessageDialog(fenster, text, "Hinweis", JOptionPane.INFORMATION_MESSAGE);
    }

    private void fehler(String text) {
        JOptionPane.showMessageDialog(fenster, text, "Fehler", JOptionPane.ERROR_MESSAGE);
    }
}