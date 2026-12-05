package mydatenbank.ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

import mydatenbank.editor.ErEditorService;
import mydatenbank.model.Column;
import mydatenbank.model.Table;

/**
 * Fenster "Spalten bearbeiten" für eine Tabelle im ER-Editor.
 * Jede Änderung (neu, ändern, löschen) wird sofort geprüft und gespeichert.
 * Alle Einstellungen einer Spalte (Typ, PK, UNIQUE, NOT NULL, DEFAULT) stehen in einem Formular.
 * Jede Änderung kann im ER-Diagramm mit Strg+Z (Rückgängig) zurückgenommen werden.
 */
public class SpaltenEditorDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private final ErEditorService service;
    private final Table tabelle;
    private final Runnable nachAenderung; // Baum, Daten und Diagramm neu anzeigen
    private final DefaultTableModel modell = new DefaultTableModel(
            new String[] { "Schlüssel", "Name", "Typ", "NOT NULL", "DEFAULT" }, 0) {
        private static final long serialVersionUID = 1L;

        @Override
        public boolean isCellEditable(int zeile, int spalte) {
            return false; // nur ansehen, ändern geht über die Knöpfe
        }
    };
    private final JTable liste = new JTable(modell);

    public SpaltenEditorDialog(Window eltern, ErEditorService service, Table tabelle, Runnable nachAenderung) {
        super(eltern, "Spalten bearbeiten: " + tabelle.getName(), ModalityType.APPLICATION_MODAL);
        this.service = service;
        this.tabelle = tabelle;
        this.nachAenderung = nachAenderung;

        liste.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        liste.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    aendern(); // Doppelklick auf eine Zeile = Spalte ändern
                }
            }
        });

        JButton neu = new JButton("Neue Spalte...");
        JButton aendern = new JButton("Ändern...");
        JButton loeschen = new JButton("Löschen");
        JButton schliessen = new JButton("Schließen");
        neu.addActionListener(e -> neueSpalte());
        aendern.addActionListener(e -> aendern());
        loeschen.addActionListener(e -> loeschen());
        schliessen.addActionListener(e -> dispose());

        JPanel knoepfe = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        knoepfe.add(neu);
        knoepfe.add(aendern);
        knoepfe.add(loeschen);
        knoepfe.add(schliessen);

        neu.setToolTipText("Eine neue Spalte mit Typ, PK, UNIQUE, NOT NULL und DEFAULT anlegen.");
        aendern.setToolTipText("Die ausgewählte Spalte ändern (oder Doppelklick auf die Zeile).");
        loeschen.setToolTipText("Die ausgewählte Spalte mit allen Werten löschen (Strg+Z im ER-Diagramm holt sie zurück).");
        liste.getTableHeader().setToolTipText(Hilfetexte.tooltip(Hilfetexte.PK, Hilfetexte.FK, Hilfetexte.UNIQUE,
                Hilfetexte.NOT_NULL, Hilfetexte.DEFAULT));

        JLabel info = new JLabel("<html>Änderungen werden sofort gespeichert und können im ER-Diagramm mit "
                + "Strg+Z zurückgenommen werden.<br>Typ und PK kann man nur ändern, solange die Tabelle leer ist. "
                + "Maus über ein Feld = kurze Erklärung.<br>Fremdschlüssel (FK): im Diagramm oben auf "
                + "\"Beziehung\" klicken, dann diese Tabelle und danach die Eltern-Tabelle anklicken.</html>");
        info.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(info, BorderLayout.NORTH);
        getContentPane().add(new JScrollPane(liste), BorderLayout.CENTER);
        getContentPane().add(knoepfe, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(schliessen);

        fuelleListe();
        setSize(660, 400);
        setLocationRelativeTo(eltern);
    }

    /** Schreibt alle Spalten der Tabelle in die Liste. */
    private void fuelleListe() {
        modell.setRowCount(0);
        for (Column c : tabelle.getSpalten()) {
            modell.addRow(new Object[] { markierung(c), c.getName(), c.typAnzeige(),
                c.isPflicht() ? "ja" : "", c.getStandardwert() });
        }
    }

    /** PK, UQ, FK oder Kombinationen wie im ER-Diagramm. */
    private static String markierung(Column c) {
        String text = c.isPrimaerSchluessel() ? "PK" : (c.isEindeutig() ? "UQ" : "");
        if (c.hatFremdschluessel()) {
            text = text.isEmpty() ? "FK" : text + ",FK";
        }
        return text;
    }

    private void neueSpalte() {
        SpaltenFormular f = new SpaltenFormular(null);
        // Bei einem Fehler das Formular mit denselben Eingaben noch einmal zeigen
        while (f.zeige(this, "Neue Spalte in " + tabelle.getName())) {
            String fehler = service.spalteHinzufuegen(tabelle, f.getName(), f.getTyp(), f.getLaenge(), f.isPk(),
                    f.isUnique(), f.isPflicht(), f.getStandardwert());
            if (fertig(fehler, "Spalte '" + f.getName() + "' wurde hinzugefügt.")) {
                return;
            }
        }
    }

    private void aendern() {
        int nr = liste.getSelectedRow();
        if (nr < 0) {
            JOptionPane.showMessageDialog(this, "Bitte zuerst eine Spalte in der Liste auswählen.");
            return;
        }
        SpaltenFormular f = new SpaltenFormular(tabelle.getSpalten().get(nr));
        while (f.zeige(this, "Spalte ändern")) {
            String fehler = service.spalteAendern(tabelle, nr, f.getName(), f.getTyp(), f.getLaenge(), f.isPk(),
                    f.isUnique(), f.isPflicht(), f.getStandardwert());
            if (fertig(fehler, "Spalte '" + f.getName() + "' wurde geändert.")) {
                return;
            }
        }
    }

    private void loeschen() {
        int nr = liste.getSelectedRow();
        if (nr < 0) {
            JOptionPane.showMessageDialog(this, "Bitte zuerst eine Spalte in der Liste auswählen.");
            return;
        }
        String name = tabelle.getSpalten().get(nr).getName();
        int antwort = JOptionPane.showConfirmDialog(this, "Spalte '" + name + "' mit allen Werten löschen?\n"
                + "(Vorher wird eine Sicherung angelegt. Mit Strg+Z im ER-Diagramm kannst du das zurücknehmen.)",
                "Spalte löschen", JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (antwort != JOptionPane.YES_OPTION) {
            return;
        }
        fertig(service.spalteLoeschen(tabelle, nr), "Spalte '" + name + "' wurde gelöscht.");
    }

    /** Zeigt den Fehler oder aktualisiert Liste und Hauptfenster. Gibt true bei Erfolg zurück. */
    private boolean fertig(String fehler, String erfolg) {
        if (fehler != null) {
            JOptionPane.showMessageDialog(this, fehler, "Fehler", JOptionPane.ERROR_MESSAGE);
            return false;
        }
        fuelleListe();
        nachAenderung.run();
        setTitle("Spalten bearbeiten: " + tabelle.getName() + " – " + erfolg);
        return true;
    }
}