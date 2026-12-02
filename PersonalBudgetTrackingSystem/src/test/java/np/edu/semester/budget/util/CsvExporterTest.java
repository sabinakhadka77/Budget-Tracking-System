package np.edu.semester.budget.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CsvExporterTest {

    @Test
    void guardsAgainstFormulaInjectionButKeepsNegativeNumbers() {
        assertEquals("'=1+1", CsvExporter.escape("=1+1", true));
        assertEquals("'@cmd", CsvExporter.escape("@cmd", true));
        assertEquals("-5.00", CsvExporter.escape("-5.00", true));
        assertEquals("plain", CsvExporter.escape("plain", true));
        assertEquals("\"a,b\"", CsvExporter.escape("a,b", true));
        assertEquals("=header", CsvExporter.escape("=header", false));
    }
}
