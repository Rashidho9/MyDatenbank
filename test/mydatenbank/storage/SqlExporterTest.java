package mydatenbank.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import mydatenbank.model.Column;
import mydatenbank.model.ColumnType;
import mydatenbank.model.Database;
import mydatenbank.model.Table;

/** Tests für den SQL-Export (MySQL). */
class SqlExporterTest {

    /** kunde (Eltern) und bestellung (Kind mit Fremdschlüssel). Die Kindtabelle wird absichtlich zuerst eingefügt. */
    private Database beispiel() {
        Database db = new Database("shop");
        Table bestellung = new Table("bestellung");
        bestellung.getSpalten().add(new Column("nr", ColumnType.INT, 0, true, true, false));
        Column kundeId = new Column("kunde_id", ColumnType.INT, 0, false, true, false);
        kundeId.setFremdschluessel("kunde", "id");
        bestellung.getSpalten().add(kundeId);
        Column betrag = new Column("betrag", ColumnType.DECIMAL, 0, false, false, false);
        betrag.setDecimalFormat(8, 2);
        bestellung.getSpalten().add(betrag);

        Table kunde = new Table("kunde");
        kunde.getSpalten().add(new Column("id", ColumnType.INT, 0, true, true, true));
        kunde.getSpalten().add(new Column("name", ColumnType.TEXT, 50, false, true, false));
        Column email = new Column("email", ColumnType.TEXT, 100, false, false, false);
        email.setEindeutig(true);
        kunde.getSpalten().add(email);
        Column aktiv = new Column("aktiv", ColumnType.BOOLEAN, 0, false, false, false);
        aktiv.setStandardwert("true");
        kunde.getSpalten().add(aktiv);

        db.tabelleHinzufuegen(bestellung);
        db.tabelleHinzufuegen(kunde);
        kunde.getZeilen().add(new String[] { "1", "O'Brien \\ Test", "", "true" });
        bestellung.getZeilen().add(new String[] { "10", "1", "19.99" });
        return db;
    }

    @Test
    void elterntabelleKommtVorDerKindtabelle() {
        String sql = SqlExporter.erzeuge(beispiel());
        int kunde = sql.indexOf("CREATE TABLE `kunde`");
        int bestellung = sql.indexOf("CREATE TABLE `bestellung`");
        assertTrue(kunde >= 0 && bestellung > kunde, sql);
        // Beim Löschen umgekehrt: erst das Kind
        assertTrue(sql.indexOf("DROP TABLE IF EXISTS `bestellung`") < sql.indexOf("DROP TABLE IF EXISTS `kunde`"));
        // Daten: erst kunde, dann bestellung
        assertTrue(sql.indexOf("INSERT INTO `kunde`") < sql.indexOf("INSERT INTO `bestellung`"));
        assertFalse(sql.contains("FOREIGN_KEY_CHECKS"), sql); // kein Kreis, also nicht nötig
    }

    @Test
    void createTableEnthaeltAlleEigenschaften() {
        String sql = SqlExporter.erzeuge(beispiel());
        assertTrue(sql.contains("`id` INT NOT NULL AUTO_INCREMENT"), sql);
        assertTrue(sql.contains("`name` VARCHAR(50) NOT NULL"), sql);
        assertTrue(sql.contains("`email` VARCHAR(100) UNIQUE"), sql);
        assertTrue(sql.contains("`aktiv` BOOLEAN DEFAULT TRUE"), sql);
        assertTrue(sql.contains("PRIMARY KEY (`id`)"), sql);
        assertTrue(sql.contains("`betrag` DECIMAL(8,2)"), sql);
        assertTrue(sql.contains("FOREIGN KEY (`kunde_id`) REFERENCES `kunde` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT"), sql);
    }

    @Test
    void insertMaskiertSonderzeichenUndSchreibtNull() {
        String sql = SqlExporter.erzeuge(beispiel());
        assertTrue(sql.contains("INSERT INTO `kunde` (`id`, `name`, `email`, `aktiv`) VALUES (1, 'O''Brien \\\\ Test', NULL, TRUE);"), sql);
        assertTrue(sql.contains("INSERT INTO `bestellung` (`nr`, `kunde_id`, `betrag`) VALUES (10, 1, 19.99);"), sql);
    }

    @Test
    void textMitZeilenumbruch() {
        assertEquals("'Zeile1\\nZeile2'", SqlExporter.text("Zeile1\nZeile2"));
    }

    @Test
    void fremdschluesselAufDieEigeneTabelleSchaltetPruefungAus() {
        Database db = new Database("firma");
        Table m = new Table("mitarbeiter");
        m.getSpalten().add(new Column("id", ColumnType.INT, 0, true, true, false));
        Column chef = new Column("chef_id", ColumnType.INT, 0, false, false, false);
        chef.setFremdschluessel("mitarbeiter", "id");
        m.getSpalten().add(chef);
        db.tabelleHinzufuegen(m);
        String sql = SqlExporter.erzeuge(db);
        assertTrue(sql.contains("SET FOREIGN_KEY_CHECKS = 0;"), sql);
        assertTrue(sql.contains("SET FOREIGN_KEY_CHECKS = 1;"), sql);
    }
}
