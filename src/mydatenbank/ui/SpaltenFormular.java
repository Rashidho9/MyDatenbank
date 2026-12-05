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
 * Ein kleines Formular für eine Spalte mit ALLEN Einstellungen an einem Ort:
 * Name, Typ, Länge, PK, UNIQUE, NOT NULL (Pflichtfeld) und DEFAULT (Standardwert).
 * Wird im ER-Editor für "Neue Spalte" und "Spalte ändern" benutzt.
 * Die Prüfung der Eingaben macht danach der ErEditorService.
 * Jedes Feld hat einen Tooltip mit einer kurzen Erklärung (Maus darüber halten).
 */
public class SpaltenFormular {

    private final JTextField nameFeld = new JTextField(15);
    private final JComboBox<ColumnType> typBox = new JComboBox<>(ColumnType.values());
    private final JTextField laengeFeld = new JTextField(6);
    private final JCheckBox pkBox = new JCheckBox("Primärschlüssel (PK)");
    private final JCheckBox uniqueBox = new JCheckBox("Eindeutig (UNIQUE)");
    private final JCheckBox pflichtBox = new JCheckBox("Pflichtfeld (NOT NULL)");
    private final JTextField standardFeld = new JTextField(15);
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
            pflichtBox.setSelected(vorlage.isPflicht());
            standardFeld.setText(vorlage.getStandardwert());
        }
        // PK ist immer eindeutig und immer Pflicht: dann UNIQUE und NOT NULL ausgrauen
        pkBox.addActionListener(e -> pkGeaendert());
        pkGeaendert();

        // Tooltips: ein einfacher Satz pro Fachbegriff
        typBox.setToolTipText(Hilfetexte.alleTypen());
        typBox.addActionListener(e -> typBox.setToolTipText(Hilfetexte.tooltip(Hilfetexte.typ(getTyp()))));
        laengeFeld.setToolTipText(Hilfetexte.tooltip(Hilfetexte.LAENGE));
        pkBox.setToolTipText(Hilfetexte.tooltip(Hilfetexte.PK));
        uniqueBox.setToolTipText(Hilfetexte.tooltip(Hilfetexte.UNIQUE));
        pflichtBox.setToolTipText(Hilfetexte.tooltip(Hilfetexte.NOT_NULL));
        standardFeld.setToolTipText(Hilfetexte.tooltip(Hilfetexte.DEFAULT, "Leer lassen = kein Standardwert."));

        panel.add(new JLabel("Name der Spalte:"));
        panel.add(nameFeld);
        panel.add(beschriftung("Typ:", Hilfetexte.alleTypen()));
        panel.add(typBox);
        panel.add(beschriftung("Länge (TEXT = VARCHAR(n)) / DECIMAL p,s:", Hilfetexte.tooltip(Hilfetexte.LAENGE)));
        panel.add(laengeFeld);
        panel.add(beschriftung("Schlüssel:", Hilfetexte.tooltip(Hilfetexte.PK, Hilfetexte.UNIQUE)));
        panel.add(pkBox);
        panel.add(new JLabel(""));
        panel.add(uniqueBox);
        panel.add(beschriftung("Pflicht:", Hilfetexte.tooltip(Hilfetexte.NOT_NULL)));
        panel.add(pflichtBox);
        panel.add(beschriftung("Standardwert (DEFAULT):", Hilfetexte.tooltip(Hilfetexte.DEFAULT)));
        panel.add(standardFeld);
    }

    private static JLabel beschriftung(String text, String tooltip) {
        JLabel l = new JLabel(text);
        l.setToolTipText(tooltip);
        return l;
    }

    private void pkGeaendert() {
        boolean pk = pkBox.isSelected();
        uniqueBox.setEnabled(!pk);
        pflichtBox.setEnabled(!pk);
        if (pk) {
            pflichtBox.setSelected(true); // ein PK darf nie leer sein
        }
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

    public boolean isPflicht() {
        return pflichtBox.isSelected() || pkBox.isSelected();
    }

    public String getStandardwert() {
        return standardFeld.getText().trim();
    }
}