package mydatenbank.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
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
                sorter.setComparator(i, comparatorFuer(tabelle.getSpalten().get(i).getTyp()));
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

    private static Comparator<Object> comparatorFuer(ColumnType typ) {
        if (typ == ColumnType.INT || typ == ColumnType.DECIMAL) {
            return (x, y) -> vergleicheZahlen(String.valueOf(x), String.valueOf(y));
        }
        if (typ == ColumnType.DATE) {
            return (x, y) -> vergleicheDatum(String.valueOf(x), String.valueOf(y));
        }
        if (typ == ColumnType.BOOLEAN) {
            return (x, y) -> Boolean.compare(istWahr(String.valueOf(x)), istWahr(String.valueOf(y)));
        }
        return (x, y) -> String.valueOf(x).compareToIgnoreCase(String.valueOf(y));
    }

    private static int vergleicheZahlen(String a, String b) {
        if (istLeer(a) && istLeer(b)) {
            return 0;
        }
        if (istLeer(a)) {
            return -1;
        }
        if (istLeer(b)) {
            return 1;
        }
        try {
            return new BigDecimal(a.trim().replace(',', '.')).compareTo(new BigDecimal(b.trim().replace(',', '.')));
        } catch (NumberFormatException e) {
            return a.compareToIgnoreCase(b);
        }
    }

    private static int vergleicheDatum(String a, String b) {
        if (istLeer(a) && istLeer(b)) {
            return 0;
        }
        if (istLeer(a)) {
            return -1;
        }
        if (istLeer(b)) {
            return 1;
        }
        try {
            return LocalDate.parse(a.trim()).compareTo(LocalDate.parse(b.trim()));
        } catch (DateTimeParseException e) {
            return a.compareToIgnoreCase(b);
        }
    }

    private static boolean istLeer(String s) {
        return s == null || s.trim().isEmpty() || "null".equalsIgnoreCase(s);
    }

    private static boolean istWahr(String s) {
        if (s == null) {
            return false;
        }
        String k = s.trim().toLowerCase();
        return k.equals("true") || k.equals("wahr") || k.equals("ja") || k.equals("1");
    }

    /**
     * Vergleicht eine Zelle typgerecht mit einem Filterwert.
     * @return negativ, 0 oder positiv; null, wenn der Vergleich nicht möglich ist
     */
    private static Integer typVergleich(ColumnType typ, String zelle, String wert) {
        if (typ == ColumnType.INT || typ == ColumnType.DECIMAL) {
            try {
                return Integer.valueOf(new BigDecimal(zelle.trim().replace(',', '.'))
                        .compareTo(new BigDecimal(wert.trim().replace(',', '.'))));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (typ == ColumnType.DATE) {
            try {
                return Integer.valueOf(LocalDate.parse(zelle.trim()).compareTo(LocalDate.parse(wert.trim())));
            } catch (DateTimeParseException e) {
                return null;
            }
        }
        if (typ == ColumnType.BOOLEAN) {
            return Integer.valueOf(Boolean.compare(istWahr(zelle), istWahr(wert)));
        }
        return Integer.valueOf(zelle.compareToIgnoreCase(wert));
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
            String f = tabelle.zeileHinzufuegen(werte);
            if (f == null) {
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
                markiert.length + " Zeile(n) wirklich löschen?\nDas kann man nicht rückgängig machen.",
                "Zeilen löschen", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (antwort != JOptionPane.YES_OPTION) {
            return;
        }
        List<Integer> nummern = new ArrayList<>();
        for (int sicht : markiert) {
            nummern.add(Integer.valueOf(jtable.convertRowIndexToModel(sicht)));
        }
        String blockiert = tabelle.zeilenLoeschen(nummern);
        if (blockiert != null) {
            fehler(blockiert);
            return;
        }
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
            String f = tabelle.zelleAendern(zeile, spalte, text);
            if (f != null) {
                fehler(f);
                return;
            }
            fireTableRowsUpdated(zeile, zeile);
            filterAnwenden();
            beiAenderung.run();
        }
    }
}