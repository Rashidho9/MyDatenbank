package mydatenbank.storage;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Tests für die Einstellungen ("Einführung nicht mehr anzeigen"), nur im Temp-Ordner. */
class EinstellungenTest {

    @TempDir
    Path ordner;

    @Test
    void einfuehrungStandardmaessigAnUndWirdGemerkt() throws IOException {
        Einstellungen e = new Einstellungen(ordner);
        assertTrue(e.einfuehrungAnzeigen());
        e.setEinfuehrungAnzeigen(false);
        assertTrue(Files.exists(ordner.resolve(Einstellungen.DATEI)));
        assertFalse(new Einstellungen(ordner).einfuehrungAnzeigen()); // nach "Neustart" noch aus
        new Einstellungen(ordner).setEinfuehrungAnzeigen(true);
        assertTrue(new Einstellungen(ordner).einfuehrungAnzeigen());
    }

    @Test
    void kaputteDateiErgibtStandardwerte() throws IOException {
        Files.write(ordner.resolve(Einstellungen.DATEI), "einfuehrung.nicht.mehr.anzeigen=\\u12".getBytes(StandardCharsets.UTF_8));
        assertTrue(new Einstellungen(ordner).einfuehrungAnzeigen());
    }
}