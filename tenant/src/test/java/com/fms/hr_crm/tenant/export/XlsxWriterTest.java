package com.fms.hr_crm.tenant.export;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;

class XlsxWriterTest {

    private static Map<String, String> entries(byte[] xlsx) throws Exception {
        var map = new HashMap<String, String>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(xlsx))) {
            for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                map.put(e.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return map;
    }

    @Test
    void writesAWorkbookWithABoldHeaderNumbersAndEscapedText() throws Exception {
        var files = entries(XlsxWriter.write("Deals: 2026/12", List.of("Agent", "Won value"),
                List.of(Arrays.asList("Ravi <b>&</b>", new BigDecimal("4500000.00")), Arrays.asList(null, 3L))));

        assertThat(files).containsKeys("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml",
                "xl/_rels/workbook.xml.rels", "xl/styles.xml", "xl/worksheets/sheet1.xml");
        assertThat(files.get("xl/workbook.xml")).contains("name=\"Deals  2026 12\"");
        var sheet = files.get("xl/worksheets/sheet1.xml");
        assertThat(sheet).contains("<c r=\"A1\" s=\"1\" t=\"inlineStr\"><is><t xml:space=\"preserve\">Agent</t>");
        assertThat(sheet).contains("Ravi &lt;b&gt;&amp;&lt;/b&gt;");
        assertThat(sheet).contains("<c r=\"B2\"><v>4500000</v></c>");
        assertThat(sheet).contains("<row r=\"3\"><c r=\"B3\"><v>3</v></c></row>");
    }

    @Test
    void columnsAndUnsafeCharacters() {
        assertThat(XlsxWriter.column(0)).isEqualTo("A");
        assertThat(XlsxWriter.column(25)).isEqualTo("Z");
        assertThat(XlsxWriter.column(26)).isEqualTo("AA");
        assertThat(XlsxWriter.column(701)).isEqualTo("ZZ");
        assertThat(XlsxWriter.escape("a\u0001b\"c")).isEqualTo("ab&quot;c");
    }
}
