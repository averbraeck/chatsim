package org.chatsim.admin.web;

import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.chatsim.admin.repo.MessageRepo;

import java.io.IOException;
import java.io.Writer;

/** CSV download (UTF-8 with BOM so Excel reads umlauts and emoji correctly). */
final class Csv {

    interface Body {
        void write(MessageRepo.RowSink sink) throws IOException;
    }

    private Csv() {}

    /**
     * excelSafe = true prefixes text cells that start with = + - @ with an apostrophe, so that opening the file in
     * Excel can never execute a formula typed by a player. The raw variant is exact, for R / Python / pandas.
     */
    static void respond(HttpServletResponse resp, String filename, boolean excelSafe, String[] header, Body body)
            throws IOException {
        resp.setContentType("text/csv");
        resp.setCharacterEncoding("UTF-8");
        resp.setHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        resp.setHeader("Cache-Control", "no-store");
        Writer writer = resp.getWriter();
        writer.write('\uFEFF');
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader(header).build();
        try (CSVPrinter printer = new CSVPrinter(writer, format)) {
            body.write(cells -> {
                Object[] out = new Object[cells.length];
                for (int i = 0; i < cells.length; i++) out[i] = cell(cells[i], excelSafe);
                printer.printRecord(out);
            });
        }
    }

    private static Object cell(Object v, boolean excelSafe) {
        if (v == null) return "";
        if (v instanceof Boolean b) return b ? "true" : "false";
        if (v instanceof String s) {
            if (excelSafe && !s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) return "'" + s;
            return s;
        }
        return v;
    }
}
