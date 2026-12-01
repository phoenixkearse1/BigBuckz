package com.bigbuckz.report;

import com.bigbuckz.dto.Sprint4FinancialReportDtos.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Printable output from Phoenix's report projections; performs no accounting calculations. */
public final class FinancialReportFormatter {
    public String trialBalance(LocalDate asOf, List<TrialBalanceLine> lines,
                               BigDecimal totalDebits, BigDecimal totalCredits) {
        return trialBalance("Trial Balance", asOf, lines, totalDebits, totalCredits);
    }

    public String postClosingTrialBalance(LocalDate asOf, List<TrialBalanceLine> lines,
                                          BigDecimal totalDebits, BigDecimal totalCredits) {
        return trialBalance("Post-Closing Trial Balance", asOf, lines, totalDebits, totalCredits);
    }

    private String trialBalance(String title, LocalDate asOf, List<TrialBalanceLine> lines,
                                BigDecimal totalDebits, BigDecimal totalCredits) {
        StringBuilder html = start(title, asOf(asOf));
        table(html, "trial-balance-table", "Account number", "Account name", "Debit", "Credit");
        for (var line : lines) {
            boolean retainedEarningsAccount = "Equity".equals(line.category()) && "RE".equals(line.statement());
            if (!retainedEarningsAccount && isZero(line.debitBalance()) && isZero(line.creditBalance())) continue;
            row(html, Long.toString(line.accountNumber()), line.accountName(),
                blankZero(line.debitBalance()), blankZero(line.creditBalance()));
        }
        rowClass(html, "final-total", "", "Total", money(totalDebits), money(totalCredits));
        return finish(html, lines.isEmpty());
    }

    public String incomeStatement(LocalDate from, LocalDate to, List<IncomeStatementLine> lines,
                                  BigDecimal revenue, BigDecimal expenses, BigDecimal netIncome) {
        StringBuilder html = start("Income Statement", period(from, to));
        table(html, "income-statement-table", "Account number", "Account name", "Category", "Amount");
        sectionRow(html, 4, "Revenues");
        for (var line : lines) {
            if (isZero(line.periodAmount()) || !"Revenue".equalsIgnoreCase(line.category())) continue;
            row(html, Long.toString(line.accountNumber()), line.accountName(), line.category(),
                money(line.periodAmount()));
        }
        rowClass(html, "subtotal", "", "Revenue Total", "", money(revenue));
        sectionRow(html, 4, "Expenses");
        for (var line : lines) {
            if (isZero(line.periodAmount()) || !"Expense".equalsIgnoreCase(line.category())) continue;
            row(html, Long.toString(line.accountNumber()), line.accountName(), line.category(),
                money(line.periodAmount()));
        }
        rowClass(html, "subtotal", "", "Expenses Total", "", money(expenses));
        rowClass(html, "final-total", "", "Net Income (Loss)", "", money(netIncome));
        return finish(html, lines.isEmpty());
    }

    public String balanceSheet(LocalDate asOf, List<BalanceSheetLine> lines,
                               BigDecimal assets, BigDecimal liabilities, BigDecimal equity) {
        StringBuilder html = start("Balance Sheet", asOf(asOf));
        table(html, "balance-sheet-table", "Account number", "Account name", "Section", "Amount", "Total");
        balanceSection(html, lines, "ASSET", "Assets", "Total assets", assets);
        sectionRow(html, 5, "Liabilities and Stockholders' Equity");
        balanceSection(html, lines, "LIABILITY", "Liabilities", "Total liabilities", liabilities);
        balanceSection(html, lines, "EQUITY", "Stockholders' Equity", "Total equity", equity);
        rowClass(html, "final-total", "", "Total liabilities and equity", "", "", money(liabilities.add(equity)));
        return finish(html, lines.isEmpty());
    }

    private static void balanceSection(StringBuilder html, List<BalanceSheetLine> lines, String section,
                                       String heading, String totalLabel, BigDecimal total) {
        sectionRow(html, 5, heading);
        for (var line : lines) {
            if (isZero(line.amount()) || !section.equalsIgnoreCase(line.section())) continue;
            row(html, line.accountNumber() == null ? "" : line.accountNumber().toString(),
                line.accountName(), line.section(), money(line.amount()), "");
        }
        rowClass(html, "ASSET".equals(section) ? "section-total" : "subtotal", "", totalLabel, "", "", money(total));
    }

    public String retainedEarnings(LocalDate from, LocalDate to, RetainedEarnings report) {
        StringBuilder html = start("Retained Earnings Statement", period(from, to));
        table(html, "retained-earnings-table", "Description", "Amount");
        row(html, "Beginning retained earnings", money(report.beginningRetainedEarnings()));
        row(html, "Net income (loss)", money(report.netIncome()));
        row(html, "Less dividends", money(report.periodDividends()));
        if (!isZero(report.directReChange())) row(html, "Direct retained earnings changes", money(report.directReChange()));
        rowClass(html, "final-total", "Ending retained earnings", money(report.endingRetainedEarnings()));
        return finish(html, false);
    }

