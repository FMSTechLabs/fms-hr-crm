package com.fms.hr_crm.tenant.export;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CsvTest {

    @Test
    void readsQuotesCommasLineBreaksAndSkipsBlankLines() {
        var rows = Csv.parse("\uFEFFName,Note\r\n\"Doe, Jane\",\"said \"\"hi\"\"\nthen left\"\n\nRavi,\n");
        assertThat(rows).containsExactly(
                List.of("Name", "Note"),
                List.of("Doe, Jane", "said \"hi\"\nthen left"),
                List.of("Ravi", ""));
        assertThat(Csv.parse(null)).isEmpty();
        assertThat(Csv.parse("a,b")).containsExactly(List.of("a", "b"));
    }

    @Test
    void anUnclosedQuoteIsAnError() {
        assertThatThrownBy(() -> Csv.parse("a,\"b\n")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void writesSafeCells() {
        assertThat(Csv.line(Arrays.asList("a", null, "x,y", "say \"no\"", "=SUM(A1)", "+91 98", "-5", "@x")))
                .isEqualTo("a,,\"x,y\",\"say \"\"no\"\"\",'=SUM(A1),'+91 98,'-5,'@x\r\n");
    }

    @Test
    void whatIsWrittenReadsBack() {
        var values = List.of("Doe, Jane", "line1\nline2", "\"quoted\"");
        assertThat(Csv.parse(Csv.line(values))).containsExactly(values);
    }
}
