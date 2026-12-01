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

    @Test void trialBalanceRetainsSolvedProblemEquityRowsButOmitsUnusedAssets() {
        String html=formatter.trialBalance(DATE,
            List.of(
                new TrialBalanceLine(1L,3100000000L,"Retained Earnings","Equity","RE",
                    BigDecimal.ZERO,BigDecimal.ZERO),
                new TrialBalanceLine(2L,3200000000L,"Dividends Declared","Equity","RE",
                    BigDecimal.ZERO,BigDecimal.ZERO),
                new TrialBalanceLine(3L,1200000000L,"Unused Asset","Asset","BS",
                    BigDecimal.ZERO,BigDecimal.ZERO)),
            BigDecimal.ZERO,BigDecimal.ZERO);
        assertTrue(html.contains("Retained Earnings"));
        assertTrue(html.contains("Dividends Declared"));
        assertFalse(html.contains("Unused Asset"));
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

    @Test void postClosingPdfNamesTheReportAndRulesBothTotals() throws Exception {
        String html=formatter.postClosingTrialBalance(DATE, List.of(
            new TrialBalanceLine(1,1000000000L,"Cash","Asset","BS",new BigDecimal("100.00"),BigDecimal.ZERO)),
            new BigDecimal("100.00"),new BigDecimal("100.00"));
        assertTrue(html.contains("Post-Closing Trial Balance"));
        assertEquals(6, countPdfLineSegments(new FinancialReportPdf().render(html)));
    }

    @Test void pdfDoubleRulesAreRestrictedToFinalAmounts() throws Exception {
        String trial=formatter.trialBalance(DATE,
            List.of(new TrialBalanceLine(1L,1240000000L,"Cash",
                "Asset","BS",new BigDecimal("100.00"),BigDecimal.ZERO)),
            new BigDecimal("100.00"),new BigDecimal("100.00"));
        String income=formatter.incomeStatement(DATE,DATE,
            List.of(new IncomeStatementLine(1L,4000000000L,"Services",
                "Revenue",new BigDecimal("100.00"))),
            new BigDecimal("100.00"),BigDecimal.ZERO,new BigDecimal("100.00"));
        // Each final monetary total gets one rule above and a double rule below.
        // Trial balance has two final totals; income also has two subtotals with single rules above and below.
        assertEquals(6, countPdfLineSegments(new FinancialReportPdf().render(trial)));
        assertEquals(7, countPdfLineSegments(new FinancialReportPdf().render(income)));
    }

    @Test void balanceSheetGroupsSectionsAndUsesLiabilitiesPlusEquityForFinalTotal() throws Exception {
        String html = formatter.balanceSheet(DATE, List.of(
            new BalanceSheetLine("EQUITY", 3L, 3000000000L, "Capital", new BigDecimal("70.00")),
            new BalanceSheetLine("ASSET", 1L, 1000000000L, "Cash", new BigDecimal("100.00")),
            new BalanceSheetLine("LIABILITY", 2L, 2000000000L, "Payable", new BigDecimal("20.00"))),
            new BigDecimal("100.00"), new BigDecimal("20.00"), new BigDecimal("70.00"));
        assertTrue(html.indexOf(">Assets<") < html.indexOf(">Cash<"));
        assertTrue(html.indexOf(">Cash<") < html.indexOf(">Liabilities<"));
        assertTrue(html.indexOf(">Payable<") < html.indexOf(">Stockholders&#39; Equity<"));
        assertTrue(html.contains("Total liabilities and equity"));
        assertTrue(html.contains("90.00")); // An unbalanced input must not be replaced by assets.
        assertTrue(html.contains("<td>Cash</td><td>ASSET</td><td>100.00</td><td></td>"));
        assertTrue(html.contains("<td>Total assets</td><td></td><td></td><td>100.00</td>"));
        try (var pdf = Loader.loadPDF(new FinancialReportPdf().render(html))) {
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(pdf);
            assertTrue(text.indexOf("Assets") < text.indexOf("Liabilities"));
            assertTrue(text.contains("Total liabilities and equity"));
            assertTrue(text.contains("90.00"));
        }
        assertEquals(10, countPdfLineSegments(new FinancialReportPdf().render(html)));
    }

    private static long countPdfLineSegments(byte[] bytes) throws Exception {
        try (var document=Loader.loadPDF(bytes)) {
            var parser=new org.apache.pdfbox.pdfparser.PDFStreamParser(document.getPage(0));
            return parser.parse().stream()
                .filter(t -> t instanceof org.apache.pdfbox.contentstream.operator.Operator)
                .map(t -> ((org.apache.pdfbox.contentstream.operator.Operator)t).getName())
                .filter("l"::equals).count();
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
        assertFalse(re.contains("Period revenue"));
        assertFalse(re.contains("Period expenses"));
        assertTrue(income.indexOf("Revenues") < income.indexOf("Expenses"));
    }
}
