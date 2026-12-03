package mydatenbank.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.RowFilter;
import javax.swing.SwingUtilities;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableRowSorter;

import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.Database;
import mydatenbank.model.Table;

/**
 * Zeigt zwei Tabellen verbunden über einen vorhandenen Fremdschlüssel
 * (INNER JOIN, LEFT JOIN oder RIGHT JOIN). Die Ansicht ist nur zum Lesen.
 */
public class JoinDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private static final String[] OPERATOREN = {
            "=", "!=", "<", "<=", ">", ">=", "enthält", "beginnt mit", "IST LEER", "IST NICHT LEER"
    };

    private final Database datenbank;
    private final JComboBox<String> tabelleBox = new JComboBox<>();
    private final JComboBox<String> fkBox = new JComboBox<>();
    private final JComboBox<String> artBox = new JComboBox<>(new String[] { "INNER JOIN", "LEFT JOIN", "RIGHT JOIN" });
    private final JPanel bedingungsListe = new JPanel();
    private final List<JoinBedingung> bedingungen = new ArrayList<>();
    private final JTextArea sqlAnzeige = new JTextArea(3, 80);
    private final JLabel info = new JLabel(" ");
    private final JoinModell modell = new JoinModell();
    private final JTable jtable = new JTable(modell);
    private TableRowSorter<JoinModell> sorter;

    private List<FkWahl> fkListe = new ArrayList<>();
    private String sqlBasis = "";

    /**
     * Öffnet den Dialog. Wenn es keinen Fremdschlüssel gibt, erscheint nur ein Hinweis.
     *
     * @param vorschlag gerade ausgewählte Tabelle (darf null sein)
     */
    public static void zeige(Component eltern, Database db, Table vorschlag) {
        if (db == null) {
            JOptionPane.showMessageDialog(eltern, "Bitte zuerst eine Datenbank öffnen.",
                    "Hinweis", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        List<Table> mitFk = tabellenMitFk(db);
        if (mitFk.isEmpty()) {
            JOptionPane.showMessageDialog(eltern,
                    "In dieser Datenbank gibt es keinen Fremdschlüssel.\n"
                            + "Lege zuerst einen fest (Tabelle > Fremdschlüssel festlegen...).",
                    "JOIN anzeigen", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        Window fenster = SwingUtilities.getWindowAncestor(eltern);
        if (fenster == null && eltern instanceof Window) {
            fenster = (Window) eltern;
        }
        JoinDialog d = new JoinDialog(fenster, db, vorschlag);
        d.setVisible(true);
    }

    private static List<Table> tabellenMitFk(Database db) {
        List<Table> liste = new ArrayList<>();
        for (Table t : db.getTabellen()) {
            if (hatFk(t)) {
                liste.add(t);
            }
        }
        return liste;
    }

    private static boolean hatFk(Table t) {
        for (Column c : t.getSpalten()) {
            if (c.hatFremdschluessel()) {
                return true;
            }
        }
        return false;
    }

    private JoinDialog(Window besitzer, Database db, Table vorschlag) {
        super(besitzer, "JOIN anzeigen – " + db.getName(), Dialog.ModalityType.APPLICATION_MODAL);
        this.datenbank = db;

        jtable.setRowHeight(24);
        jtable.setFillsViewportHeight(true);
        jtable.setAutoCreateRowSorter(false);

        for (Table t : tabellenMitFk(db)) {
            tabelleBox.addItem(t.getName());
        }
        if (vorschlag != null && hatFk(vorschlag)) {
            tabelleBox.setSelectedItem(vorschlag.getName());
        }
        tabelleBox.addActionListener(e -> fkListeFuellen());
        fkListeFuellen();

        JButton anzeigen = new JButton("Anzeigen");
        anzeigen.addActionListener(e -> ergebnisBauen());
        JPanel oben = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        oben.add(new JLabel("Tabelle mit FK:"));
        oben.add(tabelleBox);
        oben.add(new JLabel("Verbindung:"));
        oben.add(fkBox);
        oben.add(new JLabel("Art:"));
        oben.add(artBox);
        oben.add(anzeigen);

        bedingungsListe.setLayout(new BoxLayout(bedingungsListe, BoxLayout.Y_AXIS));
        JButton plus = new JButton("Bedingung hinzufügen");
        plus.addActionListener(e -> bedingungHinzufuegen());
        JButton filter = new JButton("Filter anwenden");
        filter.addActionListener(e -> filterAnwenden());
        JButton reset = new JButton("Filter zurücksetzen");
        reset.addActionListener(e -> filterZuruecksetzen());
        JPanel knoepfe = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        knoepfe.add(plus);
        knoepfe.add(filter);
        knoepfe.add(reset);

        sqlAnzeige.setEditable(false);
        sqlAnzeige.setLineWrap(true);
        sqlAnzeige.setWrapStyleWord(true);
        sqlAnzeige.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        sqlAnzeige.setBackground(new Color(245, 245, 245));
        sqlAnzeige.setBorder(javax.swing.BorderFactory.createEmptyBorder(4, 6, 4, 6));
        JScrollPane sqlScroll = new JScrollPane(sqlAnzeige);
        sqlScroll.setPreferredSize(new Dimension(100, 64));

        JPanel mitteOben = new JPanel();
        mitteOben.setLayout(new BoxLayout(mitteOben, BoxLayout.Y_AXIS));
        mitteOben.add(oben);
        mitteOben.add(new JLabel("  Filter (WHERE) – mehrere Bedingungen gelten gleichzeitig (UND)."
                + " Sortieren: auf eine Spaltenüberschrift klicken."));
        mitteOben.add(bedingungsListe);
        mitteOben.add(knoepfe);
        mitteOben.add(new JLabel("  Gleichwertiger SQL-Befehl (zum Lernen):"));
        mitteOben.add(sqlScroll);

        JPanel titelZeile = new JPanel(new BorderLayout());
        titelZeile.add(new JLabel("  Ergebnis (nur lesen)"), BorderLayout.WEST);
        titelZeile.add(info, BorderLayout.EAST);

        JPanel zentrum = new JPanel(new BorderLayout());
        zentrum.add(titelZeile, BorderLayout.NORTH);
        zentrum.add(new JScrollPane(jtable), BorderLayout.CENTER);

        JButton schliessen = new JButton("Schließen");
        schliessen.addActionListener(e -> dispose());
        JPanel unten = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        unten.add(schliessen);

        getContentPane().setLayout(new BorderLayout(4, 4));
        getContentPane().add(mitteOben, BorderLayout.NORTH);
        getContentPane().add(zentrum, BorderLayout.CENTER);
        getContentPane().add(unten, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(anzeigen);
        setSize(1100, 620);
        setLocationRelativeTo(besitzer);

        ergebnisBauen();
    }

    private void fkListeFuellen() {
        fkBox.removeAllItems();
        fkListe = new ArrayList<>();
        String name = (String) tabelleBox.getSelectedItem();
        Table t = datenbank.findeTabelle(name);
        if (t == null) {
            return;
        }
        for (Column c : t.getSpalten()) {
            if (c.hatFremdschluessel()) {
                Table ziel = datenbank.findeTabelle(c.getFkTabelle());
                if (ziel == null) {
                    continue;
                }
                FkWahl w = new FkWahl(t, c, ziel);
                fkListe.add(w);
                fkBox.addItem(w.anzeige());
            }
        }
    }

    private FkWahl aktuelleWahl() {
        int i = fkBox.getSelectedIndex();
        if (i < 0 || i >= fkListe.size()) {
            return null;
        }
        return fkListe.get(i);
    }

    private void ergebnisBauen() {
        FkWahl wahl = aktuelleWahl();
        if (wahl == null) {
            modell.setze(new String[0], new ColumnType[0], new ArrayList<>());
            sqlBasis = "";
            sqlAnzeige.setText("");
            info.setText(" ");
            return;
        }
        String artWahl = String.valueOf(artBox.getSelectedItem());
        boolean links = "LEFT JOIN".equals(artWahl);
        boolean rechts = "RIGHT JOIN".equals(artWahl);
        Table linksT = wahl.von;
        Table rechtsT = wahl.ziel;
        Column fk = wahl.spalte;
        int linksNr = linksT.spaltenIndex(fk.getName());
        int rechtsNr = rechtsT.spaltenIndex(fk.getFkSpalte());

        List<String> kopf = new ArrayList<>();
        List<ColumnType> typen = new ArrayList<>();
        for (Column c : linksT.getSpalten()) {
            kopf.add(linksT.getName() + "." + c.getName());
            typen.add(c.getTyp());
        }
        for (Column c : rechtsT.getSpalten()) {
            kopf.add(rechtsT.getName() + "." + c.getName());
            typen.add(c.getTyp());
        }

        List<String[]> zeilen = new ArrayList<>();
        if (linksNr >= 0 && rechtsNr >= 0) {
            if (rechts) {
                // RIGHT JOIN: alle Zeilen der Zieltabelle behalten, Reihenfolge wie in der Zieltabelle.
                // Ohne Partner bleiben die Spalten der FK-Tabelle leer (wie beim LEFT JOIN).
                for (String[] r : rechtsT.getZeilen()) {
                    String zielWert = rechtsNr < r.length && r[rechtsNr] != null ? r[rechtsNr] : "";
                    List<String[]> treffer = new ArrayList<>();
                    if (!zielWert.isEmpty()) {
                        for (String[] l : linksT.getZeilen()) {
                            String schluessel = linksNr < l.length && l[linksNr] != null ? l[linksNr] : "";
                            if (schluessel.equals(zielWert)) {
                                treffer.add(l);
                            }
                        }
                    }
                    if (treffer.isEmpty()) {
                        zeilen.add(kombiniere(leereZeile(linksT.getSpalten().size()), r));
                    } else {
                        for (String[] l : treffer) {
                            zeilen.add(kombiniere(l, r));
                        }
                    }
                }
            } else {
                // INNER JOIN und LEFT JOIN: von der Tabelle mit dem Fremdschlüssel ausgehen.
                for (String[] l : linksT.getZeilen()) {
                    String schluessel = linksNr < l.length && l[linksNr] != null ? l[linksNr] : "";
                    List<String[]> treffer = new ArrayList<>();
                    if (!schluessel.isEmpty()) {
                        for (String[] r : rechtsT.getZeilen()) {
                            String zielWert = rechtsNr < r.length && r[rechtsNr] != null ? r[rechtsNr] : "";
                            if (schluessel.equals(zielWert)) {
                                treffer.add(r);
                            }
                        }
                    }
                    if (treffer.isEmpty()) {
                        if (links) {
                            zeilen.add(kombiniere(l, leereZeile(rechtsT.getSpalten().size())));
                        }
                    } else {
                        for (String[] r : treffer) {
                            zeilen.add(kombiniere(l, r));
                        }
                    }
                }
            }
        }

        String[] kopfArr = kopf.toArray(new String[0]);
        ColumnType[] typArr = typen.toArray(new ColumnType[0]);
        modell.setze(kopfArr, typArr, zeilen);

        String art;
        if (rechts) {
            art = "RIGHT JOIN";
        } else if (links) {
            art = "LEFT JOIN";
        } else {
            art = "INNER JOIN";
        }
        StringBuilder sql = new StringBuilder("SELECT ");
        for (int i = 0; i < kopfArr.length; i++) {
            if (i > 0) {
                sql.append(", ");
            }
            sql.append(kopfArr[i]);
        }
        sql.append(" FROM ").append(linksT.getName())
                .append(" ").append(art).append(" ").append(rechtsT.getName())
                .append(" ON ").append(linksT.getName()).append(".").append(fk.getName())
                .append(" = ").append(rechtsT.getName()).append(".").append(fk.getFkSpalte());
        sqlBasis = sql.toString();

        jtable.setRowSorter(null);
        sorter = new TableRowSorter<>(modell);
        for (int i = 0; i < typArr.length; i++) {
            final ColumnType typ = typArr[i];
            sorter.setComparator(i, (x, y) -> typ.vergleicheZumSortieren(String.valueOf(x), String.valueOf(y)));
        }
        jtable.setRowSorter(sorter);

        bedingungen.clear();
        bedingungsListe.removeAll();
        bedingungsListe.revalidate();
        bedingungsListe.repaint();
        sqlAktualisieren();
        infoAktualisieren();
    }

    private static String[] leereZeile(int n) {
        String[] z = new String[n];
        for (int i = 0; i < n; i++) {
            z[i] = "";
        }
        return z;
    }

    private static String[] kombiniere(String[] links, String[] rechts) {
        String[] z = new String[links.length + rechts.length];
        System.arraycopy(links, 0, z, 0, links.length);
        System.arraycopy(rechts, 0, z, links.length, rechts.length);
        return z;
    }

    private void bedingungHinzufuegen() {
        if (modell.getColumnCount() == 0) {
            JOptionPane.showMessageDialog(this, "Bitte zuerst auf Anzeigen klicken.",
                    "Hinweis", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        JoinBedingung b = new JoinBedingung();
        bedingungen.add(b);
        bedingungsListe.add(b.zeile);
        bedingungsListe.revalidate();
        bedingungsListe.repaint();
        packBreiteHalten();
    }

    private void packBreiteHalten() {
        // Die Nord-Leiste wächst mit den Bedingungen; Größe des Dialogs beibehalten.
        revalidate();
    }

    private void bedingungEntfernen(JoinBedingung b) {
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
        sorter.setRowFilter(new RowFilter<JoinModell, Integer>() {
            @Override
            public boolean include(RowFilter.Entry<? extends JoinModell, ? extends Integer> eintrag) {
                int modellZeile = eintrag.getIdentifier().intValue();
                String[] werte = modell.zeile(modellZeile);
                for (JoinBedingung b : bedingungen) {
                    if (!b.passt(werte)) {
                        return false;
                    }
                }
                return true;
            }
        });
        sqlAktualisieren();
        infoAktualisieren();
    }

    private void filterZuruecksetzen() {
        bedingungen.clear();
        bedingungsListe.removeAll();
        bedingungsListe.revalidate();
        bedingungsListe.repaint();
        if (sorter != null) {
            sorter.setRowFilter(null);
        }
        sqlAktualisieren();
        infoAktualisieren();
    }

    private void sqlAktualisieren() {
        if (sqlBasis == null || sqlBasis.isEmpty()) {
            sqlAnzeige.setText("");
            return;
        }
        StringBuilder sb = new StringBuilder(sqlBasis);
        List<String> teile = new ArrayList<>();
        for (JoinBedingung b : bedingungen) {
            String t = b.alsSql();
            if (t != null) {
                teile.add(t);
            }
        }
        if (!teile.isEmpty()) {
            sb.append(" WHERE ");
            for (int i = 0; i < teile.size(); i++) {
                if (i > 0) {
                    sb.append(" AND ");
                }
                sb.append(teile.get(i));
            }
        }
        sb.append(";");
        sqlAnzeige.setText(sb.toString());
    }

    private void infoAktualisieren() {
        int sichtbar = jtable.getRowCount();
        int gesamt = modell.getRowCount();
        info.setText("   " + sichtbar + " von " + gesamt + " Zeilen sichtbar  ");
    }

    private static String sqlEscape(String s) {
        return "'" + (s == null ? "" : s.replace("'", "''")) + "'";
    }

    // ------------------------------------------------------------------
    // Hilfsklassen
    // ------------------------------------------------------------------

    private static final class FkWahl {
        final Table von;
        final Column spalte;
        final Table ziel;

        FkWahl(Table von, Column spalte, Table ziel) {
            this.von = von;
            this.spalte = spalte;
            this.ziel = ziel;
        }

        String anzeige() {
            return von.getName() + "." + spalte.getName() + " → " + ziel.getName() + "." + spalte.getFkSpalte();
        }
    }

    private static final class JoinModell extends AbstractTableModel {
        private static final long serialVersionUID = 1L;
        private String[] kopf = new String[0];
        private ColumnType[] typen = new ColumnType[0];
        private List<String[]> zeilen = new ArrayList<>();

        void setze(String[] kopf, ColumnType[] typen, List<String[]> zeilen) {
            this.kopf = kopf;
            this.typen = typen;
            this.zeilen = zeilen;
            fireTableStructureChanged();
        }

        String[] zeile(int nr) {
            return zeilen.get(nr);
        }

        ColumnType typ(int spalte) {
            if (spalte < 0 || spalte >= typen.length) {
                return ColumnType.TEXT;
            }
            return typen[spalte];
        }

        String spaltenName(int spalte) {
            if (spalte < 0 || spalte >= kopf.length) {
                return "";
            }
            return kopf[spalte];
        }

        @Override
        public int getRowCount() {
            return zeilen.size();
        }

        @Override
        public int getColumnCount() {
            return kopf.length;
        }

        @Override
        public String getColumnName(int spalte) {
            return kopf[spalte];
        }

        @Override
        public Object getValueAt(int zeile, int spalte) {
            String[] z = zeilen.get(zeile);
            if (spalte < 0 || spalte >= z.length || z[spalte] == null) {
                return "";
            }
            return z[spalte];
        }

        @Override
        public boolean isCellEditable(int zeile, int spalte) {
            return false;
        }
    }

    private class JoinBedingung {
        final JComboBox<String> spalteBox = new JComboBox<>();
        final JComboBox<String> opBox = new JComboBox<>(OPERATOREN);
        final JTextField wertFeld = new JTextField(14);
        final JPanel zeile = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 1));

        JoinBedingung() {
            for (int i = 0; i < modell.getColumnCount(); i++) {
                spalteBox.addItem(modell.spaltenName(i));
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
            zeile.setAlignmentX(Component.LEFT_ALIGNMENT);
        }

        private boolean brauchtWert() {
            String op = String.valueOf(opBox.getSelectedItem());
            return !"IST LEER".equals(op) && !"IST NICHT LEER".equals(op);
        }

        boolean passt(String[] zeileWerte) {
            String name = String.valueOf(spalteBox.getSelectedItem());
            int nr = -1;
            for (int i = 0; i < modell.getColumnCount(); i++) {
                if (modell.spaltenName(i).equals(name)) {
                    nr = i;
                    break;
                }
            }
            if (nr < 0 || zeileWerte == null || nr >= zeileWerte.length) {
                return true;
            }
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
            Integer vgl = modell.typ(nr).vergleicheWerte(zelle, wert);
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
}
