package mydatenbank.ui;

import java.awt.Component;
import java.awt.GridLayout;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;

/**
 * Ein kleines Formular für eine Spalte: Name, Typ, Länge, PK und UNIQUE.
 * Wird im ER-Editor für "Neue Spalte" und "Spalte ändern" benutzt.
 * Die Prüfung der Eingaben macht danach der ErEditorService.
 */
public class SpaltenFormular {

    private final JTextField nameFeld = new JTextField(15);
    private final JComboBox<ColumnType> typBox = new JComboBox<>(ColumnType.values());
    private final JTextField laengeFeld = new JTextField(6);
    private final JCheckBox pkBox = new JCheckBox("Primärschlüssel (PK)");
    private final JCheckBox uniqueBox = new JCheckBox("Eindeutig (UNIQUE)");
    private final JPanel panel = new JPanel(new GridLayout(0, 2, 8, 6));

    /** @param vorlage Spalte zum Vorbelegen (beim Ändern) oder null (neue Spalte) */
    public SpaltenFormular(Column vorlage) {
        if (vorlage == null) {
            typBox.setSelectedItem(ColumnType.TEXT);
            laengeFeld.setText("50");
        } else {
            nameFeld.setText(vorlage.getName());
            typBox.setSelectedItem(vorlage.getTyp());
            boolean mitLaenge = vorlage.getTyp() == ColumnType.TEXT || vorlage.hatDecimalFormat();
            laengeFeld.setText(mitLaenge ? vorlage.getLaengeFeld() : "");
            pkBox.setSelected(vorlage.isPrimaerSchluessel());
            uniqueBox.setSelected(vorlage.isEindeutig());
        }
        // PK ist immer eindeutig: dann UNIQUE ausgrauen
        pkBox.addActionListener(e -> uniqueBox.setEnabled(!pkBox.isSelected()));
        uniqueBox.setEnabled(!pkBox.isSelected());

        panel.add(new JLabel("Name der Spalte:"));
        panel.add(nameFeld);
        panel.add(new JLabel("Typ:"));
        panel.add(typBox);
        panel.add(new JLabel("Länge (TEXT = VARCHAR(n)) / DECIMAL p,s:"));
        panel.add(laengeFeld);
        panel.add(new JLabel("Schlüssel:"));
        panel.add(pkBox);
        panel.add(new JLabel(""));
        panel.add(uniqueBox);
    }

    /** Zeigt das Formular als Dialog. Gibt true zurück, wenn der Benutzer OK gedrückt hat. */
    public boolean zeige(Component eltern, String titel) {
        int antwort = JOptionPane.showConfirmDialog(eltern, panel, titel,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        return antwort == JOptionPane.OK_OPTION;
    }

    public String getName() {
        return nameFeld.getText().trim();
    }

    public ColumnType getTyp() {
        return (ColumnType) typBox.getSelectedItem();
    }

    public String getLaenge() {
        return laengeFeld.getText().trim();
    }

    public boolean isPk() {
        return pkBox.isSelected();
    }

    public boolean isUnique() {
        return uniqueBox.isSelected() && !pkBox.isSelected();
    }
}