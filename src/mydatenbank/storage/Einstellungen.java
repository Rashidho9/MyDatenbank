package mydatenbank.storage;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

/**
 * Kleine Einstellungen des Programms, zum Beispiel "Einführung beim Start nicht mehr anzeigen".
 * Sie stehen in der Datei einstellungen.properties im Datenordner (Schlüssel=Wert, UTF-8).
 * Die JUnit-Tests benutzen einen Temp-Ordner.
 */
public class Einstellungen {

    public static final String DATEI = "einstellungen.properties";
    private static final String EINFUEHRUNG_AUS = "einfuehrung.nicht.mehr.anzeigen";

    private final Path datei;
    private final Properties werte = new Properties();

    /** Liest die Einstellungen aus dem Ordner. Fehlt die Datei oder ist sie kaputt, gelten die Standardwerte. */
    public Einstellungen(Path ordner) {
        this.datei = ordner.resolve(DATEI);
        if (Files.exists(datei)) {
            try (Reader r = Files.newBufferedReader(datei, StandardCharsets.UTF_8)) {
                werte.load(r);
            } catch (IOException | IllegalArgumentException e) {
                werte.clear(); // kaputte Datei: mit Standardwerten weitermachen
            }
        }
    }

    /** Soll die Einführung beim Start gezeigt werden? Standard: ja. */
    public boolean einfuehrungAnzeigen() {
        return !Boolean.parseBoolean(werte.getProperty(EINFUEHRUNG_AUS, "false"));
    }

    /** Merkt sich, ob die Einführung beim Start gezeigt werden soll, und speichert sofort. */
    public void setEinfuehrungAnzeigen(boolean anzeigen) throws IOException {
        werte.setProperty(EINFUEHRUNG_AUS, Boolean.toString(!anzeigen));
        speichern();
    }

    private void speichern() throws IOException {
        Files.createDirectories(datei.getParent());
        Path temp = datei.resolveSibling(DATEI + ".tmp");
        try (Writer w = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
            werte.store(w, "Einstellungen von MyDatenbank");
        }
        Files.move(temp, datei, StandardCopyOption.REPLACE_EXISTING);
    }
}