    /** Exact currency zero check; do not change database-calculated report totals. */
    private static boolean isZero(BigDecimal value) {
        return value == null || value.compareTo(BigDecimal.ZERO) == 0;
    }

    private static String blankZero(BigDecimal value) {
        return isZero(value) ? "" : money(value);
    }

    private static String asOf(LocalDate date) {
        return "As of " + Objects.requireNonNull(date, "Report date is required");
    }

    private static String period(LocalDate from, LocalDate to) {
        Objects.requireNonNull(from, "Start date is required");
        Objects.requireNonNull(to, "End date is required");
        if (from.isAfter(to)) throw new IllegalArgumentException("Start date must not follow end date");
        return "For the period " + from + " through " + to;
    }

    private static String money(BigDecimal value) {
        // A local formatter keeps concurrent requests independent. Never convert money to double.
        NumberFormat format = NumberFormat.getNumberInstance(Locale.US);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        format.setRoundingMode(RoundingMode.UNNECESSARY);
        return format.format(Objects.requireNonNull(value, "Report amount is required"));
    }

    private static StringBuilder start(String title, String dates) {
        return new StringBuilder("""
            <!doctype html>
            <html lang="en"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>BigBuckz — %s</title>
            <style>
            body { font: 16px Arial, sans-serif; color: #111; margin: 2rem; }
            main { max-width: 70rem; margin: auto; }
            .report-brand { text-align: center; font-weight: bold; margin-bottom: .25rem; }
            .report-title { text-align: center; margin: 0; }
            .report-period { text-align: center; margin-top: .35rem; }
            table { border-collapse: collapse; width: 100%%; margin-top: 1.5rem; }
            caption { text-align: left; font-weight: bold; margin-bottom: .5rem; }
            th, td { border-bottom: 1px solid #bbb; padding: .6rem; text-align: left; }
            th { background: #eee; } td { vertical-align: top; overflow-wrap: anywhere; }
            .section-row td { border-bottom: 0; padding-top: 1rem; font-weight: bold; }
            .subtotal td, .section-total td { font-weight: bold; }
            .subtotal td:last-child { border-top: 1px solid #111; border-bottom: 1px solid #111; }
            .section-total td:last-child { border-top: 1px solid #111; border-bottom: 4px double #111; }
            .final-total td { font-weight: bold; }
            .final-total td:last-child, .trial-balance-table .final-total td:nth-child(3) { border-top: 1px solid #111; border-bottom: 4px double #111; }
            .trial-balance-table th:nth-child(3), .trial-balance-table td:nth-child(3),
            .trial-balance-table th:nth-child(4), .trial-balance-table td:nth-child(4),
            .income-statement-table th:nth-child(4), .income-statement-table td:nth-child(4),
            .balance-sheet-table th:nth-child(4), .balance-sheet-table td:nth-child(4),
            .balance-sheet-table th:nth-child(5), .balance-sheet-table td:nth-child(5),
            .retained-earnings-table th:nth-child(2), .retained-earnings-table td:nth-child(2) {
              text-align: right; font-variant-numeric: tabular-nums;
            }
            @media print {
              body { margin: 0; font-size: 10pt; }
              thead { display: table-header-group; } tr { break-inside: avoid; }
              @page { margin: 15mm; }
            }
            </style></head><body><main>
            <div class="report-brand">BigBuckz</div><h1 class="report-title">%s</h1><p class="report-period">%s</p>
            """.formatted(escape(title), escape(title), escape(dates)));
    }

    private static void table(StringBuilder html, String tableClass, String... headings) {
        html.append("<table class=\"").append(escape(tableClass)).append("\"><caption>Amounts in reporting currency</caption><thead><tr>");
        for (String heading : headings) html.append("<th scope=\"col\">").append(escape(heading)).append("</th>");
        html.append("</tr></thead><tbody>");
    }

    private static void row(StringBuilder html, String... cells) {
        rowClass(html, "", cells);
    }

    private static void rowClass(StringBuilder html, String rowClass, String... cells) {
        html.append("<tr");
        if (!rowClass.isBlank()) html.append(" class=\"").append(escape(rowClass)).append("\"");
        html.append(">");
        for (String cell : cells) html.append("<td>").append(escape(cell)).append("</td>");
        html.append("</tr>\n");
    }

    private static void sectionRow(StringBuilder html, int columns, String label) {
        html.append("<tr class=\"section-row\"><td colspan=\"").append(columns).append("\">")
            .append(escape(label)).append("</td></tr>\n");
    }

    private static String finish(StringBuilder html, boolean empty) {
        html.append("</tbody></table>");
        if (empty) html.append("<p>No account activity to display for the selected dates.</p>");
        return html.append("</main></body></html>").toString();
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;")
            .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
}
