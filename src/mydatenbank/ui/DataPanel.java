package mydatenbank.ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.RowFilter;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableRowSorter;

import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.Table;

/**
 * Zeigt die Daten einer Tabelle in einer JTable.
 * Man kann Zellen direkt bearbeiten, Zeilen hinzufügen und löschen,
 * filtern (Suchfeld) und sortieren (Klick auf die Spaltenüberschrift).
 */
public class DataPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private Table tabelle = null;
    private final Runnable beiAenderung; // wird nach jeder Änderung aufgerufen (Auto-Save)
    private final DatenModell modell = new DatenModell();
    private final JTable jtable = new JTable(modell);
    private TableRowSorter<DatenModell> sorter = null;
    private final JTextField filterFeld = new JTextField(20);
    private final JLabel titel = new JLabel("Keine Tabelle ausgewählt");
    private final JLabel info = new JLabel(" ");

    public DataPanel(Runnable beiAenderung) {
        this.beiAenderung = beiAenderung;
        setLayout(new BorderLayout(4, 4));

        jtable.setRowHeight(24);
        jtable.setFillsViewportHeight(true);
        jtable.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);

        JPanel oben = new JPanel(new BorderLayout());
        oben.add(titel, BorderLayout.WEST);
        JPanel filterPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        filterPanel.add(new JLabel("Suchen / Filtern:"));
        filterPanel.add(filterFeld);
        oben.add(filterPanel, BorderLayout.EAST);

        JButton neueZeile = new JButton("Zeile hinzufügen");
        neueZeile.addActionListener(e -> zeileHinzufuegen());
        JButton loeschen = new JButton("Ausgewählte Zeilen löschen");
        loeschen.addActionListener(e -> zeilenLoeschen());
        JPanel unten = new JPanel(new FlowLayout(FlowLayout.LEFT));
        unten.add(neueZeile);
        unten.add(loeschen);
        unten.add(info);

        add(oben, BorderLayout.NORTH);
        add(new JScrollPane(jtable), BorderLayout.CENTER);
        add(unten, BorderLayout.SOUTH);

        filterFeld.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                filterAnwenden();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                filterAnwenden();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                filterAnwenden();
            }
        });
    }

    /** Die gerade angezeigte Tabelle (oder null). */
    public Table getTabelle() {
        return tabelle;
    }

    /** Zeigt eine Tabelle an (null = leere Ansicht). */
    public void setTabelle(Table neu) {
        bearbeitungBeenden();
        jtable.setRowSorter(null); // alten Sortierer zuerst entfernen
        sorter = null;
        tabelle = neu;
        filterFeld.setText("");
        modell.fireTableStructureChanged();
        sorter = new TableRowSorter<>(modell);
        if (tabelle != null) {
            for (int i = 0; i < tabelle.getSpalten().size(); i++) {
                ColumnType typ = tabelle.getSpalten().get(i).getTyp();
                if (typ == ColumnType.INT || typ == ColumnType.DECIMAL) {
                    Comparator<Object> zahlen = (x, y) -> vergleicheZahlen(String.valueOf(x), String.valueOf(y));
                    sorter.setComparator(i, zahlen);
                }
            }
        }
        jtable.setRowSorter(sorter);
        titel.setText(tabelle == null ? "Keine Tabelle ausgewählt" : "Tabelle: " + tabelle.getName());
        infoAktualisieren();
    }

    /** Zeichnet die Tabelle neu (zum Beispiel nach dem Ändern der Spalten). */
    public void neuLaden() {
        setTabelle(tabelle);
    }

    /** Beendet eine Zelleingabe, die noch offen ist (damit nichts verloren geht). */
    public void bearbeitungBeenden() {
        if (jtable.isEditing()) {
            jtable.getCellEditor().stopCellEditing();
        }
    }

    private static int vergleicheZahlen(String a, String b) {
        if (a.isEmpty() && b.isEmpty()) {
            return 0;
        }
        if (a.isEmpty()) {
            return -1;
        }
        if (b.isEmpty()) {
            return 1;
        }
        try {
            return new BigDecimal(a).compareTo(new BigDecimal(b));
        } catch (NumberFormatException e) {
            return a.compareTo(b);
        }
    }

    private void filterAnwenden() {
        if (sorter == null) {
            return;
        }
        String t = filterFeld.getText().trim();
        if (t.isEmpty()) {
            sorter.setRowFilter(null);
        } else {
            sorter.setRowFilter(RowFilter.regexFilter("(?i)" + Pattern.quote(t)));
        }
        infoAktualisieren();
    }

    private void infoAktualisieren() {
        if (tabelle == null) {
            info.setText(" ");
        } else {
            info.setText("   " + jtable.getRowCount() + " von " + tabelle.anzahlZeilen() + " Zeilen sichtbar");
        }
    }

    private void fehler(String meldung) {
        JOptionPane.showMessageDialog(this, meldung, "Bitte prüfen", JOptionPane.ERROR_MESSAGE);
    }

    // ------------------------------------------------------------------
    // Zeilen hinzufügen und löschen
    // ------------------------------------------------------------------

    /** Öffnet ein Formular für eine neue Zeile. */
    public void zeileHinzufuegen() {
        if (tabelle == null) {
            JOptionPane.showMessageDialog(this, "Bitte zuerst links eine Tabelle auswählen.",
                    "Hinweis", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        bearbeitungBeenden();
        String[] werte = new String[tabelle.getSpalten().size()];
        for (int i = 0; i < werte.length; i++) {
            werte[i] = "";
        }
        while (true) {
            werte = zeigeZeilenFormular(werte);
            if (werte == null) {
                return; // abgebrochen
            }
            String f = tabelle.zeileHinzufuegen(werte);
            if (f == null) {
                break;
            }
            fehler(f); // Formular wird mit den alten Eingaben noch einmal gezeigt
        }
        modell.fireTableDataChanged();
        infoAktualisieren();
        int letzte = tabelle.anzahlZeilen() - 1;
        int sicht = jtable.convertRowIndexToView(letzte);
        if (sicht >= 0) {
            jtable.scrollRectToVisible(jtable.getCellRect(sicht, 0, true));
        }
        beiAenderung.run();
    }

    /** Zeigt ein Formular mit einem Feld pro Spalte. Gibt die Eingaben zurück oder null. */
    private String[] zeigeZeilenFormular(String[] vorgabe) {
        List<Column> spalten = tabelle.getSpalten();
        JPanel panel = new JPanel(new GridLayout(0, 2, 8, 6));
        JTextField[] felder = new JTextField[spalten.size()];
        for (int i = 0; i < felder.length; i++) {
            Column c = spalten.get(i);
            String beschriftung = c.getKopfText();
            if (c.isAutoZaehler()) {
                beschriftung += " - leer lassen = automatisch";
            } else if (c.getTyp() == ColumnType.DATE) {
                beschriftung += " - Format 2026-12-31";
            }
            panel.add(new JLabel(beschriftung));
            felder[i] = new JTextField(vorgabe[i], 20);
            panel.add(felder[i]);
        }
        int antwort = JOptionPane.showConfirmDialog(this, panel, "Neue Zeile",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (antwort != JOptionPane.OK_OPTION) {
            return null;
        }
        String[] ergebnis = new String[felder.length];
        for (int i = 0; i < felder.length; i++) {
            ergebnis[i] = felder[i].getText();
        }
        return ergebnis;
    }

    /** Löscht die markierten Zeilen (nach Rückfrage). */
    public void zeilenLoeschen() {
        if (tabelle == null) {
            JOptionPane.showMessageDialog(this, "Bitte zuerst links eine Tabelle auswählen.",
                    "Hinweis", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        bearbeitungBeenden();
        int[] markiert = jtable.getSelectedRows();
        if (markiert.length == 0) {
            JOptionPane.showMessageDialog(this, "Bitte zuerst eine oder mehrere Zeilen in der Tabelle anklicken.",
                    "Hinweis", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int antwort = JOptionPane.showConfirmDialog(this,
                markiert.length + " Zeile(n) wirklich löschen?\nDas kann man nicht rückgängig machen.",
                "Zeilen löschen", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (antwort != JOptionPane.YES_OPTION) {
            return;
        }
        List<Integer> nummern = new ArrayList<>();
        for (int sicht : markiert) {
            nummern.add(jtable.convertRowIndexToModel(sicht));
        }
        String blockiert = tabelle.zeilenLoeschen(nummern);
        if (blockiert != null) {
            fehler(blockiert); // zum Beispiel: Zeile wird noch von einer anderen Tabelle benutzt
            return;
        }
        modell.fireTableDataChanged();
        infoAktualisieren();
        beiAenderung.run();
    }

    // ------------------------------------------------------------------
    // Das Tabellenmodell für die JTable
    // ------------------------------------------------------------------

    private class DatenModell extends AbstractTableModel {

        private static final long serialVersionUID = 1L;

        @Override
        public int getRowCount() {
            return tabelle == null ? 0 : tabelle.anzahlZeilen();
        }

        @Override
        public int getColumnCount() {
            return tabelle == null ? 0 : tabelle.getSpalten().size();
        }

        @Override
        public String getColumnName(int spalte) {
            return tabelle.getSpalten().get(spalte).getKopfText();
        }

        @Override
        public Object getValueAt(int zeile, int spalte) {
            return tabelle.getZeilen().get(zeile)[spalte];
        }

        @Override
        public boolean isCellEditable(int zeile, int spalte) {
            return true;
        }

        @Override
        public void setValueAt(Object wert, int zeile, int spalte) {
            String text = wert == null ? "" : wert.toString();
            String f = tabelle.zelleAendern(zeile, spalte, text);
            if (f != null) {
                fehler(f); // die Zelle behält den alten Wert
                return;
            }
            fireTableRowsUpdated(zeile, zeile);
            beiAenderung.run();
        }
    }
}