package mydatenbank;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import mydatenbank.ui.MainFrame;

/**
 * Startklasse von "My Datenbank".
 * In Eclipse: Rechtsklick auf diese Datei > Run As > Java Application.
 */
public class Main {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception e) {
                // Wenn das Windows-Aussehen nicht klappt, bleibt das Standard-Aussehen.
            }
            new MainFrame().setVisible(true);
        });
    }
}