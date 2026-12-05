package mydatenbank.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;

import mydatenbank.model.Column;
import mydatenbank.model.Database;
import mydatenbank.model.Relation;
import mydatenbank.model.Table;

/**
 * Die ER-Ansicht: Jede Tabelle ist ein Kasten (Kopf mit Name, darunter die Spalten
 * mit Markierung PK / FK und Typ). Die Kästen kann man mit der Maus verschieben.
 * Zwischen den Kästen zeichnet das Programm Linien für die Fremdschlüssel,
 * mit den Zeichen "1" und "n" an den Enden (Krähenfuß bei "n").
 * Eine n:m-Beziehung über eine Zwischentabelle wird zusätzlich gestrichelt angedeutet.
 *
 * Für den ER-Editor (siehe ErEditorSteuerung) kann ein Kasten ausgewählt sein (orange Rahmen),
 * und beim Ziehen einer Beziehung wird eine gestrichelte Hilfslinie gezeichnet.
 */
public class ErPanel extends JPanel {

    private static final long serialVersionUID = 1L;

    private static final int KOPF_HOEHE = 26;
    private static final int ZEILEN_HOEHE = 20;
    private static final Color LINIEN_FARBE = new Color(60, 60, 60);

    private Database datenbank = null;
    private final Map<String, Point> positionen = new HashMap<>();
    private final Map<String, Rectangle> boxen = new LinkedHashMap<>();
    private final List<String> zeichenReihenfolge = new ArrayList<>();
    private final Runnable beiLayoutAenderung;

    // Zustand beim Ziehen mit der Maus
    private String gezogen = null;
    private int versatzX = 0;
    private int versatzY = 0;
    private boolean bewegt = false;

    // Zustand für den ER-Editor
    private String ausgewaehlt = null; // Name der ausgewählten Tabelle oder null
    private Point linieVon = null;     // Hilfslinie beim Ziehen einer Beziehung (Start)
    private Point linieBis = null;     // Hilfslinie (Ende = Mausposition)
    private Runnable beiAuswahl = null; // wird nach jeder Änderung der Auswahl aufgerufen (Hinweiszeile)

