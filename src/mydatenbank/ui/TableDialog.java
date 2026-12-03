package mydatenbank.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.swing.DefaultCellEditor;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

import java.awt.Window;

import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.Table;

/**
 * Dialog zum Anlegen einer neuen Tabelle:
 * oben der Tabellenname, darunter eine Liste mit einer Zeile pro Spalte.
 */
public class TableDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private final JTextField nameFeld = new JTextField(24);
    private final DefaultTableModel modell;
    private final JTable spaltenTabelle;
    private final Set<String> vorhandeneNamen = new HashSet<>();
    private Table ergebnis = null;

    /**
     * Zeigt den Dialog.
     *
     * @return die neue (leere) Tabelle oder null, wenn der Benutzer abbricht
     */
    public static Table zeige(Component eltern, Collection<String> vorhandeneTabellen) {
        Window fenster = SwingUtilities.getWindowAncestor(eltern);
        TableDialog d = new TableDialog(fenster, vorhandeneTabellen);
        d.setVisible(true); // wartet, bis der Dialog zu ist (modal)
        return d.ergebnis;
    }

    private TableDialog(Window besitzer, Collection<String> vorhandeneTabellen) {
        super(besitzer, "Neue Tabelle", Dialog.ModalityType.APPLICATION_MODAL);
        for (String s : vorhandeneTabellen) {
            vorhandeneNamen.add(s.toLowerCase());
        }

        String[] kopf = {
                "Name", "Typ", "Länge / DECIMAL(p,s)", "Primärschlüssel",
                "Pflicht (NOT NULL)", "AUTO_INCREMENT", "Eindeutig (UNIQUE)", "Standardwert (DEFAULT)"
        };
        modell = new DefaultTableModel(kopf, 0) {
            private static final long serialVersionUID = 1L;

            @Override
            public Class<?> getColumnClass(int spalte) {
                return (spalte >= 3 && spalte <= 6) ? Boolean.class : String.class;
            }
        };
        modell.addRow(new Object[] { "id", "INT", "", Boolean.TRUE, Boolean.TRUE, Boolean.TRUE, Boolean.FALSE, "" });
        modell.addRow(new Object[] { "name", "TEXT", "50", Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, "" });

        spaltenTabelle = new JTable(modell);
        spaltenTabelle.setRowHeight(24);
        spaltenTabelle.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        String[] typNamen = new String[ColumnType.values().length];
        for (int i = 0; i < typNamen.length; i++) {
            typNamen[i] = ColumnType.values()[i].name();
        }
        JComboBox<String> typBox = new JComboBox<>(typNamen);
        spaltenTabelle.getColumnModel().getColumn(1).setCellEditor(new DefaultCellEditor(typBox));

        // Oben: Name der Tabelle
        JPanel oben = new JPanel(new FlowLayout(FlowLayout.LEFT));
        oben.add(new JLabel("Name der Tabelle:"));
        oben.add(nameFeld);

        // Mitte: Liste der Spalten + Hinweis
        JPanel mitte = new JPanel(new BorderLayout());
        mitte.add(new JScrollPane(spaltenTabelle), BorderLayout.CENTER);
        mitte.add(new JLabel("  Hinweis: DATE 2026-12-31, TIME 14:30 oder 14:30:00, DATETIME 2026-12-04 08:00."
                        + " DECIMAL-Länge z. B. 8,2. AUTO_INCREMENT nur bei INT und Primärschlüssel."),
                BorderLayout.SOUTH);

        // Unten: Knöpfe
        JButton plus = new JButton("Spalte hinzufügen");
        plus.addActionListener(e -> modell.addRow(new Object[] {
                "", "TEXT", "50", Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, Boolean.FALSE, "" }));
        JButton minus = new JButton("Spalte entfernen");
        minus.addActionListener(e -> spalteEntfernen());
        JButton ok = new JButton("Tabelle anlegen");
        ok.addActionListener(e -> bestaetigen());
        JButton abbrechen = new JButton("Abbrechen");
        abbrechen.addActionListener(e -> dispose());
        JPanel unten = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        unten.add(plus);
        unten.add(minus);
        unten.add(ok);
        unten.add(abbrechen);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(oben, BorderLayout.NORTH);
        getContentPane().add(mitte, BorderLayout.CENTER);
        getContentPane().add(unten, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(ok);
        setSize(1120, 400);
        setLocationRelativeTo(besitzer);
    }

    private void stoppeBearbeitung() {
        if (spaltenTabelle.isEditing()) {
            spaltenTabelle.getCellEditor().stopCellEditing();
        }
    }

    private void spalteEntfernen() {
        stoppeBearbeitung();
        int zeile = spaltenTabelle.getSelectedRow();
        if (zeile < 0) {
            JOptionPane.showMessageDialog(this, "Bitte zuerst eine Zeile in der Liste anklicken.",
                    "Hinweis", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        modell.removeRow(zeile);
    }

    private static String text(Object o) {
        return o == null ? "" : o.toString().trim();
    }

    private void fehler(String meldung) {
        JOptionPane.showMessageDialog(this, meldung, "Bitte prüfen", JOptionPane.ERROR_MESSAGE);
    }

    private void bestaetigen() {
        stoppeBearbeitung();
        String tabellenName = nameFeld.getText().trim();
        String f = Table.pruefeName(tabellenName, "Tabellenname");
        if (f != null) {
            fehler(f);
            return;
        }
        if (vorhandeneNamen.contains(tabellenName.toLowerCase())) {
            fehler("Eine Tabelle '" + tabellenName + "' gibt es schon.");
            return;
        }
        List<Column> spalten = new ArrayList<>();
        for (int r = 0; r < modell.getRowCount(); r++) {
            String name = text(modell.getValueAt(r, 0));
            ColumnType typ = ColumnType.vonName(text(modell.getValueAt(r, 1)));
            boolean pk = Boolean.TRUE.equals(modell.getValueAt(r, 3));
            boolean pflicht = Boolean.TRUE.equals(modell.getValueAt(r, 4));
            boolean auto = Boolean.TRUE.equals(modell.getValueAt(r, 5));
            boolean unique = Boolean.TRUE.equals(modell.getValueAt(r, 6));
            Column col = new Column(name, typ, 0, pk, pflicht, auto);
            col.setEindeutig(unique);
            f = col.setzeLaengeOderDecimal(text(modell.getValueAt(r, 2)));
            if (f != null) {
                fehler(f);
                return;
            }
            col.setStandardwert(text(modell.getValueAt(r, 7)));
            spalten.add(col);
        }
        f = Table.pruefeSpalten(spalten);
        if (f != null) {
            fehler(f);
            return;
        }
        Table t = new Table(tabellenName);
        t.getSpalten().addAll(spalten);
        ergebnis = t;
        dispose();
    }
}
