package mydatenbank.ui;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToolBar;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

import mydatenbank.csv.CsvImporter;
import mydatenbank.csv.CsvUtil;
import mydatenbank.editor.SchemaUndo;
import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.DatenPruefung;
import mydatenbank.model.Database;
import mydatenbank.model.Kardinalitaet;
import mydatenbank.model.Relation;
import mydatenbank.model.Table;
import mydatenbank.model.UndoSpeicher;
import mydatenbank.storage.BeispielDaten;
import mydatenbank.storage.Einstellungen;
import mydatenbank.storage.SqlExporter;
import mydatenbank.storage.Storage;

/**
 * Das Hauptfenster von "My Datenbank".
 * Links: Baum mit Datenbanken und Tabellen. Rechts: die Daten der gewählten Tabelle.
 * Oben: Menüleiste und Werkzeugleiste. Unten: Statuszeile.
 * Alles wird nach jeder Änderung automatisch gespeichert.
 */
public class MainFrame extends JFrame {

    private static final long serialVersionUID = 1L;

    private final Storage speicher = new Storage();
    private Database aktuell = null; // die geöffnete Datenbank

    private final DefaultMutableTreeNode wurzel = new DefaultMutableTreeNode("Datenbanken");
    private final DefaultTreeModel baumModell = new DefaultTreeModel(wurzel);
    private final JTree baum = new JTree(baumModell);
    private final DataPanel datenPanel;
    private final JLabel status = new JLabel(" ");
    private boolean baumWirdAktualisiert = false;
    private final ErPanel erPanel;
    private final JTabbedPane reiter = new JTabbedPane();
    private String erGeladenFuer = null; // für welche Datenbank das ER-Layout schon geladen wurde
    private final UndoSpeicher undo = new UndoSpeicher(); // die letzten Datenänderungen für Strg+Z
    private final SchemaUndo schemaUndo = new SchemaUndo(speicher); // die letzten Änderungen am Aufbau (ER-Diagramm)
    private final Einstellungen einstellungen = new Einstellungen(speicher.getWurzel());
    private ErEditorSteuerung erSteuerung = null; // Werkzeugleiste, Hinweiszeile, Maus und Tasten im ER-Diagramm