    /**
     * @param beiLayoutAenderung wird aufgerufen, nachdem ein Kasten verschoben wurde (zum Speichern)
     */
    public ErPanel(Runnable beiLayoutAenderung) {
        this.beiLayoutAenderung = beiLayoutAenderung;
        setBackground(Color.WHITE);
        setFocusable(true); // nötig, damit Entf, F2 und Strg+Z hier ankommen
        ToolTipManager.sharedInstance().registerComponent(this); // Erklärung beim Darüberfahren (getToolTipText)

        MouseAdapter maus = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                gezogen = null;
                // Verschieben nur mit der linken Maustaste ohne Shift (Shift+Ziehen = Beziehung)
                if (!SwingUtilities.isLeftMouseButton(e) || e.isShiftDown() || linieVon != null) {
                    return;
                }
                for (int i = zeichenReihenfolge.size() - 1; i >= 0; i--) {
                    String name = zeichenReihenfolge.get(i);
                    Rectangle b = boxen.get(name);
                    if (b != null && b.contains(e.getPoint())) {
                        gezogen = name;
                        versatzX = e.getX() - b.x;
                        versatzY = e.getY() - b.y;
                        bewegt = false;
                        // Den angeklickten Kasten nach vorne holen
                        zeichenReihenfolge.remove(i);
                        zeichenReihenfolge.add(name);
                        repaint();
                        break;
                    }
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (gezogen == null) {
                    return;
                }
                positionen.put(gezogen, new Point(Math.max(0, e.getX() - versatzX), Math.max(0, e.getY() - versatzY)));
                bewegt = true;
                repaint();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (gezogen != null && bewegt) {
                    aktualisiereGroesse();
                    repaint();
                    ErPanel.this.beiLayoutAenderung.run();
                }
                gezogen = null;
            }
        };
        addMouseListener(maus);
        addMouseMotionListener(maus);
    }

    // ------------------------------------------------------------------
    // Für den ER-Editor: Auswahl, Hilfslinie, Positionen
    // ------------------------------------------------------------------

    /** Gibt den Namen der Tabelle unter dem Punkt zurück (der oberste Kasten) oder null. */
    public String tabelleBei(Point p) {
        for (int i = zeichenReihenfolge.size() - 1; i >= 0; i--) {
            String name = zeichenReihenfolge.get(i);
            Rectangle b = boxen.get(name);
            if (b != null && b.contains(p)) {
                return name;
            }
        }
        return null;
    }

    public String getAusgewaehlt() {
        return ausgewaehlt;
    }

    /** Wählt eine Tabelle aus (oder null = keine). Die ausgewählte bekommt einen orangen Rahmen. */
    public void setAusgewaehlt(String name) {
        ausgewaehlt = name;
        repaint();
        if (beiAuswahl != null) {
            beiAuswahl.run();
        }
    }

    /** Wird nach jeder Änderung der Auswahl aufgerufen (zum Beispiel für die Hinweiszeile). */
    public void setBeiAuswahl(Runnable aufgabe) {
        beiAuswahl = aufgabe;
    }

    /** Hat die angezeigte Datenbank Tabellen? */
    public boolean hatTabellen() {
        return datenbank != null && !datenbank.getTabellen().isEmpty();
    }

    /**
     * Sucht einen freien Platz für einen neuen Kasten (Raster mit 4 Spalten),
     * damit er keinen vorhandenen Kasten verdeckt.
     */
    public Point freiePosition() {
        for (int reihe = 0; reihe < 50; reihe++) {
            for (int spalte = 0; spalte < 4; spalte++) {
                Rectangle platz = new Rectangle(40 + spalte * 280, 40 + reihe * 220, 240, 180);
                boolean frei = true;
                for (Rectangle b : boxen.values()) {
                    if (b.intersects(platz)) {
                        frei = false;
                        break;
                    }
                }
                if (frei) {
                    return platz.getLocation();
                }
            }
        }
        return new Point(40, 40);
    }

    /**
     * Tooltip (Erklärung beim Darüberfahren mit der Maus): über einer Spalte steht,
     * was PK, FK, UQ, NOT NULL und der Typ bedeuten; über dem Kopf, was man mit der Tabelle tun kann.
     */
    @Override
    public String getToolTipText(MouseEvent e) {
        String name = tabelleBei(e.getPoint());
        if (name == null || datenbank == null) {
            return null;
        }
        Table t = datenbank.findeTabelle(name);
        Rectangle b = boxen.get(name);
        if (t == null || b == null) {
            return null;
        }
        int y = e.getY() - b.y - KOPF_HOEHE;
        if (y < 0) {
            return Hilfetexte.tooltip("Tabelle '" + t.getName() + "' (" + t.getSpalten().size() + " Spalten, "
                    + t.anzahlZeilen() + " Zeilen).", "Doppelklick = Spalten bearbeiten, Rechtsklick = Menü, "
                    + "Ziehen = verschieben.");
        }
        int nr = y / ZEILEN_HOEHE;
        if (nr >= 0 && nr < t.getSpalten().size()) {
            return Hilfetexte.spaltenTooltip(t.getSpalten().get(nr));
        }
        return null;
    }

    /** Mitte des Kastens einer Tabelle (Start der Hilfslinie) oder null. */
    public Point mitteVon(String name) {
        Rectangle b = boxen.get(name);
        return b == null ? null : new Point(b.x + b.width / 2, b.y + b.height / 2);
    }

    /** Zeigt eine gestrichelte Hilfslinie (beide null = Linie weg). */
    public void setHilfslinie(Point von, Point bis) {
        linieVon = von;
        linieBis = bis;
        repaint();
    }

    /** Setzt die Position eines Kastens (zum Beispiel für eine neue Tabelle an der Mausposition). */
    public void setPosition(String name, Point p) {
        positionen.put(name, new Point(Math.max(0, p.x), Math.max(0, p.y)));
    }

    /** Überträgt die Position auf den neuen Namen (nach dem Umbenennen). */
    public void positionUmbenennen(String alt, String neu) {
        Point p = positionen.remove(alt);
        if (p != null) {
            positionen.put(neu, p);
        }
        int i = zeichenReihenfolge.indexOf(alt);
        if (i >= 0) {
            zeichenReihenfolge.set(i, neu);
        }
        if (alt.equals(ausgewaehlt)) {
            ausgewaehlt = neu;
        }
    }

    // ------------------------------------------------------------------
    // Daten setzen
    // ------------------------------------------------------------------

    /**
     * Zeigt eine Datenbank an.
     *
     * @param layout gespeicherte Positionen (Tabellenname -> Punkt). Bei null bleiben die
     *               bisherigen Positionen. Tabellen ohne Position werden in einem Raster angeordnet.
     */
    public void setDatenbank(Database db, Map<String, Point> layout) {
        datenbank = db;
        if (layout != null) {
            positionen.clear();
            positionen.putAll(layout);
        }
        if (db == null) {
            boxen.clear();
            zeichenReihenfolge.clear();
            aktualisiereGroesse();
            repaint();
            return;
        }
        rasterAnordnung();
        List<String> namen = new ArrayList<>();
        for (Table t : db.getTabellen()) {
            namen.add(t.getName());
        }
        zeichenReihenfolge.retainAll(namen);
        if (ausgewaehlt != null && !namen.contains(ausgewaehlt)) {
            ausgewaehlt = null; // die ausgewählte Tabelle gibt es nicht mehr
        }
        for (String n : namen) {
            if (!zeichenReihenfolge.contains(n)) {
                zeichenReihenfolge.add(n);
            }
        }
        aktualisiereGroesse();
        repaint();
    }

    /** Die aktuellen Positionen aller Tabellen der Datenbank (zum Speichern). */
    public Map<String, Point> getPositionen() {
        Map<String, Point> kopie = new HashMap<>();
        if (datenbank != null) {
            for (Table t : datenbank.getTabellen()) {
                Point p = positionen.get(t.getName());
                if (p != null) {
                    kopie.put(t.getName(), new Point(p));
                }
            }
        }
        return kopie;
    }

    /** Ordnet Tabellen, die noch keine Position haben, in einem Raster an. */
    private void rasterAnordnung() {
        List<Table> tabellen = datenbank.getTabellen();
        int anzahl = tabellen.size();
        int spaltenAnzahl = (int) Math.ceil(Math.sqrt(anzahl));
        if (spaltenAnzahl < 1) {
            spaltenAnzahl = 1;
        }
        int maxSpalten = 1;
        for (Table t : tabellen) {
            maxSpalten = Math.max(maxSpalten, t.getSpalten().size());
        }
        int zellenHoehe = 80 + maxSpalten * ZEILEN_HOEHE;
        for (int i = 0; i < anzahl; i++) {
            String name = tabellen.get(i).getName();
            if (!positionen.containsKey(name)) {
                positionen.put(name, new Point(30 + (i % spaltenAnzahl) * 300, 30 + (i / spaltenAnzahl) * zellenHoehe));
            }
        }
    }

    /** Stellt die Größe der Zeichenfläche ein, damit der Rollbalken passt. */
    private void aktualisiereGroesse() {
        int maxX = 600;
        int maxY = 400;
        if (datenbank != null) {
            for (Table t : datenbank.getTabellen()) {
                Rectangle b = boxen.get(t.getName());
                if (b != null) {
                    maxX = Math.max(maxX, b.x + b.width + 60);
                    maxY = Math.max(maxY, b.y + b.height + 60);
                } else {
                    Point p = positionen.get(t.getName());
                    if (p != null) {
                        maxX = Math.max(maxX, p.x + 320);
                        maxY = Math.max(maxY, p.y + 60 + KOPF_HOEHE + t.getSpalten().size() * ZEILEN_HOEHE);
                    }
                }
            }
        }
        setPreferredSize(new Dimension(maxX, maxY));
        revalidate();
    }

    // ------------------------------------------------------------------
    // Zeichnen
    // ------------------------------------------------------------------

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            hinweiseSetzen(g2);
            g2.setFont(getFont());
            berechneBoxen(g2);
            if (datenbank != null && datenbank.getTabellen().isEmpty()) {
                g2.setColor(Color.GRAY);
                g2.drawString("Diese Datenbank hat noch keine Tabellen.", 30, 40);
                g2.drawString("Klicke oben auf \"Neue Tabelle\" (oder Rechtsklick auf die freie Fläche), um die erste anzulegen.", 30, 60);
            }
            zeichneAlles(g2);
            zeichneEditorHilfen(g2); // Auswahl und Hilfslinie (nicht im PNG-Export)
        } finally {
            g2.dispose();
        }
    }

    private void hinweiseSetzen(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    private static String typText(Column c) {
        return c.typAnzeige();
    }

    private static String markierung(Column c) {
        StringBuilder sb = new StringBuilder();
        if (c.isPrimaerSchluessel()) {
            sb.append("PK");
        } else if (c.isEindeutig()) {
            sb.append("UQ");
        }
        if (c.hatFremdschluessel()) {
            if (sb.length() > 0) {
                sb.append(",");
            }
            sb.append("FK");
        }
        return sb.toString();
    }

    /** Berechnet Größe und Lage aller Kästen (hängt von der Schriftgröße ab). */
    private void berechneBoxen(Graphics2D g) {
        boxen.clear();
        if (datenbank == null) {
            return;
        }
        Font normal = getFont();
        Font fett = normal.deriveFont(Font.BOLD);
        FontMetrics fm = g.getFontMetrics(normal);
        FontMetrics fmFett = g.getFontMetrics(fett);
        int markerBreite = fmFett.stringWidth("PK,FK") + 10;
        for (Table t : datenbank.getTabellen()) {
            int nameBreite = 0;
            int typBreite = 0;
            for (Column c : t.getSpalten()) {
                nameBreite = Math.max(nameBreite, fm.stringWidth(c.getName()));
                typBreite = Math.max(typBreite, fm.stringWidth(typText(c)));
            }
            int breite = Math.max(fmFett.stringWidth(t.getName()) + 24, 8 + markerBreite + nameBreite + 20 + typBreite + 8);
            int hoehe = KOPF_HOEHE + t.getSpalten().size() * ZEILEN_HOEHE + 6;
            Point p = positionen.get(t.getName());
            if (p == null) {
                p = new Point(30, 30);
            }
            boxen.put(t.getName(), new Rectangle(p.x, p.y, breite, hoehe));
        }
    }

    private void zeichneAlles(Graphics2D g) {
        if (datenbank == null) {
            return;
        }
        for (Relation r : datenbank.getRelationen()) {
            zeichneRelation(g, r);
        }
        for (Database.NmVerbindung nm : datenbank.getNmVerbindungen()) {
            zeichneNm(g, nm);
        }
        for (String name : zeichenReihenfolge) {
            Table t = datenbank.findeTabelle(name);
            Rectangle b = boxen.get(name);
            if (t != null && b != null) {
                zeichneKasten(g, t, b);
            }
        }
    }

    /** Zeichnet den orangen Rahmen der Auswahl und die gestrichelte Hilfslinie beim Beziehung-Ziehen. */
    private void zeichneEditorHilfen(Graphics2D g) {
        Color orange = new Color(255, 140, 0);
        if (ausgewaehlt != null) {
            Rectangle b = boxen.get(ausgewaehlt);
            if (b != null) {
                g.setColor(orange);
                g.setStroke(new BasicStroke(3f));
                g.drawRect(b.x - 2, b.y - 2, b.width + 4, b.height + 4);
            }
        }
        if (linieVon != null && linieBis != null) {
            g.setColor(orange);
            g.setStroke(new BasicStroke(2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[] { 6f, 4f }, 0f));
            g.drawLine(linieVon.x, linieVon.y, linieBis.x, linieBis.y);
        }
    }

    private void zeichneKasten(Graphics2D g, Table t, Rectangle b) {
        Font normal = getFont();
        Font fett = normal.deriveFont(Font.BOLD);
        g.setStroke(new BasicStroke(1f));
        g.setColor(new Color(252, 252, 238));
        g.fillRect(b.x, b.y, b.width, b.height);
        g.setColor(new Color(40, 80, 140));
        g.fillRect(b.x, b.y, b.width, KOPF_HOEHE);
        g.setColor(Color.DARK_GRAY);
        g.drawRect(b.x, b.y, b.width, b.height);

        g.setFont(fett);
        FontMetrics fmFett = g.getFontMetrics();
        g.setColor(Color.WHITE);
        g.drawString(t.getName(), b.x + (b.width - fmFett.stringWidth(t.getName())) / 2,
                b.y + (KOPF_HOEHE + fmFett.getAscent() - fmFett.getDescent()) / 2);

        int markerBreite = fmFett.stringWidth("PK,FK") + 10;
        int y = b.y + KOPF_HOEHE;
        for (Column c : t.getSpalten()) {
            int basis = y + (ZEILEN_HOEHE + fmFett.getAscent() - fmFett.getDescent()) / 2;
            String marker = markierung(c);
            g.setFont(fett);
            g.setColor(c.isPrimaerSchluessel() ? new Color(200, 110, 0) : new Color(0, 90, 200));
            g.drawString(marker, b.x + 8, basis);
            g.setFont(normal);
            g.setColor(Color.BLACK);
            g.drawString(c.getName(), b.x + 8 + markerBreite, basis);
            String typ = typText(c);
            g.setColor(Color.GRAY);
            g.drawString(typ, b.x + b.width - 8 - g.getFontMetrics().stringWidth(typ), basis);
            y += ZEILEN_HOEHE;
        }
    }

    private void zeichneRelation(Graphics2D g, Relation r) {
        Rectangle a = boxen.get(r.getVonTabelle());
        Rectangle z = boxen.get(r.getZuTabelle());
        if (a == null || z == null) {
            return;
        }
        g.setColor(LINIEN_FARBE);
        g.setStroke(new BasicStroke(1.6f));
        if (r.getVonTabelle().equalsIgnoreCase(r.getZuTabelle())) {
            // Beziehung einer Tabelle auf sich selbst: kleine Schleife rechts neben dem Kasten
            int x = a.x + a.width;
            int y1 = a.y + a.height / 3;
            int y2 = a.y + 2 * a.height / 3;
            g.drawLine(x, y1, x + 30, y1);
            g.drawLine(x + 30, y1, x + 30, y2);
            g.drawLine(x + 30, y2, x, y2);
            zeichneEnde(g, new Point(x, y1), 1, 0, r.getTextVonSeite());
            zeichneEnde(g, new Point(x, y2), 1, 0, r.getTextZuSeite());
            return;
        }
        Point[] p = verbindungsPunkte(a, z);
        g.drawLine(p[0].x, p[0].y, p[1].x, p[1].y);
        double dx = p[1].x - p[0].x;
        double dy = p[1].y - p[0].y;
        double laenge = Math.sqrt(dx * dx + dy * dy);
        if (laenge < 1) {
            return;
        }
        double ux = dx / laenge;
        double uy = dy / laenge;
        zeichneEnde(g, p[0], ux, uy, r.getTextVonSeite());
        zeichneEnde(g, p[1], -ux, -uy, r.getTextZuSeite());
    }

    /** Wählt die beiden Punkte am Rand der Kästen, zwischen denen die Linie läuft. */
    private Point[] verbindungsPunkte(Rectangle a, Rectangle b) {
        if (a.x + a.width < b.x) {
            return new Point[] { new Point(a.x + a.width, a.y + a.height / 2), new Point(b.x, b.y + b.height / 2) };
        }
        if (b.x + b.width < a.x) {
            return new Point[] { new Point(a.x, a.y + a.height / 2), new Point(b.x + b.width, b.y + b.height / 2) };
        }
        if (a.y + a.height < b.y) {
            return new Point[] { new Point(a.x + a.width / 2, a.y + a.height), new Point(b.x + b.width / 2, b.y) };
        }
        if (b.y + b.height < a.y) {
            return new Point[] { new Point(a.x + a.width / 2, a.y), new Point(b.x + b.width / 2, b.y + b.height) };
        }
        return new Point[] { new Point(a.x + a.width / 2, a.y + a.height / 2),
                new Point(b.x + b.width / 2, b.y + b.height / 2) };
    }

    /**
     * Zeichnet das Ende einer Linie: bei "n" einen Krähenfuß, bei "1" einen Querstrich,
     * dazu die Beschriftung.
     *
     * @param p     Punkt am Rand des Kastens
     * @param ux    Richtung der Linie vom Kasten weg (Einheitsvektor, x)
     * @param uy    Richtung der Linie vom Kasten weg (Einheitsvektor, y)
     * @param text  "1" oder "n"
     */
    private void zeichneEnde(Graphics2D g, Point p, double ux, double uy, String text) {
        double nx = -uy;
        double ny = ux;
        g.setColor(LINIEN_FARBE);
        if (text.equals("n")) {
            double bx = p.x + ux * 14;
            double by = p.y + uy * 14;
            g.drawLine((int) Math.round(bx), (int) Math.round(by),
                    (int) Math.round(p.x + nx * 7), (int) Math.round(p.y + ny * 7));
            g.drawLine((int) Math.round(bx), (int) Math.round(by), p.x, p.y);
            g.drawLine((int) Math.round(bx), (int) Math.round(by),
                    (int) Math.round(p.x - nx * 7), (int) Math.round(p.y - ny * 7));
        } else {
            double cx = p.x + ux * 10;
            double cy = p.y + uy * 10;
            g.drawLine((int) Math.round(cx + nx * 6), (int) Math.round(cy + ny * 6),
                    (int) Math.round(cx - nx * 6), (int) Math.round(cy - ny * 6));
        }
        Font fett = getFont().deriveFont(Font.BOLD);
        g.setFont(fett);
        FontMetrics fm = g.getFontMetrics();
        double tx = p.x + ux * 28 + nx * 10;
        double ty = p.y + uy * 28 + ny * 10;
        g.setColor(new Color(160, 0, 0));
        g.drawString(text, (int) Math.round(tx) - fm.stringWidth(text) / 2, (int) Math.round(ty) + fm.getAscent() / 2);
        g.setColor(LINIEN_FARBE);
    }

    /** Zeichnet die n:m-Verbindung gestrichelt zwischen den beiden äußeren Tabellen. */
    private void zeichneNm(Graphics2D g, Database.NmVerbindung nm) {
        Rectangle a = boxen.get(nm.tabelleA);
        Rectangle b = boxen.get(nm.tabelleB);
        if (a == null || b == null) {
            return;
        }
        Point[] p = verbindungsPunkte(a, b);
        Color gruen = new Color(0, 130, 60);
        g.setColor(gruen);
        g.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[] { 7f, 5f }, 0f));
        g.drawLine(p[0].x, p[0].y, p[1].x, p[1].y);
        g.setStroke(new BasicStroke(1.6f));

        String text = "n:m (über " + nm.zwischenTabelle + ")";
        g.setFont(getFont());
        FontMetrics fm = g.getFontMetrics();
        int mx = (p[0].x + p[1].x) / 2 - fm.stringWidth(text) / 2;
        int my = (p[0].y + p[1].y) / 2;
        g.setColor(Color.WHITE);
        g.fillRect(mx - 2, my - fm.getAscent(), fm.stringWidth(text) + 4, fm.getHeight());
        g.setColor(gruen);
        g.drawString(text, mx, my);
        g.setColor(LINIEN_FARBE);
    }

    // ------------------------------------------------------------------
    // Export als Bild
    // ------------------------------------------------------------------

    /** Zeichnet das ganze Diagramm in ein Bild (für den PNG-Export). */
    public BufferedImage erzeugeBild() {
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        Graphics2D pg = probe.createGraphics();
        pg.setFont(getFont());
        berechneBoxen(pg);
        pg.dispose();

        int breite = 300;
        int hoehe = 200;
        for (Rectangle b : boxen.values()) {
            breite = Math.max(breite, b.x + b.width + 60);
            hoehe = Math.max(hoehe, b.y + b.height + 60);
        }
        BufferedImage bild = new BufferedImage(breite, hoehe, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = bild.createGraphics();
        try {
            hinweiseSetzen(g);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, breite, hoehe);
            g.setFont(getFont());
            zeichneAlles(g);
        } finally {
            g.dispose();
        }
        return bild;
    }
}