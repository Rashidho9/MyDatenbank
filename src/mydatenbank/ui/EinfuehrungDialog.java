package mydatenbank.ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Window;
import java.io.IOException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

import mydatenbank.storage.Einstellungen;

/**
 * Die kurze Einführung beim ersten Start: einige Seiten mit "Zurück" und "Weiter".
 * Mit dem Haken "Nicht mehr anzeigen" erscheint sie beim nächsten Start nicht mehr.
 * Über Hilfe > Einführung anzeigen kann man sie jederzeit wieder öffnen.
 * Die Texte stehen in Hilfetexte.EINFUEHRUNG.
 */
public class EinfuehrungDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private final Einstellungen einstellungen;
    private final JLabel titel = new JLabel();
    private final JLabel text = new JLabel();
    private final JLabel seitenAnzeige = new JLabel();
    private final JButton zurueck = new JButton("< Zurück");
    private final JButton weiter = new JButton("Weiter >");
    private final JCheckBox nichtMehr = new JCheckBox("Nicht mehr anzeigen");
    private int seite = 0;

    public EinfuehrungDialog(Window eltern, Einstellungen einstellungen) {
        super(eltern, "Einführung in MyDatenbank", ModalityType.APPLICATION_MODAL);
        this.einstellungen = einstellungen;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        titel.setFont(titel.getFont().deriveFont(Font.BOLD, titel.getFont().getSize2D() + 5f));
        text.setVerticalAlignment(SwingConstants.TOP);
        text.setFont(text.getFont().deriveFont(text.getFont().getSize2D() + 1f));
        nichtMehr.setSelected(!einstellungen.einfuehrungAnzeigen());
        nichtMehr.setToolTipText("Haken setzen: Die Einführung erscheint beim Start nicht mehr "
                + "(sie bleibt unter Hilfe > Einführung anzeigen erreichbar).");

        JPanel mitte = new JPanel(new BorderLayout(0, 12));
        mitte.setBorder(BorderFactory.createEmptyBorder(16, 20, 8, 20));
        mitte.add(titel, BorderLayout.NORTH);
        mitte.add(text, BorderLayout.CENTER);

        JButton schliessen = new JButton("Schließen");
        zurueck.addActionListener(e -> zeigeSeite(seite - 1));
        weiter.addActionListener(e -> {
            if (seite < Hilfetexte.EINFUEHRUNG.length - 1) {
                zeigeSeite(seite + 1);
            } else {
                dispose(); // letzte Seite: "Fertig"
            }
        });
        schliessen.addActionListener(e -> dispose());

        JPanel knoepfe = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        knoepfe.add(seitenAnzeige);
        knoepfe.add(zurueck);
        knoepfe.add(weiter);
        knoepfe.add(schliessen);
        JPanel unten = new JPanel(new BorderLayout());
        unten.setBorder(BorderFactory.createEmptyBorder(0, 14, 8, 8));
        unten.add(nichtMehr, BorderLayout.WEST);
        unten.add(knoepfe, BorderLayout.EAST);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(mitte, BorderLayout.CENTER);
        getContentPane().add(unten, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(weiter);

        zeigeSeite(0);
        setSize(620, 420);
        setLocationRelativeTo(eltern);
    }

    private void zeigeSeite(int nr) {
        seite = Math.max(0, Math.min(nr, Hilfetexte.EINFUEHRUNG.length - 1));
        titel.setText(Hilfetexte.EINFUEHRUNG[seite][0]);
        text.setText("<html><div style='width:520px'>" + Hilfetexte.EINFUEHRUNG[seite][1] + "</div></html>");
        seitenAnzeige.setText("Seite " + (seite + 1) + " von " + Hilfetexte.EINFUEHRUNG.length + "   ");
        zurueck.setEnabled(seite > 0);
        weiter.setText(seite == Hilfetexte.EINFUEHRUNG.length - 1 ? "Fertig" : "Weiter >");
    }

    /** Speichert beim Schließen, ob die Einführung beim nächsten Start wieder kommen soll. */
    @Override
    public void dispose() {
        try {
            if (einstellungen.einfuehrungAnzeigen() == nichtMehr.isSelected()) {
                einstellungen.setEinfuehrungAnzeigen(!nichtMehr.isSelected());
            }
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Die Einstellung konnte nicht gespeichert werden:\n" + e.getMessage(),
                    "Hinweis", JOptionPane.WARNING_MESSAGE);
        }
        super.dispose();
    }

    /** Zeigt die Einführung (wartet, bis sie geschlossen wird). */
    public static void zeige(Window eltern, Einstellungen einstellungen) {
        new EinfuehrungDialog(eltern, einstellungen).setVisible(true);
    }
}