    public MainFrame() {
        super("My Datenbank");
        datenPanel = new DataPanel(() -> aktuelleTabelleSpeichern());
        datenPanel.setBeiJoin(this::joinAnzeigen);
        datenPanel.setUndo(undo); // das Daten-Panel merkt sich jede Änderung für Rückgängig

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                beenden();
            }
        });

        baum.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        baum.addTreeSelectionListener(e -> baumAuswahl());

        erPanel = new ErPanel(() -> erLayoutSpeichern());
        erEditorEinrichten(); // ER-Diagramm als Editor: Tabellen mit Maus und Tastatur bauen
        reiter.addTab("Daten", datenPanel);
        reiter.addTab("ER-Diagramm", erSteuerung.baueAnsicht(new JScrollPane(erPanel)));
        reiter.addChangeListener(e -> {
            if (reiter.getSelectedIndex() == 1) {
                erAktualisieren();
            }
        });

        JSplitPane teiler = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JScrollPane(baum), reiter);
        teiler.setDividerLocation(230);

        JToolBar werkzeugleiste = new JToolBar();
        JMenuBar menueLeiste = new JMenuBar();
        baueMenueUndWerkzeugleiste(menueLeiste, werkzeugleiste);
        setJMenuBar(menueLeiste);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(werkzeugleiste, BorderLayout.NORTH);
        getContentPane().add(teiler, BorderLayout.CENTER);
        getContentPane().add(status, BorderLayout.SOUTH);

        setSize(1100, 650);
        setLocationRelativeTo(null);

        boolean beispielNeu = false;
        String beispielFehler = null;
        try {
            speicher.bereitMachen();
            beispielNeu = BeispielDaten.anlegenWennNoetig(speicher);
        } catch (IOException e) {
            // Das Programm soll trotzdem starten, auch wenn das Beispiel nicht angelegt werden konnte.
            beispielFehler = e.getMessage();
        }
        baumAktualisieren();
        if (beispielNeu) {
            datenbankOeffnen(BeispielDaten.NAME);
            reiter.setSelectedIndex(1); // Reiter ER-Diagramm, damit die Linien sofort sichtbar sind
            setStatus("Willkommen! Die Beispiel-Datenbank wurde angelegt. Du siehst das ER-Diagramm mit den Beziehungen.");
        } else if (beispielFehler != null) {
            setStatus("Die Beispiel-Datenbank konnte nicht angelegt werden: " + beispielFehler);
        } else {
            setStatus("Willkommen! Lege mit Datenbank > Neue Datenbank los. Gespeichert wird in: " + speicher.getWurzel());
        }
        // Die Einführung erst zeigen, wenn das Fenster sichtbar ist
        SwingUtilities.invokeLater(this::einfuehrungBeimStart);
    }

    /** Zeigt beim Start die kurze Einführung, außer der Benutzer hat "Nicht mehr anzeigen" gewählt. */
    private void einfuehrungBeimStart() {
        if (einstellungen.einfuehrungAnzeigen()) {
            EinfuehrungDialog.zeige(this, einstellungen);
        }
    }

    // ------------------------------------------------------------------
    // ER-Editor (Forward Engineering: erst Diagramm, dann Tabellen)
    // ------------------------------------------------------------------

    /** Verbindet das ER-Diagramm mit dem Editor. Der Editor meldet jede Änderung hierher zurück. */
    private void erEditorEinrichten() {
        erSteuerung = new ErEditorSteuerung(this, erPanel, speicher, schemaUndo, new ErEditorSteuerung.Rueckruf() {
            @Override
            public Database datenbank() {
                return aktuell;
            }

            @Override
            public void vorAenderung() {
                datenPanel.bearbeitungBeenden(); // offene Zelle im Daten-Reiter zuerst abschließen
            }

            @Override
            public void nachAenderung(Table geaendert) {
                undo.tabelleVergessen(geaendert); // nach Schema-Änderungen passt das alte Undo nicht mehr
                if (geaendert == datenPanel.getTabelle()) {
                    datenPanel.neuLaden();
                }
                baumAktualisieren(); // Tabellenliste links und ER-Diagramm neu anzeigen
            }

            @Override
            public void tabelleEntfernt(Table t) {
                undo.tabelleVergessen(t);
                if (t == datenPanel.getTabelle()) {
                    datenPanel.setTabelle(null);
                }
                baumAktualisieren();
            }

            @Override
            public void status(String text) {
                setStatus(text);
            }

            @Override
            public void schemaRueckgaengig() {
                MainFrame.this.schemaRueckgaengig();
            }
        });
    }

    /**
     * Eine Aktion, die den Aufbau ändert (Menü Tabelle). Vorher wird ein Schnappschuss gemacht,
     * damit man sie mit "Aufbau rückgängig" zurücknehmen kann.
     *
     * @param sichern true = bei Erfolg zusätzlich eine Sicherung auf der Festplatte (Löschen)
     */
    private Action schemaAktion(String text, int taste, int zusatz, String beschreibung, boolean sichern,
            Runnable aufgabe) {
        return aktion(text, taste, zusatz, () -> {
            SchemaUndo.Schnappschuss s = aktuell == null ? null : schemaUndo.vorher(aktuell.getName());
            aufgabe.run();
            if (s != null && aktuell != null && aktuell.getName().equals(s.getDatenbank())
                    && schemaUndo.nachher(s, beschreibung, sichern) && erSteuerung != null) {
                erSteuerung.hinweisAktualisieren();
            }
        });
    }

    // ------------------------------------------------------------------
    // Menüs und Werkzeugleiste
    // ------------------------------------------------------------------

    private Action aktion(String text, int taste, int zusatz, Runnable aufgabe) {
        AbstractAction a = new AbstractAction(text) {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent e) {
                try {
                    aufgabe.run();
                } catch (RuntimeException ex) {
                    fehler("Es ist ein unerwarteter Fehler passiert:\n" + ex);
                }
            }
        };
        if (taste != 0) {
            a.putValue(Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke(taste, zusatz));
        }
        return a;
    }

    private void baueMenueUndWerkzeugleiste(JMenuBar leiste, JToolBar werkzeuge) {
        int strg = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();

        Action neueDb = aktion("Neue Datenbank...", KeyEvent.VK_N, strg, this::neueDatenbank);
        Action oeffneDb = aktion("Datenbank öffnen...", KeyEvent.VK_O, strg, this::datenbankOeffnenDialog);
        Action loescheDb = aktion("Datenbank löschen...", 0, 0, this::datenbankLoeschen);
        // Änderungen am Aufbau: mit Schnappschuss, damit "Aufbau rückgängig" sie zurücknehmen kann
        Action neueTab = schemaAktion("Neue Tabelle...", KeyEvent.VK_T, strg, "Neue Tabelle (Menü)", false, this::neueTabelle);
        Action umbenennenTab = schemaAktion("Tabelle umbenennen...", KeyEvent.VK_F2, 0, "Tabelle umbenennen (Menü)", false,
                this::tabelleUmbenennen);
        Action loescheTab = schemaAktion("Tabelle löschen...", 0, 0, "Tabelle löschen (Menü)", true, this::tabelleLoeschen);
        Action neueSpalte = schemaAktion("Spalte hinzufügen...", 0, 0, "Spalte hinzufügen (Menü)", false,
                this::spalteHinzufuegen);
        Action spalteUmb = schemaAktion("Spalte umbenennen...", 0, 0, "Spalte umbenennen (Menü)", false,
                this::spalteUmbenennen);
        Action spalteLoe = schemaAktion("Spalte löschen...", 0, 0, "Spalte löschen (Menü)", true, this::spalteLoeschen);
        Action neueZeile = aktion("Zeile hinzufügen...", KeyEvent.VK_R, strg, () -> datenPanel.zeileHinzufuegen());
        Action loescheZeilen = aktion("Ausgewählte Zeilen löschen", KeyEvent.VK_D, strg, () -> datenPanel.zeilenLoeschen());
        Action importTab = aktion("CSV in diese Tabelle importieren...", KeyEvent.VK_I, strg, this::csvInTabelleImportieren);
        Action importNeu = schemaAktion("CSV als neue Tabelle importieren...", 0, 0, "CSV als neue Tabelle", false,
                this::csvAlsNeueTabelleImportieren);
        Action exportCsv = aktion("Tabelle als CSV exportieren...", KeyEvent.VK_E, strg, this::csvExportieren);
        Action exportSql = aktion("Datenbank als SQL exportieren...", 0, 0, this::sqlExportieren);
        // Strg+Z hängt vom Reiter ab: "Daten" = Datenänderung, "ER-Diagramm" = Änderung am Aufbau
        Action rueckgaengig = aktion("Rückgängig", KeyEvent.VK_Z, strg, this::rueckgaengigNachKontext);
        rueckgaengig.putValue(Action.SHORT_DESCRIPTION, "Letzte Änderung zurücknehmen (Strg+Z). Im Reiter Daten: "
                + "Daten, im Reiter ER-Diagramm: Aufbau.");
        Action schemaZurueck = aktion("Aufbau rückgängig (Tabellen, Spalten, Beziehungen)", 0, 0, this::schemaRueckgaengig);
        Action beispielDb = aktion("Beispieldatenbank anlegen...", 0, 0, this::beispielDatenbankAnlegen);
        beispielDb.putValue(Action.SHORT_DESCRIPTION, "Legt eine fertige Übungs-Datenbank an (kurs, person, termin, "
                + "buchung mit je 10 Zeilen). Vorhandene Datenbanken bleiben unverändert.");
        Action einfuehrung = aktion("Einführung anzeigen", 0, 0, () -> EinfuehrungDialog.zeige(this, einstellungen));
        Action erHilfe = aktion("Hilfe zum ER-Editor", KeyEvent.VK_F1, 0, () -> hinweis(ErEditorSteuerung.hilfeText()));
        datenPanel.setRueckgaengigAktion(rueckgaengig); // Strg+Z soll auch in der Tabelle funktionieren
        Action ende = aktion("Beenden", KeyEvent.VK_Q, strg, this::beenden);
        Action ueber = aktion("Über My Datenbank", 0, 0, this::ueberAnzeigen);
        Action fkSetzen = schemaAktion("Fremdschlüssel festlegen...", 0, 0, "Fremdschlüssel festlegen (Menü)", false,
                this::fremdschluesselFestlegen);
        Action fkEntfernen = schemaAktion("Fremdschlüssel entfernen...", 0, 0, "Fremdschlüssel entfernen (Menü)", false,
                this::fremdschluesselEntfernen);
        Action uniqueSetzen = schemaAktion("Eindeutig (UNIQUE) festlegen...", 0, 0, "UNIQUE festlegen (Menü)", false,
                this::eindeutigFestlegen);
        Action defaultSetzen = schemaAktion("Standardwert (DEFAULT) festlegen...", 0, 0, "DEFAULT festlegen (Menü)", false,
                this::standardwertFestlegen);
        fkSetzen.putValue(Action.SHORT_DESCRIPTION, Hilfetexte.FK);
        uniqueSetzen.putValue(Action.SHORT_DESCRIPTION, Hilfetexte.UNIQUE);
        defaultSetzen.putValue(Action.SHORT_DESCRIPTION, Hilfetexte.DEFAULT);
        Action joinAnzeigen = aktion("JOIN anzeigen...", 0, 0, this::joinAnzeigen);
        Action erZeigen = aktion("ER-Diagramm anzeigen", 0, 0, this::erAnzeigen);
        Action erPng = aktion("ER-Diagramm als PNG speichern...", 0, 0, this::erAlsPngSpeichern);

        JMenu datei = new JMenu("Datei");
        datei.add(new JMenuItem(importTab));
        datei.add(new JMenuItem(importNeu));
        datei.add(new JMenuItem(exportCsv));
        datei.add(new JMenuItem(exportSql));
        datei.add(new JMenuItem(erPng));
        datei.addSeparator();
        datei.add(new JMenuItem(ende));

        JMenu bearbeiten = new JMenu("Bearbeiten");
        bearbeiten.add(new JMenuItem(rueckgaengig));
        bearbeiten.add(new JMenuItem(schemaZurueck));

        JMenu datenbank = new JMenu("Datenbank");
        datenbank.add(new JMenuItem(neueDb));
        datenbank.add(new JMenuItem(oeffneDb));
        datenbank.add(new JMenuItem(loescheDb));
        datenbank.addSeparator();
        datenbank.add(new JMenuItem(beispielDb));
        datenbank.addSeparator();
        datenbank.add(new JMenuItem(erZeigen));

        JMenu tabelle = new JMenu("Tabelle");
        tabelle.add(new JMenuItem(neueTab));
        tabelle.add(new JMenuItem(umbenennenTab));
        tabelle.add(new JMenuItem(loescheTab));
        tabelle.addSeparator();
        tabelle.add(new JMenuItem(neueSpalte));
        tabelle.add(new JMenuItem(spalteUmb));
        tabelle.add(new JMenuItem(spalteLoe));
        tabelle.addSeparator();
        tabelle.add(new JMenuItem(fkSetzen));
        tabelle.add(new JMenuItem(fkEntfernen));
        tabelle.add(new JMenuItem(uniqueSetzen));
        tabelle.add(new JMenuItem(defaultSetzen));
        tabelle.addSeparator();
        tabelle.add(new JMenuItem(neueZeile));
        tabelle.add(new JMenuItem(loescheZeilen));

        JMenu abfrage = new JMenu("Abfrage");
        abfrage.add(new JMenuItem(joinAnzeigen));

        JMenu hilfe = new JMenu("Hilfe");
        hilfe.add(new JMenuItem(einfuehrung));
        hilfe.add(new JMenuItem(erHilfe));
        hilfe.addSeparator();
        hilfe.add(new JMenuItem(ueber));

        leiste.add(datei);
        leiste.add(bearbeiten);
        leiste.add(datenbank);
        leiste.add(tabelle);
        leiste.add(abfrage);
        leiste.add(hilfe);

        werkzeuge.setFloatable(false);
        werkzeuge.add(new JButton(neueDb));
        werkzeuge.add(new JButton(neueTab));
        werkzeuge.addSeparator();
        werkzeuge.add(new JButton(neueZeile));
        werkzeuge.add(new JButton(loescheZeilen));
        werkzeuge.add(new JButton(rueckgaengig));
        werkzeuge.addSeparator();
        werkzeuge.add(new JButton(importTab));
        werkzeuge.add(new JButton(exportCsv));
        werkzeuge.addSeparator();
        werkzeuge.add(new JButton(erZeigen));
    }

    // ------------------------------------------------------------------
    // Kleine Hilfsmethoden für Dialoge
    // ------------------------------------------------------------------

    private void setStatus(String text) {
        status.setText(" " + text);
    }

    private void fehler(String meldung) {
        JOptionPane.showMessageDialog(this, meldung, "Fehler", JOptionPane.ERROR_MESSAGE);
    }

    private void hinweis(String meldung) {
        JOptionPane.showMessageDialog(this, meldung, "Hinweis", JOptionPane.INFORMATION_MESSAGE);
    }

    private boolean jaNein(String frage, String titel) {
        int antwort = JOptionPane.showConfirmDialog(this, frage, titel,
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        return antwort == JOptionPane.YES_OPTION;
    }

    /** Fragt nach einem Text. Gibt null zurück, wenn der Benutzer abbricht. */
    private String frage(String text, String titel, String vorgabe) {
        Object o = JOptionPane.showInputDialog(this, text, titel, JOptionPane.QUESTION_MESSAGE, null, null, vorgabe);
        return o == null ? null : o.toString().trim();
    }

    private static String[] typNamen() {
        ColumnType[] alle = ColumnType.values();
        String[] namen = new String[alle.length];
        for (int i = 0; i < alle.length; i++) {
            namen[i] = alle[i].name();
        }
        return namen;
    }

    /** Prüft, ob eine Datenbank geöffnet ist. */
    private boolean brauchtDatenbank() {
        if (aktuell == null) {
            hinweis("Bitte zuerst eine Datenbank anlegen oder öffnen (Menü Datenbank).");
            return false;
        }
        return true;
    }

    /** Gibt die angezeigte Tabelle zurück oder null (mit Hinweis). */
    private Table brauchtTabelle() {
        Table t = datenPanel.getTabelle();
        if (aktuell == null || t == null) {
            hinweis("Bitte zuerst links eine Tabelle auswählen.");
            return null;
        }
        return t;
    }

    private void aktuelleTabelleSpeichern() {
        Table t = datenPanel.getTabelle();
        if (t != null) {
            tabelleSpeichern(t);
        }
    }

    private boolean tabelleSpeichern(Table t) {
        if (aktuell == null) {
            return false;
        }
        try {
            speicher.tabelleSpeichern(aktuell.getName(), t);
            setStatus("Gespeichert: " + aktuell.getName() + "." + t.getName());
            erAktualisieren();
            return true;
        } catch (IOException e) {
            fehler("Das Speichern hat nicht geklappt:\n" + e.getMessage());
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Baum links
    // ------------------------------------------------------------------

    private void baumAktualisieren() {
        baumWirdAktualisiert = true;
        try {
            wurzel.removeAllChildren();
            try {
                for (String name : speicher.datenbankNamen()) {
                    DefaultMutableTreeNode dbKnoten = new DefaultMutableTreeNode(name);
                    if (aktuell != null && aktuell.getName().equals(name)) {
                        for (Table t : aktuell.getTabellen()) {
                            dbKnoten.add(new DefaultMutableTreeNode(t.getName()));
                        }
                    }
                    wurzel.add(dbKnoten);
                }
            } catch (IOException e) {
                fehler("Die Liste der Datenbanken konnte nicht gelesen werden:\n" + e.getMessage());
            }
            baumModell.reload();
            for (int i = 0; i < baum.getRowCount(); i++) {
                baum.expandRow(i);
            }
            // Passenden Eintrag markieren
            Table angezeigt = datenPanel.getTabelle();
            for (int i = 0; i < wurzel.getChildCount(); i++) {
                DefaultMutableTreeNode dbKnoten = (DefaultMutableTreeNode) wurzel.getChildAt(i);
                if (aktuell != null && aktuell.getName().equals(String.valueOf(dbKnoten.getUserObject()))) {
                    TreePath pfad = new TreePath(dbKnoten.getPath());
                    if (angezeigt != null) {
                        for (int j = 0; j < dbKnoten.getChildCount(); j++) {
                            DefaultMutableTreeNode tabKnoten = (DefaultMutableTreeNode) dbKnoten.getChildAt(j);
                            if (angezeigt.getName().equals(String.valueOf(tabKnoten.getUserObject()))) {
                                pfad = new TreePath(tabKnoten.getPath());
                            }
                        }
                    }
                    baum.setSelectionPath(pfad);
                }
            }
        } finally {
            baumWirdAktualisiert = false;
        }
        setTitle(aktuell == null ? "My Datenbank" : "My Datenbank - " + aktuell.getName());
        erAktualisieren();
    }

    private void baumAuswahl() {
        if (baumWirdAktualisiert) {
            return;
        }
        TreePath pfad = baum.getSelectionPath();
        if (pfad == null) {
            return;
        }
        DefaultMutableTreeNode knoten = (DefaultMutableTreeNode) pfad.getLastPathComponent();
        String name = String.valueOf(knoten.getUserObject());
        if (pfad.getPathCount() == 2) {
            // Eine Datenbank wurde angeklickt: öffnen
            if (aktuell == null || !aktuell.getName().equals(name)) {
                SwingUtilities.invokeLater(() -> datenbankOeffnen(name));
            }
        } else if (pfad.getPathCount() == 3 && aktuell != null) {
            Table t = aktuell.findeTabelle(name);
            if (t != null && t != datenPanel.getTabelle()) {
                reiter.setSelectedIndex(0);
                datenPanel.setTabelle(t);
                setStatus("Tabelle " + t.getName() + " - " + t.anzahlZeilen() + " Zeilen");
            }
        }
    }

    // ------------------------------------------------------------------
    // Datenbanken
    // ------------------------------------------------------------------

    private void datenbankOeffnen(String name) {
        datenPanel.bearbeitungBeenden();
        try {
            Database db = speicher.laden(name);
            aktuell = db;
            erGeladenFuer = null;
            undo.leeren(); // Rückgängig gilt nur innerhalb einer geöffneten Datenbank
            schemaUndo.leeren();
        } catch (IOException e) {
            fehler("Die Datenbank konnte nicht geöffnet werden:\n" + e.getMessage());
            return;
        }
        datenPanel.setTabelle(null);
        baumAktualisieren();
        setStatus("Datenbank '" + name + "' geöffnet (" + aktuell.getTabellen().size() + " Tabellen)");
        // Nach dem Laden alle Daten prüfen und Probleme anzeigen (nicht still ignorieren)
        List<String> probleme = new ArrayList<>(speicher.getLadeHinweise());
        probleme.addAll(DatenPruefung.pruefe(aktuell));
        if (!probleme.isEmpty()) {
            zeigeLadeProbleme(name, probleme);
            setStatus("Datenbank '" + name + "' geöffnet - " + probleme.size() + " Problem(e) in den Daten gefunden.");
        }
    }

    /** Zeigt die gefundenen Probleme in einem Fenster mit Rollbalken an. */
    private void zeigeLadeProbleme(String name, List<String> probleme) {
        final int maxAnzeige = 200; // sehr lange Listen werden gekürzt
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < probleme.size() && i < maxAnzeige; i++) {
            sb.append("• ").append(probleme.get(i)).append("\n");
        }
        if (probleme.size() > maxAnzeige) {
            sb.append("… und ").append(probleme.size() - maxAnzeige).append(" weitere.\n");
        }
        JTextArea text = new JTextArea(sb.toString(), 15, 70);
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setCaretPosition(0);
        JPanel panel = new JPanel(new BorderLayout(4, 8));
        panel.add(new JLabel("<html>Beim Öffnen der Datenbank '" + name + "' wurden <b>" + probleme.size()
                + " Problem(e)</b> gefunden.<br>Es wurde nichts gelöscht oder geändert. Bitte korrigiere die Werte "
                + "in den Tabellen (oder in den CSV-Dateien).</html>"), BorderLayout.NORTH);
        panel.add(new JScrollPane(text), BorderLayout.CENTER);
        JOptionPane.showMessageDialog(this, panel, "Probleme in den Daten", JOptionPane.WARNING_MESSAGE);
    }

    private String waehleDatenbank(String text) {
        List<String> namen;
        try {
            namen = speicher.datenbankNamen();
        } catch (IOException e) {
            fehler("Die Liste der Datenbanken konnte nicht gelesen werden:\n" + e.getMessage());
            return null;
        }
        if (namen.isEmpty()) {
            hinweis("Es gibt noch keine Datenbank. Lege zuerst eine an (Datenbank > Neue Datenbank).");
            return null;
        }
        String[] feld = namen.toArray(new String[0]);
        Object o = JOptionPane.showInputDialog(this, text, "Datenbank wählen", JOptionPane.QUESTION_MESSAGE,
                null, feld, aktuell != null ? aktuell.getName() : feld[0]);
        return o == null ? null : o.toString();
    }

    private void neueDatenbank() {
        String name = frage("Name der neuen Datenbank:", "Neue Datenbank", "");
        if (name == null) {
            return;
        }
        String f = Table.pruefeName(name, "Datenbankname");
        if (f != null) {
            fehler(f);
            return;
        }
        try {
            speicher.datenbankAnlegen(name);
        } catch (IOException e) {
            fehler(e.getMessage());
            return;
        }
        datenbankOeffnen(name);
    }

    private void datenbankOeffnenDialog() {
        String name = waehleDatenbank("Welche Datenbank möchtest du öffnen?");
        if (name != null) {
            datenbankOeffnen(name);
        }
    }

    private void datenbankLoeschen() {
        String name = waehleDatenbank("Welche Datenbank möchtest du löschen?");
        if (name == null) {
            return;
        }
        if (!jaNein("Datenbank '" + name + "' mit ALLEN Tabellen wirklich löschen?\nDas kann man nicht rückgängig machen.",
                "Datenbank löschen")) {
            return;
        }
        datenPanel.bearbeitungBeenden();
        try {
            speicher.datenbankLoeschen(name);
        } catch (IOException e) {
            fehler("Das Löschen hat nicht geklappt:\n" + e.getMessage());
            return;
        }
        if (aktuell != null && aktuell.getName().equals(name)) {
            aktuell = null;
            erGeladenFuer = null;
            undo.leeren();
            schemaUndo.leeren();
            datenPanel.setTabelle(null);
        }
        baumAktualisieren();
        setStatus("Datenbank '" + name + "' wurde gelöscht.");
    }

    // ------------------------------------------------------------------
    // Tabellen
    // ------------------------------------------------------------------

    private void zeigeTabelle(Table t) {
        reiter.setSelectedIndex(0);
        datenPanel.setTabelle(t);
        baumAktualisieren();
        setStatus("Tabelle " + t.getName() + " - " + t.anzahlZeilen() + " Zeilen");
    }

    private void neueTabelle() {
        if (!brauchtDatenbank()) {
            return;
        }
        List<String> vorhanden = new ArrayList<>();
        for (Table t : aktuell.getTabellen()) {
            vorhanden.add(t.getName());
        }
        Table neu = TableDialog.zeige(this, vorhanden);
        if (neu == null) {
            return;
        }
        String f = aktuell.tabelleHinzufuegen(neu);
        if (f != null) {
            fehler(f);
            return;
        }
        tabelleSpeichern(neu);
        zeigeTabelle(neu);
    }

    private void tabelleUmbenennen() {
        Table t = brauchtTabelle();
        if (t == null) {
            return;
        }
        String neu = frage("Neuer Name der Tabelle:", "Tabelle umbenennen", t.getName());
        if (neu == null || neu.equals(t.getName())) {
            return;
        }
        String f = Table.pruefeName(neu, "Tabellenname");
        if (f != null) {
            fehler(f);
            return;
        }
        Table vorhanden = aktuell.findeTabelle(neu);
        if (vorhanden != null && vorhanden != t) {
            fehler("Eine Tabelle '" + neu + "' gibt es schon.");
            return;
        }
        if (!aktuell.relationenZu(t.getName(), null).isEmpty()) {
            fehler("Die Tabelle '" + t.getName() + "' wird von einem Fremdschlüssel benutzt ("
                    + aktuell.relationenZu(t.getName(), null).get(0) + ").\n"
                    + "Entferne zuerst den Fremdschlüssel (Menü Tabelle > Fremdschlüssel entfernen...), "
                    + "dann kannst du sie umbenennen.");
            return;
        }
        datenPanel.bearbeitungBeenden();
        String alt = t.getName();
        try {
            // Sicher umbenennen: erst unter dem neuen Namen speichern, dann die alten Dateien löschen.
            // Storage nimmt auch die Position im ER-Diagramm mit.
            speicher.tabelleUmbenennen(aktuell.getName(), t, neu);
        } catch (IOException e) {
            fehler("Das Umbenennen hat nicht geklappt:\n" + e.getMessage());
            zeigeTabelle(t); // Anzeige mit dem Namen, den die Tabelle jetzt hat
            return;
        } finally {
            erGeladenFuer = null; // ER-Layout beim nächsten Anzeigen neu aus der Datei laden
        }
        setStatus("Tabelle '" + alt + "' heißt jetzt '" + neu + "'.");
        zeigeTabelle(t);
    }

    private void tabelleLoeschen() {
        Table t = brauchtTabelle();
        if (t == null) {
            return;
        }
        if (!jaNein("Tabelle '" + t.getName() + "' mit allen Daten wirklich löschen?\n(Vorher wird eine Sicherung angelegt. "
                + "Mit Bearbeiten > Aufbau rückgängig kannst du das zurücknehmen.)",
                "Tabelle löschen")) {
            return;
        }
        for (Relation r : aktuell.relationenZu(t.getName(), null)) {
            if (!r.getVonTabelle().equalsIgnoreCase(t.getName())) {
                fehler("Die Tabelle '" + t.getName() + "' kann nicht gelöscht werden: Die Tabelle '"
                        + r.getVonTabelle() + "' hat einen Fremdschlüssel darauf (" + r + ").\n"
                        + "Entferne zuerst diesen Fremdschlüssel (in der Tabelle '" + r.getVonTabelle()
                        + "': Menü Tabelle > Fremdschlüssel entfernen...).");
                return;
            }
        }
        datenPanel.bearbeitungBeenden();
        try {
            speicher.tabelleLoeschen(aktuell.getName(), t.getName());
        } catch (IOException e) {
            fehler("Das Löschen hat nicht geklappt:\n" + e.getMessage());
            return;
        }
        aktuell.tabelleEntfernen(t);
        datenPanel.setTabelle(null);
        baumAktualisieren();
        setStatus("Tabelle '" + t.getName() + "' wurde gelöscht.");
    }

    // ------------------------------------------------------------------
    // Spalten
    // ------------------------------------------------------------------

    /** Lässt den Benutzer eine Spalte wählen. Gibt die Nummer zurück oder -1. */
    private int waehleSpalte(Table t, String text) {
        String[] namen = new String[t.getSpalten().size()];
        for (int i = 0; i < namen.length; i++) {
            namen[i] = t.getSpalten().get(i).getName();
        }
        Object o = JOptionPane.showInputDialog(this, text, "Spalte wählen", JOptionPane.QUESTION_MESSAGE,
                null, namen, namen[0]);
        if (o == null) {
            return -1;
        }
        return t.spaltenIndex(o.toString());
    }

    private void spalteHinzufuegen() {
        Table t = brauchtTabelle();
        if (t == null) {
            return;
        }
        JTextField nameFeld = new JTextField(15);
        JComboBox<String> typBox = new JComboBox<>(typNamen());
        JTextField laengeFeld = new JTextField("50", 5);
        JTextField defaultFeld = new JTextField(15);
        JCheckBox pflicht = new JCheckBox("Pflichtfeld (NOT NULL)");
        JCheckBox pk = new JCheckBox("Primärschlüssel");
        JCheckBox auto = new JCheckBox("AUTO_INCREMENT");
        JCheckBox unique = new JCheckBox("Eindeutig (UNIQUE)");
        pflicht.setToolTipText(Hilfetexte.tooltip(Hilfetexte.NOT_NULL));
        pk.setToolTipText(Hilfetexte.tooltip(Hilfetexte.PK));
        auto.setToolTipText(Hilfetexte.tooltip(Hilfetexte.AUTO_INCREMENT));
        unique.setToolTipText(Hilfetexte.tooltip(Hilfetexte.UNIQUE));
        defaultFeld.setToolTipText(Hilfetexte.tooltip(Hilfetexte.DEFAULT));
        typBox.setToolTipText(Hilfetexte.alleTypen());
        laengeFeld.setToolTipText(Hilfetexte.tooltip(Hilfetexte.LAENGE));
        JPanel panel = new JPanel(new GridLayout(0, 2, 8, 6));
        panel.add(new JLabel("Name der Spalte:"));
        panel.add(nameFeld);
        panel.add(new JLabel("Typ:"));
        panel.add(typBox);
        panel.add(new JLabel("Länge / DECIMAL(p,s):"));
        panel.add(laengeFeld);
        panel.add(new JLabel("Standardwert (DEFAULT):"));
        panel.add(defaultFeld);
        panel.add(new JLabel("Eigenschaften:"));
        panel.add(pflicht);
        panel.add(new JLabel(""));
        panel.add(pk);
        panel.add(new JLabel(""));
        panel.add(auto);
        panel.add(new JLabel(""));
        panel.add(unique);
        int antwort = JOptionPane.showConfirmDialog(this, panel, "Neue Spalte",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (antwort != JOptionPane.OK_OPTION) {
            return;
        }
        ColumnType typ = ColumnType.vonName(String.valueOf(typBox.getSelectedItem()));
        datenPanel.bearbeitungBeenden();
        Column c = new Column(nameFeld.getText().trim(), typ, 0, pk.isSelected(),
                pflicht.isSelected(), auto.isSelected());
        c.setEindeutig(unique.isSelected());
        String f = c.setzeLaengeOderDecimal(laengeFeld.getText());
        if (f != null) {
            fehler(f);
            return;
        }
        c.setStandardwert(defaultFeld.getText());
        f = t.spalteHinzufuegen(c);
        if (f != null) {
            fehler(f);
            return;
        }
        tabelleSpeichern(t);
        datenPanel.neuLaden();
        setStatus("Spalte '" + c.getName() + "' wurde hinzugefügt.");
    }

    /** Menü Tabelle > Eindeutig (UNIQUE) festlegen... */
    private void eindeutigFestlegen() {
        Table t = brauchtTabelle();
        if (t == null) {
            return;
        }
        int nr = waehleSpalte(t, "Welche Spalte soll eindeutig (UNIQUE) sein oder nicht mehr eindeutig sein?");
        if (nr < 0) {
            return;
        }
        Column c = t.getSpalten().get(nr);
        if (c.isPrimaerSchluessel()) {
            hinweis("Die Spalte '" + c.getName() + "' ist Primärschlüssel und deshalb immer eindeutig.");
            return;
        }
        boolean neu = !c.isEindeutig();
        String frage = neu
                ? "Spalte '" + c.getName() + "' als UNIQUE festlegen?\nJeder nicht leere Wert darf dann nur einmal vorkommen (leere Werte dürfen mehrfach vorkommen)."
                : "UNIQUE bei der Spalte '" + c.getName() + "' wieder entfernen?";
        if (!jaNein(frage, "Eindeutig (UNIQUE) festlegen")) {
            return;
        }
        datenPanel.bearbeitungBeenden();
        String f = t.eindeutigSetzen(nr, neu);
        if (f != null) {
            fehler(f);
            return;
        }
        tabelleSpeichern(t);
        datenPanel.neuLaden();
        setStatus(neu
                ? "Spalte '" + c.getName() + "' ist jetzt eindeutig (UNIQUE)."
                : "UNIQUE bei Spalte '" + c.getName() + "' wurde entfernt.");
    }

    /** Menü Tabelle > Standardwert (DEFAULT) festlegen... */
    private void standardwertFestlegen() {
        Table t = brauchtTabelle();
        if (t == null) {
            return;
        }
        int nr = waehleSpalte(t, "Für welche Spalte möchtest du einen Standardwert (DEFAULT) festlegen oder entfernen?");
        if (nr < 0) {
            return;
        }
        Column c = t.getSpalten().get(nr);
        String aktuellWert = c.getStandardwert();
        String neu = frage(
                "Standardwert (DEFAULT) für die Spalte '" + c.getName() + "' (" + c.typAnzeige() + ").\n"
                        + "Der Wert wird bei einer neuen Zeile eingesetzt, wenn das Feld leer bleibt.\n"
                        + "Leer lassen entfernt den Standardwert. Vorhandene Zeilen werden nicht geändert.",
                "Standardwert (DEFAULT) festlegen",
                aktuellWert);
        if (neu == null) {
            return;
        }
        datenPanel.bearbeitungBeenden();
        String f = t.standardwertSetzen(nr, neu);
        if (f != null) {
            fehler(f);
            return;
        }
        tabelleSpeichern(t);
        datenPanel.neuLaden();
        setStatus(t.getSpalten().get(nr).hatStandardwert()
                ? "Standardwert für '" + c.getName() + "' ist jetzt: " + t.getSpalten().get(nr).getStandardwert()
                : "Standardwert bei Spalte '" + c.getName() + "' wurde entfernt.");
    }

    /** Menü Abfrage > JOIN anzeigen... */
    private void joinAnzeigen() {
        if (!brauchtDatenbank()) {
            return;
        }
        JoinDialog.zeige(this, aktuell, datenPanel.getTabelle());
    }

    private void spalteUmbenennen() {
        Table t = brauchtTabelle();
        if (t == null) {
            return;
        }
        int nr = waehleSpalte(t, "Welche Spalte möchtest du umbenennen?");
        if (nr < 0) {
            return;
        }
        String neu = frage("Neuer Name der Spalte:", "Spalte umbenennen", t.getSpalten().get(nr).getName());
        if (neu == null) {
            return;
        }
        datenPanel.bearbeitungBeenden();
        String f = t.spalteUmbenennen(nr, neu);
        if (f != null) {
            fehler(f);
            return;
        }
        tabelleSpeichern(t);
        datenPanel.neuLaden();
    }

    private void spalteLoeschen() {
        Table t = brauchtTabelle();
        if (t == null) {
            return;
        }
        int nr = waehleSpalte(t, "Welche Spalte möchtest du löschen?");
        if (nr < 0) {
            return;
        }
        String name = t.getSpalten().get(nr).getName();
        if (!jaNein("Spalte '" + name + "' mit allen Werten wirklich löschen?\n(Vorher wird eine Sicherung angelegt. "
                + "Mit Bearbeiten > Aufbau rückgängig kannst du das zurücknehmen.)",
                "Spalte löschen")) {
            return;
        }
        datenPanel.bearbeitungBeenden();
        String f = t.spalteLoeschen(nr);
        if (f != null) {
            fehler(f);
            return;
        }
        tabelleSpeichern(t);
        datenPanel.neuLaden();
        setStatus("Spalte '" + name + "' wurde gelöscht.");
    }

    // ------------------------------------------------------------------
    // CSV Import und Export
    // ------------------------------------------------------------------

    private File waehleDatei(boolean speichern, String vorschlag) {
        JFileChooser fc = new JFileChooser(System.getProperty("user.home"));
        fc.setFileFilter(new FileNameExtensionFilter("CSV-Dateien (*.csv)", "csv"));
        if (vorschlag != null) {
            fc.setSelectedFile(new File(vorschlag));
        }
        int ergebnis = speichern ? fc.showSaveDialog(this) : fc.showOpenDialog(this);
        if (ergebnis != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        File datei = fc.getSelectedFile();
        if (speichern && !datei.getName().toLowerCase().endsWith(".csv")) {
            datei = new File(datei.getAbsolutePath() + ".csv");
        }
        return datei;
    }

    private void csvInTabelleImportieren() {
        Table t = brauchtTabelle();
        if (t == null) {
            return;
        }
        File datei = waehleDatei(false, null);
        if (datei == null) {
            return;
        }
        datenPanel.bearbeitungBeenden();
        try {
            String text = CsvUtil.liesText(datei.toPath());
            char trenner = CsvUtil.erkenneTrennzeichen(text);
            List<String[]> saetze = CsvUtil.parse(text, trenner);
            List<String[]> vorher = UndoSpeicher.kopiereZeilen(t); // für Rückgängig
            CsvImporter.Ergebnis erg = CsvImporter.importiereInTabelle(t, saetze);
            if (erg.importiert > 0) {
                undo.merken(t, vorher, "CSV-Import in " + t.getName());
                tabelleSpeichern(t);
            }
            datenPanel.neuLaden();
            zeigeImportErgebnis(erg, trenner);
        } catch (IOException e) {
            fehler("Die Datei konnte nicht gelesen werden:\n" + e.getMessage());
        }
    }

    private void csvAlsNeueTabelleImportieren() {
        if (!brauchtDatenbank()) {
            return;
        }
        File datei = waehleDatei(false, null);
        if (datei == null) {
            return;
        }
        String vorschlag = datei.getName();
        if (vorschlag.toLowerCase().endsWith(".csv")) {
            vorschlag = vorschlag.substring(0, vorschlag.length() - 4);
        }
        vorschlag = vorschlag.replaceAll("[^A-Za-z0-9_]", "_");
        if (vorschlag.isEmpty() || Character.isDigit(vorschlag.charAt(0))) {
            vorschlag = "t_" + vorschlag;
        }
        String name = frage("Name der neuen Tabelle:", "CSV als neue Tabelle", vorschlag);
        if (name == null) {
            return;
        }
        String f = Table.pruefeName(name, "Tabellenname");
        if (f != null) {
            fehler(f);
            return;
        }
        if (aktuell.findeTabelle(name) != null) {
            fehler("Eine Tabelle '" + name + "' gibt es schon.");
            return;
        }
        datenPanel.bearbeitungBeenden();
        try {
            String text = CsvUtil.liesText(datei.toPath());
            char trenner = CsvUtil.erkenneTrennzeichen(text);
            List<String[]> saetze = CsvUtil.parse(text, trenner);
            CsvImporter.Ergebnis erg = new CsvImporter.Ergebnis();
            Table neu = CsvImporter.neueTabelleAusCsv(name, saetze, erg);
            if (neu == null) {
                hinweis(erg.hinweis);
                return;
            }
            String f2 = aktuell.tabelleHinzufuegen(neu);
            if (f2 != null) {
                fehler(f2);
                return;
            }
            // Fremdschlüssel aus der Kopfzeile setzen (zum Beispiel person[FK:person.person_id])
            CsvImporter.wendeFremdschluesselAn(aktuell, neu, erg);
            tabelleSpeichern(neu);
            zeigeTabelle(neu);
            zeigeImportErgebnis(erg, trenner);
        } catch (IOException e) {
            fehler("Die Datei konnte nicht gelesen werden:\n" + e.getMessage());
        }
    }

    private void zeigeImportErgebnis(CsvImporter.Ergebnis erg, char trenner) {
        StringBuilder sb = new StringBuilder();
        sb.append("Trennzeichen in der Datei: ").append(trenner == ';' ? "Semikolon (;)" : "Komma (,)").append("\n");
        sb.append("Importierte Zeilen: ").append(erg.importiert).append("\n");
        sb.append("Nicht importierte Zeilen: ").append(erg.fehlgeschlagen).append("\n");
        if (!erg.hinweis.isEmpty()) {
            sb.append("\n").append(erg.hinweis).append("\n");
        }
        if (!erg.fehler.isEmpty()) {
            sb.append("\nProbleme (die ersten ").append(erg.fehler.size()).append("):\n");
            for (String s : erg.fehler) {
                sb.append(" - ").append(s).append("\n");
            }
        }
        int art = (erg.fehlgeschlagen > 0 || erg.importiert == 0)
                ? JOptionPane.WARNING_MESSAGE : JOptionPane.INFORMATION_MESSAGE;
        JOptionPane.showMessageDialog(this, sb.toString(), "CSV-Import", art);
        setStatus("CSV-Import: " + erg.importiert + " Zeilen importiert.");
    }

    private void csvExportieren() {
        Table t = brauchtTabelle();
        if (t == null) {
            return;
        }
        File datei = waehleDatei(true, t.getName() + ".csv");
        if (datei == null) {
            return;
        }
        if (datei.exists() && !jaNein("Die Datei gibt es schon:\n" + datei + "\nÜberschreiben?", "Datei überschreiben")) {
            return;
        }
        datenPanel.bearbeitungBeenden();
        List<String[]> saetze = new ArrayList<>();
        String[] kopf = new String[t.getSpalten().size()];
        for (int i = 0; i < kopf.length; i++) {
            kopf[i] = CsvImporter.kopfMitMarkern(t.getSpalten().get(i));
        }
        saetze.add(kopf);
        saetze.addAll(t.getZeilen());
        try {
            CsvUtil.schreibe(datei.toPath(), saetze, ';');
            hinweis(t.anzahlZeilen() + " Zeile(n) wurden exportiert nach:\n" + datei
                    + "\n(Semikolon-getrennt, UTF-8, mit Kopfzeile; Primär- und Fremdschlüssel stehen als [PK] und [FK:...] in der Kopfzeile)");
            setStatus("Exportiert: " + datei);
        } catch (IOException e) {
            fehler("Der Export hat nicht geklappt:\n" + e.getMessage());
        }
    }

    /** Menü Datei > Datenbank als SQL exportieren... (CREATE TABLE und INSERT für MySQL) */
    private void sqlExportieren() {
        if (!brauchtDatenbank()) {
            return;
        }
        datenPanel.bearbeitungBeenden();
        JFileChooser fc = new JFileChooser(System.getProperty("user.home"));
        fc.setFileFilter(new FileNameExtensionFilter("SQL-Dateien (*.sql)", "sql"));
        fc.setSelectedFile(new File(aktuell.getName() + ".sql"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File datei = fc.getSelectedFile();
        if (!datei.getName().toLowerCase().endsWith(".sql")) {
            datei = new File(datei.getAbsolutePath() + ".sql");
        }
        if (datei.exists() && !jaNein("Die Datei gibt es schon:\n" + datei + "\nÜberschreiben?", "Datei überschreiben")) {
            return;
        }
        try {
            SqlExporter.schreibe(aktuell, datei.toPath());
            hinweis("Die Datenbank wurde als SQL-Skript gespeichert:\n" + datei
                    + "\n\nDu kannst die Datei zum Beispiel in MySQL Workbench öffnen und ausführen.");
            setStatus("SQL-Export gespeichert: " + datei);
        } catch (IOException e) {
            fehler("Der SQL-Export hat nicht geklappt:\n" + e.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // Rückgängig (Undo)
    // ------------------------------------------------------------------

    /**
     * Menü Bearbeiten > Rückgängig (Strg+Z). Der Reiter entscheidet:
     * im Reiter "ER-Diagramm" die letzte Änderung am Aufbau, sonst die letzte Datenänderung.
     */
    private void rueckgaengigNachKontext() {
        if (reiter.getSelectedIndex() == 1) {
            schemaRueckgaengig();
            return;
        }
        if (!undo.kannRueckgaengig() && schemaUndo.kannRueckgaengig()) {
            setStatus("Im Reiter \"Daten\" gibt es nichts zum Rückgängigmachen. Änderungen am Aufbau nimmst du im "
                    + "Reiter \"ER-Diagramm\" mit Strg+Z zurück (oder Bearbeiten > Aufbau rückgängig).");
            return;
        }
        rueckgaengig();
    }

    /**
     * Bearbeiten > Aufbau rückgängig (oder Strg+Z im ER-Diagramm): Die Datenbank bekommt wieder den
     * Stand vor der letzten Änderung an Tabellen, Spalten oder Beziehungen (Schnappschuss).
     */
    private void schemaRueckgaengig() {
        if (aktuell == null || !schemaUndo.kannRueckgaengig()) {
            setStatus("Am Aufbau (Tabellen, Spalten, Beziehungen) gibt es nichts zum Rückgängigmachen.");
            return;
        }
        datenPanel.bearbeitungBeenden();
        String was = schemaUndo.naechsteBeschreibung();
        if (schemaUndo.seitherGeaendert() && !jaNein("Rückgängig: \"" + was + "\"\n\n"
                + "Seit dieser Änderung wurden auch Daten geändert. Die Datenbank bekommt wieder den Stand\n"
                + "von vor \"" + was + "\". Die späteren Datenänderungen gehen dabei verloren.\n\n"
                + "Trotzdem rückgängig machen?", "Aufbau rückgängig")) {
            return;
        }
        String name = aktuell.getName();
        String angezeigt = datenPanel.getTabelle() == null ? null : datenPanel.getTabelle().getName();
        boolean geklappt = true;
        try {
            schemaUndo.rueckgaengig();
        } catch (IOException e) {
            geklappt = false;
            fehler("Rückgängig hat nicht geklappt:\n" + e.getMessage() + "\nDie Datenbank wird neu geladen.");
        }
        // Neu laden: Tabellen, Spalten und Daten kommen frisch von der Festplatte
        try {
            aktuell = speicher.laden(name);
        } catch (IOException e) {
            aktuell = null;
            fehler("Die Datenbank konnte nicht neu geladen werden:\n" + e.getMessage());
        }
        erGeladenFuer = null; // Layout neu laden (Positionen gehören zum Schnappschuss)
        undo.leeren();        // die alten Daten-Schritte zeigen auf Tabellen, die es so nicht mehr gibt
        datenPanel.setTabelle(aktuell == null || angezeigt == null ? null : aktuell.findeTabelle(angezeigt));
        baumAktualisieren();
        if (geklappt) {
            setStatus("Rückgängig (Aufbau): " + was + " – noch " + schemaUndo.anzahl() + " Schritt(e) möglich.");
        }
    }

    /** Menü Datenbank > Beispieldatenbank anlegen...: kurs, person, termin, buchung mit je 10 Zeilen. */
    private void beispielDatenbankAnlegen() {
        datenPanel.bearbeitungBeenden();
        String name;
        try {
            name = BeispielDaten.kursBeispielAnlegen(speicher); // nimmt einen freien Namen, überschreibt nichts
        } catch (IOException e) {
            fehler("Die Beispieldatenbank konnte nicht angelegt werden:\n" + e.getMessage());
            return;
        }
        datenbankOeffnen(name);
        reiter.setSelectedIndex(1); // gleich das ER-Diagramm zeigen
        hinweis("Die Beispieldatenbank '" + name + "' wurde angelegt.\n\n"
                + "Sie hat vier Tabellen mit je 10 erfundenen Zeilen:\n"
                + " - kurs und person (Eltern-Tabellen)\n"
                + " - termin (zeigt mit kurs_id auf kurs)\n"
                + " - buchung (PK aus person_id + termin_id, zeigt auf person und termin)\n\n"
                + "Probier alles aus. Deine anderen Datenbanken bleiben unverändert.");
        setStatus("Beispieldatenbank '" + name + "' angelegt und geöffnet.");
    }

    /** Menü Bearbeiten > Rückgängig im Reiter "Daten": macht die letzte Datenänderung rückgängig. */
    private void rueckgaengig() {
        if (aktuell == null || !undo.kannRueckgaengig()) {
            setStatus("Es gibt nichts zum Rückgängigmachen.");
            return;
        }
        datenPanel.bearbeitungBeenden();
        Table t;
        try {
            t = undo.rueckgaengig(aktuell);
        } catch (IllegalStateException e) {
            fehler(e.getMessage());
            return;
        }
        if (t == null) {
            return;
        }
        tabelleSpeichern(t); // den alten Stand wieder auf die Festplatte schreiben
        if (t == datenPanel.getTabelle()) {
            datenPanel.datenNeuAnzeigen();
        } else {
            zeigeTabelle(t);
        }
        setStatus("Rückgängig: " + undo.getLetzteBeschreibung() + " (noch " + undo.anzahl() + " Schritt(e) möglich)");
    }

    // ------------------------------------------------------------------
    // Fremdschlüssel und ER-Diagramm
    // ------------------------------------------------------------------

    /** Füllt die Auswahl der Zielspalten: nur der (einzige) Primärschlüssel der gewählten Zieltabelle. */
    private void fuelleZielSpalten(JComboBox<String> tabellenBox, JComboBox<String> spaltenBox) {
        spaltenBox.removeAllItems();
        Table ziel = aktuell == null ? null : aktuell.findeTabelle(String.valueOf(tabellenBox.getSelectedItem()));
        if (ziel == null) {
            return;
        }
        int anzahlPk = 0;
        for (Column c : ziel.getSpalten()) {
            if (c.isPrimaerSchluessel()) {
                anzahlPk++;
            }
        }
        if (anzahlPk != 1) {
            return;
        }
        for (Column c : ziel.getSpalten()) {
            if (c.isPrimaerSchluessel()) {
                spaltenBox.addItem(c.getName());
            }
        }
    }

    /** Menü Tabelle > Fremdschlüssel festlegen... */
    private void fremdschluesselFestlegen() {
        Table t = brauchtTabelle();
        if (t == null) {
            return;
        }
        String[] spaltenNamen = new String[t.getSpalten().size()];
        for (int i = 0; i < spaltenNamen.length; i++) {
            spaltenNamen[i] = t.getSpalten().get(i).getName();
        }
        String[] tabellenNamen = new String[aktuell.getTabellen().size()];
        for (int i = 0; i < tabellenNamen.length; i++) {
            tabellenNamen[i] = aktuell.getTabellen().get(i).getName();
        }
        JComboBox<String> spalteBox = new JComboBox<>(spaltenNamen);
        JComboBox<String> zielTabelleBox = new JComboBox<>(tabellenNamen);
        JComboBox<String> zielSpalteBox = new JComboBox<>();
        JComboBox<String> kardinalitaetBox = new JComboBox<>(new String[] { "1:n", "1:1" });
        zielTabelleBox.addActionListener(e -> fuelleZielSpalten(zielTabelleBox, zielSpalteBox));
        fuelleZielSpalten(zielTabelleBox, zielSpalteBox);

        JPanel panel = new JPanel(new GridLayout(0, 2, 8, 6));
        panel.add(new JLabel("Tabelle (hier):"));
        panel.add(new JLabel(t.getName()));
        panel.add(new JLabel("Spalte mit dem Fremdschlüssel:"));
        panel.add(spalteBox);
        panel.add(new JLabel("zeigt auf Tabelle:"));
        panel.add(zielTabelleBox);
        panel.add(new JLabel("zeigt auf Spalte (Primärschlüssel):"));
        panel.add(zielSpalteBox);
        panel.add(new JLabel("Kardinalität:"));
        panel.add(kardinalitaetBox);
        panel.add(new JLabel("1:n = viele Zeilen hier, eine dort"));
        panel.add(new JLabel("1:1 = jede Zeile dort höchstens einmal hier"));
        int antwort = JOptionPane.showConfirmDialog(this, panel, "Fremdschlüssel festlegen",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (antwort != JOptionPane.OK_OPTION) {
            return;
        }
        Object zielSpalte = zielSpalteBox.getSelectedItem();
        Table ziel = aktuell.findeTabelle(String.valueOf(zielTabelleBox.getSelectedItem()));
        if (ziel == null || zielSpalte == null) {
            fehler("Die gewählte Zieltabelle hat keinen (einzelnen) Primärschlüssel.\n"
                    + "Ein Fremdschlüssel kann nur auf einen Primärschlüssel zeigen.");
            return;
        }
        Column spalte = t.getSpalten().get(spalteBox.getSelectedIndex());
        Kardinalitaet k = Kardinalitaet.vonText(String.valueOf(kardinalitaetBox.getSelectedItem()));
        datenPanel.bearbeitungBeenden();
        String f = aktuell.fremdschluesselSetzen(t, spalte, ziel.getName(), zielSpalte.toString(), k);
        if (f != null) {
            fehler(f);
            return;
        }
        tabelleSpeichern(t);
        datenPanel.neuLaden();
        setStatus("Fremdschlüssel " + t.getName() + "." + spalte.getName() + " -> " + ziel.getName() + "."
                + zielSpalte + " (" + k.getText() + ") wurde gesetzt.");
    }

    /** Menü Tabelle > Fremdschlüssel entfernen... */
    private void fremdschluesselEntfernen() {
        Table t = brauchtTabelle();
        if (t == null) {
            return;
        }
        List<String> eintraege = new ArrayList<>();
        List<Column> spalten = new ArrayList<>();
        for (Column c : t.getSpalten()) {
            if (c.hatFremdschluessel()) {
                eintraege.add(c.getName() + " -> " + c.getFkTabelle() + "." + c.getFkSpalte()
                        + " (" + c.getFkKardinalitaet().getText() + ")");
                spalten.add(c);
            }
        }
        if (eintraege.isEmpty()) {
            hinweis("Die Tabelle '" + t.getName() + "' hat keinen Fremdschlüssel.");
            return;
        }
        Object wahl = JOptionPane.showInputDialog(this, "Welchen Fremdschlüssel möchtest du entfernen?",
                "Fremdschlüssel entfernen", JOptionPane.QUESTION_MESSAGE, null,
                eintraege.toArray(new String[0]), eintraege.get(0));
        if (wahl == null) {
            return;
        }
        int nr = eintraege.indexOf(wahl.toString());
        if (nr < 0) {
            return;
        }
        datenPanel.bearbeitungBeenden();
        spalten.get(nr).entferneFremdschluessel();
        tabelleSpeichern(t);
        datenPanel.neuLaden();
        setStatus("Fremdschlüssel wurde entfernt. Die Daten bleiben unverändert.");
    }

    /** Menü Datenbank > ER-Diagramm anzeigen */
    private void erAnzeigen() {
        if (!brauchtDatenbank()) {
            return;
        }
        reiter.setSelectedIndex(1);
        erAktualisieren();
        setStatus("ER-Editor: Knöpfe oben benutzen (Neue Tabelle, Spalten, Beziehung ...). "
                + "Die Zeile unter dem Diagramm sagt, was du gerade tun kannst.");
    }

    /** Gibt dem ER-Diagramm die aktuelle Datenbank (und beim ersten Mal das gespeicherte Layout). */
    private void erAktualisieren() {
        if (aktuell == null) {
            erPanel.setDatenbank(null, null);
            erGeladenFuer = null;
            if (erSteuerung != null) {
                erSteuerung.hinweisAktualisieren();
            }
            return;
        }
        Map<String, Point> layout = null;
        if (!aktuell.getName().equals(erGeladenFuer)) {
            try {
                layout = speicher.ladeLayout(aktuell.getName());
            } catch (IOException e) {
                layout = new HashMap<>();
            }
            erGeladenFuer = aktuell.getName();
        }
        erPanel.setDatenbank(aktuell, layout);
        if (erSteuerung != null) {
            erSteuerung.hinweisAktualisieren();
        }
    }

    /** Wird vom ER-Diagramm aufgerufen, wenn ein Kasten verschoben wurde. */
    private void erLayoutSpeichern() {
        if (aktuell == null) {
            return;
        }
        try {
            speicher.speichereLayout(aktuell.getName(), erPanel.getPositionen());
            setStatus("ER-Layout gespeichert.");
        } catch (IOException e) {
            fehler("Das Layout konnte nicht gespeichert werden:\n" + e.getMessage());
        }
    }

    /** Menü Datei > ER-Diagramm als PNG speichern... */
    private void erAlsPngSpeichern() {
        if (!brauchtDatenbank()) {
            return;
        }
        if (aktuell.getTabellen().isEmpty()) {
            hinweis("Die Datenbank hat noch keine Tabellen. Es gibt nichts zu zeichnen.");
            return;
        }
        erAktualisieren();
        JFileChooser fc = new JFileChooser(System.getProperty("user.home"));
        fc.setFileFilter(new FileNameExtensionFilter("PNG-Bilder (*.png)", "png"));
        fc.setSelectedFile(new File(aktuell.getName() + "-ER.png"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File datei = fc.getSelectedFile();
        if (!datei.getName().toLowerCase().endsWith(".png")) {
            datei = new File(datei.getAbsolutePath() + ".png");
        }
        if (datei.exists() && !jaNein("Die Datei gibt es schon:\n" + datei + "\nÜberschreiben?", "Datei überschreiben")) {
            return;
        }
        try {
            BufferedImage bild = erPanel.erzeugeBild();
            if (!ImageIO.write(bild, "png", datei)) {
                fehler("Das Bild konnte nicht als PNG geschrieben werden.");
                return;
            }
            hinweis("Das ER-Diagramm wurde gespeichert:\n" + datei);
            setStatus("ER-Diagramm gespeichert: " + datei);
        } catch (IOException e) {
            fehler("Das Speichern des Bildes hat nicht geklappt:\n" + e.getMessage());
        }
    }

    private void ueberAnzeigen() {
        hinweis("My Datenbank\n\n"
                + "Ein kleines Datenbank-Programm ohne SQL-Befehle: alles mit Maus und Tastatur.\n"
                + "Die Daten liegen automatisch gespeichert in:\n" + speicher.getWurzel() + "\n\n"
                + "Tipps:\n"
                + " - Doppelklick auf eine Zelle: Wert ändern\n"
                + " - Klick auf eine Spaltenüberschrift oder \"Sortieren nach\": sortieren (ORDER BY)\n"
                + " - \"Bedingung hinzufügen\": Spalte, Vergleich und Wert wählen, dann \"Filter anwenden\" (WHERE).\n"
                + "   Mehrere Bedingungen gelten gleichzeitig (UND). \"Filter zurücksetzen\" zeigt wieder alle Zeilen.\n"
                + " - \"Spalten wählen...\": nur bestimmte Spalten anzeigen (SELECT)\n"
                + " - Unter dem Filter steht der gleichwertige SQL-Befehl zum Lernen\n"
                + " - Bearbeiten > Rückgängig (Strg+Z): im Reiter Daten die letzte Datenänderung,\n"
                + "   im Reiter ER-Diagramm die letzte Änderung am Aufbau zurücknehmen\n"
                + " - Datenbank > Beispieldatenbank anlegen...: fertige Übungs-Datenbank zum Ausprobieren\n"
                + " - Hilfe > Einführung anzeigen: die kurze Einführung vom ersten Start\n"
                + " - Datei > Datenbank als SQL exportieren...: CREATE TABLE und INSERT für MySQL\n"
                + " - Tabelle > Fremdschlüssel festlegen... verbindet zwei Tabellen\n"
                + " - Datenbank > ER-Diagramm anzeigen: Kästen mit der Maus verschieben\n\n"
                + ErEditorSteuerung.hilfeText());
    }

    private void beenden() {
        datenPanel.bearbeitungBeenden();
        dispose();
        System.exit(0);
    }
}