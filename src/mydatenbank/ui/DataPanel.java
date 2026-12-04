package mydatenbank.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.RowFilter;
import javax.swing.RowSorter;
import javax.swing.SortOrder;
import javax.swing.event.RowSorterEvent;
import javax.swing.event.RowSorterListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableColumn;
import javax.swing.table.TableRowSorter;

import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.Table;
import mydatenbank.model.UndoSpeicher;

/**
 * Zeigt die Daten einer Tabelle in einer JTable.
 * Oben liegt eine Abfrageleiste (WHERE, ORDER BY, optionales SELECT),
 * dazu die gleichwertige SQL-Anzeige für den Lern-Effekt.
 * Bearbeiten und Löschen treffen immer die Originalzeile (convertRowIndexToModel).
 */
public class DataPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private static final String[] OPERATOREN = {
            "=", "!=", "<", "<=", ">", ">=", "enthält", "beginnt mit", "IST LEER", "IST NICHT LEER"
    };

    private Table tabelle = null;
    private final Runnable beiAenderung;
    private Runnable beiJoin = null;
    private final DatenModell modell = new DatenModell();
    private final JTable jtable = new JTable(modell);
    private TableRowSorter<DatenModell> sorter = null;

    private final JLabel titel = new JLabel("Keine Tabelle ausgewählt");
    private final JLabel info = new JLabel(" ");
    private final JPanel bedingungsListe = new JPanel();
    private final List<BedingungsZeile> bedingungen = new ArrayList<>();
    private final JComboBox<String> sortSpalteBox = new JComboBox<>();
    private final JComboBox<String> sortRichtungBox = new JComboBox<>(new String[] { "Aufsteigend", "Absteigend" });
    private final JTextArea sqlAnzeige = new JTextArea(2, 80);
    private boolean[] spalteSichtbar = new boolean[0];
    private boolean sortierungAusCombo = false;
    private UndoSpeicher undo = null; // für Rückgängig (Strg+Z)

    public DataPanel(Runnable beiAenderung) {
        this.beiAenderung = beiAenderung;
        setLayout(new BorderLayout(4, 4));

        jtable.setRowHeight(24);
        jtable.setFillsViewportHeight(true);
        jtable.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);

        bedingungsListe.setLayout(new BoxLayout(bedingungsListe, BoxLayout.Y_AXIS));

        JButton bedingungPlus = new JButton("Bedingung hinzufügen");
        bedingungPlus.addActionListener(e -> bedingungHinzufuegen());
        JButton filterAnwenden = new JButton("Filter anwenden");
        filterAnwenden.addActionListener(e -> filterAnwenden());
        JButton filterReset = new JButton("Filter zurücksetzen");
        filterReset.addActionListener(e -> filterZuruecksetzen());
        JButton spaltenWaehlen = new JButton("Spalten wählen...");
        spaltenWaehlen.addActionListener(e -> spaltenWaehlen());

        JPanel knoepfe = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        knoepfe.add(bedingungPlus);
        knoepfe.add(filterAnwenden);
        knoepfe.add(filterReset);
        knoepfe.add(spaltenWaehlen);
        knoepfe.add(new JLabel("  Sortieren nach:"));
        knoepfe.add(sortSpalteBox);
        knoepfe.add(sortRichtungBox);
        JButton sortieren = new JButton("Sortieren");
        sortieren.addActionListener(e -> sortierungAusAuswahl());
        knoepfe.add(sortieren);
        JButton joinKnopf = new JButton("JOIN anzeigen...");
        joinKnopf.addActionListener(e -> {
            if (beiJoin != null) {
                beiJoin.run();
            }
        });
        knoepfe.add(joinKnopf);

        sortSpalteBox.setPrototypeDisplayValue("buchungstag____");
        sortSpalteBox.addItem("(keine)");

        sqlAnzeige.setEditable(false);
        sqlAnzeige.setLineWrap(true);
        sqlAnzeige.setWrapStyleWord(true);
        sqlAnzeige.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        sqlAnzeige.setBackground(new Color(245, 245, 245));
        sqlAnzeige.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 6, 4, 6));
        JScrollPane sqlScroll = new JScrollPane(sqlAnzeige);
        sqlScroll.setPreferredSize(new Dimension(100, 48));

        JPanel oben = new JPanel();
        oben.setLayout(new BoxLayout(oben, BoxLayout.Y_AXIS));
        JPanel titelZeile = new JPanel(new BorderLayout());
        titelZeile.add(titel, BorderLayout.WEST);
        titelZeile.add(info, BorderLayout.EAST);
        oben.add(titelZeile);
        oben.add(new JLabel("  Filter (WHERE) – mehrere Bedingungen gelten gleichzeitig (UND):"));
        oben.add(bedingungsListe);
        oben.add(knoepfe);
        oben.add(new JLabel("  Gleichwertiger SQL-Befehl (zum Lernen):"));
        oben.add(sqlScroll);

        JButton neueZeile = new JButton("Zeile hinzufügen");
        neueZeile.addActionListener(e -> zeileHinzufuegen());
        JButton loeschen = new JButton("Ausgewählte Zeilen löschen");
        loeschen.addActionListener(e -> zeilenLoeschen());
        JPanel unten = new JPanel(new FlowLayout(FlowLayout.LEFT));
        unten.add(neueZeile);
        unten.add(loeschen);

        add(oben, BorderLayout.NORTH);
        add(new JScrollPane(jtable), BorderLayout.CENTER);
        add(unten, BorderLayout.SOUTH);
    }

    /** Wird vom Hauptfenster gesetzt: Hier werden Datenänderungen für Rückgängig (Strg+Z) gemerkt. */
    public void setUndo(UndoSpeicher undo) {
        this.undo = undo;
    }

    /**
     * Strg+Z auch direkt in der Tabelle: Ohne diese Zeilen würde die JTable bei Strg+Z
     * eine Zelle zum Bearbeiten öffnen, statt das Menü "Rückgängig" auszuführen.
     */
    public void setRueckgaengigAktion(javax.swing.Action aktion) {
        Object taste = aktion.getValue(javax.swing.Action.ACCELERATOR_KEY);
        if (taste instanceof javax.swing.KeyStroke) {
            jtable.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put((javax.swing.KeyStroke) taste, "rueckgaengig");
            jtable.getInputMap(JComponent.WHEN_FOCUSED).put((javax.swing.KeyStroke) taste, "rueckgaengig");
            jtable.getActionMap().put("rueckgaengig", aktion);
        }
    }

    /** Merkt sich den Zustand vor einer erfolgreichen Änderung (falls ein UndoSpeicher gesetzt ist). */
    private void fuerUndoMerken(List<String[]> vorher, String beschreibung) {
        if (undo != null) {
            undo.merken(tabelle, vorher, beschreibung);
        }
    }

    /** Zeigt die Daten neu an, ohne Filter und Sortierung zurückzusetzen (zum Beispiel nach Rückgängig). */
    public void datenNeuAnzeigen() {
        bearbeitungBeenden();
        modell.fireTableDataChanged();
        filterAnwenden();
        infoAktualisieren();
    }

    /** Wird vom Hauptfenster gesetzt, damit der Knopf „JOIN anzeigen..." den Dialog öffnet. */
    public void setBeiJoin(Runnable beiJoin) {
        this.beiJoin = beiJoin;
    }

    /** Die gerade angezeigte Tabelle (oder null). */
    public Table getTabelle() {
        return tabelle;
    }

    /** Zeigt eine Tabelle an (null = leere Ansicht). */
    public void setTabelle(Table neu) {
        bearbeitungBeenden();
        jtable.setRowSorter(null);
        sorter = null;
        tabelle = neu;
        bedingungen.clear();
        bedingungsListe.removeAll();
        modell.fireTableStructureChanged();

        sortSpalteBox.removeAllItems();
        sortSpalteBox.addItem("(keine)");
        if (tabelle != null) {
            int n = tabelle.getSpalten().size();
            spalteSichtbar = new boolean[n];
            for (int i = 0; i < n; i++) {
                spalteSichtbar[i] = true;
                sortSpalteBox.addItem(tabelle.getSpalten().get(i).getName());
            }
            sortRichtungBox.setSelectedIndex(0);
            sorter = new TableRowSorter<>(modell);
            for (int i = 0; i < n; i++) {
                final ColumnType typ = tabelle.getSpalten().get(i).getTyp();
                sorter.setComparator(i, (x, y) -> typ.vergleicheZumSortieren(String.valueOf(x), String.valueOf(y)));
            }
            sorter.addRowSorterListener(new RowSorterListener() {
                @Override
                public void sorterChanged(RowSorterEvent e) {
                    if (!sortierungAusCombo) {
                        sortComboAnpassen();
                    }
                    sqlAktualisieren();
                    infoAktualisieren();
                }
            });
            jtable.setRowSorter(sorter);
        } else {
            spalteSichtbar = new boolean[0];
            jtable.setRowSorter(null);
        }
        titel.setText(tabelle == null ? "Keine Tabelle ausgewählt" : "Tabelle: " + tabelle.getName());
        sqlAktualisieren();
        infoAktualisieren();
        bedingungsListe.revalidate();
        bedingungsListe.repaint();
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

    // ------------------------------------------------------------------
    // Filter, Sortierung, Spalten, SQL
    // ------------------------------------------------------------------

    private void bedingungHinzufuegen() {
        if (tabelle == null) {
            JOptionPane.showMessageDialog(this, "Bitte zuerst links eine Tabelle auswählen.",
                    "Hinweis", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        BedingungsZeile b = new BedingungsZeile();
        bedingungen.add(b);
        bedingungsListe.add(b.zeile);
        bedingungsListe.revalidate();
        bedingungsListe.repaint();
    }

    private void bedingungEntfernen(BedingungsZeile b) {
        bedingungen.remove(b);
        bedingungsListe.remove(b.zeile);
        bedingungsListe.revalidate();
        bedingungsListe.repaint();
        filterAnwenden();
    }

    private void filterAnwenden() {
        if (sorter == null) {
            return;
        }
        if (bedingungen.isEmpty()) {
            sorter.setRowFilter(null);
        } else {
            sorter.setRowFilter(new RowFilter<DatenModell, Integer>() {
                @Override
                public boolean include(RowFilter.Entry<? extends DatenModell, ? extends Integer> eintrag) {
                    int zeile = eintrag.getIdentifier();
                    String[] werte = tabelle.getZeilen().get(zeile);
                    for (BedingungsZeile b : bedingungen) {
                        if (!b.passt(werte)) {
                            return false;
                        }
                    }
                    return true;
                }
            });
        }
        sqlAktualisieren();
        infoAktualisieren();
    }

    private void filterZuruecksetzen() {
        bearbeitungBeenden();
        bedingungen.clear();
        bedingungsListe.removeAll();
        bedingungsListe.revalidate();
        bedingungsListe.repaint();
        if (sorter != null) {
            sorter.setRowFilter(null);
            sortierungAusCombo = true;
            try {
                sorter.setSortKeys(null);
            } finally {
                sortierungAusCombo = false;
            }
        }
        if (sortSpalteBox.getItemCount() > 0) {
            sortSpalteBox.setSelectedIndex(0);
        }
        sortRichtungBox.setSelectedIndex(0);
        sqlAktualisieren();
        infoAktualisieren();
    }

    private void sortierungAusAuswahl() {
        if (sorter == null || tabelle == null) {
            return;
        }
        int gewaehlt = sortSpalteBox.getSelectedIndex();
        sortierungAusCombo = true;
        try {
            if (gewaehlt <= 0) {
                sorter.setSortKeys(null);
            } else {
                SortOrder richtung = sortRichtungBox.getSelectedIndex() == 1
                        ? SortOrder.DESCENDING : SortOrder.ASCENDING;
                List<RowSorter.SortKey> keys = new ArrayList<>();
                keys.add(new RowSorter.SortKey(gewaehlt - 1, richtung));
                sorter.setSortKeys(keys);
            }
        } finally {
            sortierungAusCombo = false;
        }
        sqlAktualisieren();
        infoAktualisieren();
    }

    /** Übernimmt die Sortierung vom Spaltenkopf in die Auswahlbox. */
    private void sortComboAnpassen() {
        if (sorter == null || sortSpalteBox.getItemCount() == 0) {
            return;
        }
        List<? extends RowSorter.SortKey> keys = sorter.getSortKeys();
        if (keys == null || keys.isEmpty()) {
            sortSpalteBox.setSelectedIndex(0);
            return;
        }
        RowSorter.SortKey k = keys.get(0);
        int spalte = k.getColumn() + 1;
        if (spalte >= 0 && spalte < sortSpalteBox.getItemCount()) {
            sortSpalteBox.setSelectedIndex(spalte);
        }
        sortRichtungBox.setSelectedIndex(k.getSortOrder() == SortOrder.DESCENDING ? 1 : 0);
    }

    private void spaltenWaehlen() {
        if (tabelle == null || spalteSichtbar.length == 0) {
            JOptionPane.showMessageDialog(this, "Bitte zuerst links eine Tabelle auswählen.",
                    "Hinweis", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        JCheckBox[] boxen = new JCheckBox[spalteSichtbar.length];
        JPanel panel = new JPanel(new GridLayout(0, 1, 4, 2));
        panel.add(new JLabel("Welche Spalten sollen sichtbar sein? (mindestens eine)"));
        for (int i = 0; i < boxen.length; i++) {
            boxen[i] = new JCheckBox(tabelle.getSpalten().get(i).getName(), spalteSichtbar[i]);
            panel.add(boxen[i]);
        }
        int antwort = JOptionPane.showConfirmDialog(this, panel, "Spalten wählen (SELECT)",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (antwort != JOptionPane.OK_OPTION) {
            return;
        }
        int anzahl = 0;
        boolean[] neu = new boolean[boxen.length];
        for (int i = 0; i < boxen.length; i++) {
            neu[i] = boxen[i].isSelected();
            if (neu[i]) {
                anzahl++;
            }
        }
        if (anzahl == 0) {
            JOptionPane.showMessageDialog(this, "Mindestens eine Spalte muss sichtbar bleiben.",
                    "Hinweis", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        spalteSichtbar = neu;
        spaltenSichtbarkeitAnwenden();
        sqlAktualisieren();
    }

    private void spaltenSichtbarkeitAnwenden() {
        if (tabelle == null) {
            return;
        }
        for (int i = 0; i < spalteSichtbar.length; i++) {
            int sicht = jtable.convertColumnIndexToView(i);
            if (sicht < 0) {
                continue;
            }
            TableColumn col = jtable.getColumnModel().getColumn(sicht);
            if (spalteSichtbar[i]) {
                col.setMinWidth(15);
                col.setMaxWidth(Integer.MAX_VALUE);
                col.setPreferredWidth(100);
                col.setResizable(true);
            } else {
                col.setMinWidth(0);
                col.setPreferredWidth(0);
                col.setMaxWidth(0);
                col.setResizable(false);
            }
        }
    }

    private void sqlAktualisieren() {
        if (tabelle == null) {
            sqlAnzeige.setText("");
            return;
        }
        StringBuilder sb = new StringBuilder("SELECT ");
        List<String> sichtbar = new ArrayList<>();
        for (int i = 0; i < tabelle.getSpalten().size(); i++) {
            if (i < spalteSichtbar.length && spalteSichtbar[i]) {
                sichtbar.add(tabelle.getSpalten().get(i).getName());
            }
        }
        if (sichtbar.isEmpty() || sichtbar.size() == tabelle.getSpalten().size()) {
            sb.append("*");
        } else {
            for (int i = 0; i < sichtbar.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(sichtbar.get(i));
            }
        }
        sb.append(" FROM ").append(tabelle.getName());
        List<String> where = new ArrayList<>();
        for (BedingungsZeile b : bedingungen) {
            String teil = b.alsSql();
            if (teil != null) {
                where.add(teil);
            }
        }
        if (!where.isEmpty()) {
            sb.append(" WHERE ");
            for (int i = 0; i < where.size(); i++) {
                if (i > 0) {
                    sb.append(" AND ");
                }
                sb.append(where.get(i));
            }
        }
        if (sorter != null && sorter.getSortKeys() != null && !sorter.getSortKeys().isEmpty()) {
            sb.append(" ORDER BY ");
            List<? extends RowSorter.SortKey> keys = sorter.getSortKeys();
            for (int i = 0; i < keys.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                int nr = keys.get(i).getColumn();
                if (nr >= 0 && nr < tabelle.getSpalten().size()) {
                    sb.append(tabelle.getSpalten().get(nr).getName());
                    if (keys.get(i).getSortOrder() == SortOrder.DESCENDING) {
                        sb.append(" DESC");
                    } else {
                        sb.append(" ASC");
                    }
                }
            }
        }
        sb.append(";");
        sqlAnzeige.setText(sb.toString());
    }

    private void infoAktualisieren() {
        if (tabelle == null) {
            info.setText(" ");
        } else {
            info.setText("   " + jtable.getRowCount() + " von " + tabelle.anzahlZeilen() + " Zeilen sichtbar  ");
        }
    }

    /**
     * Vergleicht eine Zelle typgerecht mit einem Filterwert.
     * @return negativ, 0 oder positiv; null, wenn der Vergleich nicht möglich ist
     */
    private static Integer typVergleich(ColumnType typ, String zelle, String wert) {
        return typ.vergleicheWerte(zelle, wert);
    }

    private static String sqlEscape(String s) {
        return "'" + (s == null ? "" : s.replace("'", "''")) + "'";
    }

    private void fehler(String meldung) {
        JOptionPane.showMessageDialog(this, meldung, "Bitte prüfen", JOptionPane.ERROR_MESSAGE);
    }

    // ------------------------------------------------------------------
    // Eine Filter-Bedingung (eine Zeile in der Leiste)
    // ------------------------------------------------------------------

    private class BedingungsZeile {
        final JComboBox<String> spalteBox = new JComboBox<>();
        final JComboBox<String> opBox = new JComboBox<>(OPERATOREN);
        final JTextField wertFeld = new JTextField(14);
        final JPanel zeile = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 1));

        BedingungsZeile() {
            if (tabelle != null) {
                for (Column c : tabelle.getSpalten()) {
                    spalteBox.addItem(c.getName());
                }
            }
            JButton weg = new JButton("Entfernen");
            weg.addActionListener(e -> bedingungEntfernen(this));
            opBox.addActionListener(e -> wertFeld.setEnabled(brauchtWert()));
            wertFeld.addActionListener(e -> filterAnwenden());
            zeile.add(new JLabel("Spalte:"));
            zeile.add(spalteBox);
            zeile.add(opBox);
            zeile.add(new JLabel("Wert:"));
            zeile.add(wertFeld);
            zeile.add(weg);
            zeile.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
            zeile.setAlignmentX(LEFT_ALIGNMENT);
        }

        private boolean brauchtWert() {
            String op = String.valueOf(opBox.getSelectedItem());
            return !"IST LEER".equals(op) && !"IST NICHT LEER".equals(op);
        }

        boolean passt(String[] zeileWerte) {
            if (tabelle == null) {
                return true;
            }
            int nr = tabelle.spaltenIndex(String.valueOf(spalteBox.getSelectedItem()));
            if (nr < 0 || nr >= zeileWerte.length) {
                return true;
            }
            Column c = tabelle.getSpalten().get(nr);
            String zelle = zeileWerte[nr] == null ? "" : zeileWerte[nr];
            String op = String.valueOf(opBox.getSelectedItem());
            String wert = wertFeld.getText() == null ? "" : wertFeld.getText();
            if ("IST LEER".equals(op)) {
                return zelle.trim().isEmpty();
            }
            if ("IST NICHT LEER".equals(op)) {
                return !zelle.trim().isEmpty();
            }
            if ("enthält".equals(op)) {
                return zelle.toLowerCase().contains(wert.toLowerCase());
            }
            if ("beginnt mit".equals(op)) {
                return zelle.toLowerCase().startsWith(wert.toLowerCase());
            }
            Integer vgl = typVergleich(c.getTyp(), zelle, wert);
            if (vgl == null) {
                return false;
            }
            int v = vgl.intValue();
            if ("=".equals(op)) {
                return v == 0;
            }
            if ("!=".equals(op)) {
                return v != 0;
            }
            if ("<".equals(op)) {
                return v < 0;
            }
            if ("<=".equals(op)) {
                return v <= 0;
            }
            if (">".equals(op)) {
                return v > 0;
            }
            if (">=".equals(op)) {
                return v >= 0;
            }
            return true;
        }

        String alsSql() {
            String name = String.valueOf(spalteBox.getSelectedItem());
            if (name == null || "null".equals(name)) {
                return null;
            }
            String op = String.valueOf(opBox.getSelectedItem());
            String wert = wertFeld.getText() == null ? "" : wertFeld.getText();
            if ("IST LEER".equals(op)) {
                return "(" + name + " IS NULL OR " + name + " = '')";
            }
            if ("IST NICHT LEER".equals(op)) {
                return "(" + name + " IS NOT NULL AND " + name + " <> '')";
            }
            if ("enthält".equals(op)) {
                return name + " LIKE " + sqlEscape("%" + wert + "%");
            }
            if ("beginnt mit".equals(op)) {
                return name + " LIKE " + sqlEscape(wert + "%");
            }
            String sqlOp = op;
            if ("!=".equals(op)) {
                sqlOp = "<>";
            }
            return name + " " + sqlOp + " " + sqlEscape(wert);
        }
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
                return;
            }
            List<String[]> vorher = UndoSpeicher.kopiereZeilen(tabelle); // Zustand vor der Änderung
            String f = tabelle.zeileHinzufuegen(werte);
            if (f == null) {
                fuerUndoMerken(vorher, "Zeile hinzugefügt");
                break;
            }
            fehler(f);
        }
        modell.fireTableDataChanged();
        filterAnwenden();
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
            } else if (c.hatStandardwert()) {
                beschriftung += " - leer lassen = " + c.getStandardwert();
            }
            if (c.getTyp() == ColumnType.DATE) {
                beschriftung += " - Format 2026-12-31";
            } else if (c.getTyp() == ColumnType.TIME) {
                beschriftung += " - Format 14:30 oder 14:30:00";
            } else if (c.getTyp() == ColumnType.DATETIME) {
                beschriftung += " - Format 2026-12-04 08:00";
            } else if (c.hatDecimalFormat()) {
                beschriftung += " - " + c.typAnzeige();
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

    /** Löscht die markierten Zeilen (nach Rückfrage). Nutzt die Originalnummern, auch wenn gefiltert wird. */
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
                markiert.length + " Zeile(n) wirklich löschen?\n(Mit Bearbeiten > Rückgängig oder Strg+Z kannst du das zurücknehmen.)",
                "Zeilen löschen", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (antwort != JOptionPane.YES_OPTION) {
            return;
        }
        List<Integer> nummern = new ArrayList<>();
        for (int sicht : markiert) {
            nummern.add(Integer.valueOf(jtable.convertRowIndexToModel(sicht)));
        }
        List<String[]> vorher = UndoSpeicher.kopiereZeilen(tabelle); // Zustand vor dem Löschen
        String blockiert = tabelle.zeilenLoeschen(nummern);
        if (blockiert != null) {
            fehler(blockiert);
            return;
        }
        fuerUndoMerken(vorher, markiert.length + " Zeile(n) gelöscht");
        modell.fireTableDataChanged();
        filterAnwenden();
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
            String alt = tabelle.getZeilen().get(zeile)[spalte];
            List<String[]> vorher = UndoSpeicher.kopiereZeilen(tabelle); // Zustand vor der Änderung
            String f = tabelle.zelleAendern(zeile, spalte, text);
            if (f != null) {
                fehler(f);
                return;
            }
            if (!alt.equals(tabelle.getZeilen().get(zeile)[spalte])) {
                // nur echte Änderungen merken (gleicher Wert = nichts zum Rückgängigmachen)
                fuerUndoMerken(vorher, "Zelle " + tabelle.getSpalten().get(spalte).getName() + " geändert");
            }
            fireTableRowsUpdated(zeile, zeile);
            filterAnwenden();
            beiAenderung.run();
        }
    }
}