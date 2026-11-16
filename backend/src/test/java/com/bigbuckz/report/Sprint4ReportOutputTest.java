package com.bigbuckz.report;

import com.bigbuckz.dto.Sprint4FinancialReportDtos.*;
import org.junit.jupiter.api.Test;
import org.apache.pdfbox.Loader;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class Sprint4ReportOutputTest {
    private static final LocalDate DATE=LocalDate.of(2026,11,13);
    private final FinancialReportFormatter formatter=new FinancialReportFormatter();

    @Test void trialBalanceEscapesAccountMarkupAndPrintsExactTotals() {
        String html=formatter.trialBalance(DATE,
            List.of(new TrialBalanceLine(1L,1240000000L,"<img src=x onerror=alert(1)>",
                "Asset","BS",new BigDecimal("125.00"),BigDecimal.ZERO)),
            new BigDecimal("28795.00"),new BigDecimal("28795.00"));
        assertTrue(html.contains("&lt;img src=x onerror=alert(1)&gt;"));
        assertFalse(html.contains("<img src=x"));
        assertTrue(html.contains("28,795.00"));
        assertTrue(html.contains("1240000000"));
    }

    @Test void pdfGeneratorEmitsReadableDocumentFromReportHtml() throws Exception {
        String html=formatter.trialBalance(DATE,
            List.of(new TrialBalanceLine(1L,1240000000L,"Cash",
                "Asset","BS",new BigDecimal("100.00"),BigDecimal.ZERO)),
            new BigDecimal("100.00"),new BigDecimal("100.00"));
        byte[] bytes=new FinancialReportPdf().render(html);
        assertTrue(bytes.length>500);
        assertEquals("%PDF-",new String(bytes,0,5,java.nio.charset.StandardCharsets.US_ASCII));
        try(var document=Loader.loadPDF(bytes)) {
            assertTrue(document.getNumberOfPages()>=1);
        }
    }

    @Test void allStatementsRenderWithoutRecomputingAmounts() {
        String income=formatter.incomeStatement(DATE,DATE,
            List.of(new IncomeStatementLine(1,4000000000L,"Revenue","Revenue",new BigDecimal("500.00"))),
            new BigDecimal("500.00"),new BigDecimal("1100.00"),new BigDecimal("-600.00"));
        assertTrue(income.contains("-600.00"));
        String balance=formatter.balanceSheet(DATE,
            List.of(new BalanceSheetLine("ASSET",1L,1240000000L,"Cash",new BigDecimal("100.00"))),
            new BigDecimal("100.00"),BigDecimal.ZERO,new BigDecimal("100.00"));
        assertTrue(balance.contains("Total assets"));
        String re=formatter.retainedEarnings(DATE,DATE,
            new RetainedEarnings(new BigDecimal("4525.00"),new BigDecimal("500.00"),
                new BigDecimal("1100.00"),new BigDecimal("-600.00"),
                BigDecimal.ZERO,BigDecimal.ZERO,new BigDecimal("3925.00")));
        assertTrue(re.contains("3,925.00"));
    }
}
