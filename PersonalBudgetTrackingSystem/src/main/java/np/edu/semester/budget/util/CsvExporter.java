package np.edu.semester.budget.util;

import np.edu.semester.budget.exception.DataAccessException;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Writes RFC 4180 CSV (quotes, commas and line breaks handled) in UTF-8 with a byte-order mark so Excel
 * opens it correctly. Text cells that begin with = + - @ get a leading apostrophe so a spreadsheet will not
 * run them as formulas ("CSV injection").
 */
public final class CsvExporter {

    private CsvExporter() {
    }

    public static void write(Path file, List<String> header, List<List<String>> rows) {
        try (BufferedWriter w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            w.write('﻿');
            writeRow(w, header, false);
            for (List<String> row : rows) {
                writeRow(w, row, true);
            }
        } catch (IOException e) {
            throw new DataAccessException("The file " + file + " could not be written: " + e.getMessage(), e);
        }
    }

    private static void writeRow(BufferedWriter w, List<String> cells, boolean guardFormulas) throws IOException {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                w.write(',');
            }
            w.write(escape(cells.get(i), guardFormulas));
        }
        w.write("\r\n");
    }

    static String escape(String value, boolean guardFormulas) {
        String v = value == null ? "" : value;
        if (guardFormulas && !v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0 && !isPlainNumber(v)) {
            v = "'" + v;
        }
        boolean quote = v.indexOf(',') >= 0 || v.indexOf('"') >= 0 || v.indexOf('\n') >= 0 || v.indexOf('\r') >= 0;
        if (quote) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    private static boolean isPlainNumber(String v) {
        try {
            new java.math.BigDecimal(v);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
