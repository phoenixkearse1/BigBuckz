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
        return trialBalance(asOf, lines, totalDebits, totalCredits, "Adjusted Trial Balance (Pre-closing)");
    }

    public String trialBalance(LocalDate asOf, List<TrialBalanceLine> lines,
                               BigDecimal totalDebits, BigDecimal totalCredits, String title) {
        StringBuilder html = start(title, asOf(asOf));
        table(html, "Account number", "Account name", "Debit", "Credit");
        for (var line : lines) {
            if (isZero(line.debitBalance()) && isZero(line.creditBalance())) continue;
            row(html, Long.toString(line.accountNumber()), line.accountName(),
                money(line.debitBalance()), money(line.creditBalance()));
        }
        row(html, "", "Total", money(totalDebits), money(totalCredits));
        return finish(html, lines.isEmpty());
    }

    public String incomeStatement(LocalDate from, LocalDate to, List<IncomeStatementLine> lines,
                                  BigDecimal revenue, BigDecimal expenses, BigDecimal netIncome) {
        StringBuilder html = start("Income Statement", period(from, to));
        table(html, "Category", "Account number", "Account name", "Amount");
        for (var line : lines) {
            if (isZero(line.periodAmount())) continue;
            row(html, line.category(), Long.toString(line.accountNumber()), line.accountName(),
                money(line.periodAmount()));
        }
        row(html, "", "", "Total revenue", money(revenue));
        row(html, "", "", "Total expenses", money(expenses));
        row(html, "", "", "Net income (loss)", money(netIncome));
        return finish(html, lines.isEmpty());
    }

    public String balanceSheet(LocalDate asOf, List<BalanceSheetLine> lines,
                               BigDecimal assets, BigDecimal liabilities, BigDecimal equity) {
        StringBuilder html = start("Balance Sheet", asOf(asOf));
        table(html, "Section", "Account number", "Account name", "Amount");
        for (var line : lines) {
            if (isZero(line.amount())) continue;
            row(html, line.section(), line.accountNumber() == null ? "" : line.accountNumber().toString(),
                line.accountName(), money(line.amount()));
        }
        row(html, "", "", "Total assets", money(assets));
        row(html, "", "", "Total liabilities", money(liabilities));
        row(html, "", "", "Total equity", money(equity));
        return finish(html, lines.isEmpty());
    }

    public String retainedEarnings(LocalDate from, LocalDate to, RetainedEarnings report) {
        StringBuilder html = start("Retained Earnings Statement", period(from, to));
        table(html, "Description", "Amount");
        row(html, "Beginning retained earnings", money(report.beginningRetainedEarnings()));
        row(html, "Period revenue", money(report.periodRevenue()));
        row(html, "Period expenses", money(report.periodExpenses()));
        row(html, "Net income (loss)", money(report.netIncome()));
        row(html, "Dividends", money(report.periodDividends()));
        row(html, "Direct retained earnings changes", money(report.directReChange()));
        row(html, "Ending retained earnings", money(report.endingRetainedEarnings()));
        return finish(html, false);
    }

    /** Exact currency zero check; do not change database-calculated report totals. */
    private static boolean isZero(BigDecimal value) {
        return value == null || value.compareTo(BigDecimal.ZERO) == 0;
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
            table { border-collapse: collapse; width: 100%%; margin-top: 1.5rem; }
            caption { text-align: left; font-weight: bold; margin-bottom: .5rem; }
            th, td { border-bottom: 1px solid #bbb; padding: .6rem; text-align: left; }
            th { background: #eee; } td { vertical-align: top; overflow-wrap: anywhere; }
            tbody tr:last-child td { border-top: 1px solid #111; border-bottom: 4px double #111; font-weight: bold; }
            td:last-child, th:last-child { font-variant-numeric: tabular-nums; }
            @media print {
              body { margin: 0; font-size: 10pt; }
              thead { display: table-header-group; } tr { break-inside: avoid; }
              @page { margin: 15mm; }
            }
            </style></head><body><main>
            <h1>BigBuckz</h1><h2>%s</h2><p>%s</p>
            """.formatted(escape(title), escape(title), escape(dates)));
    }

    private static void table(StringBuilder html, String... headings) {
        html.append("<table><caption>Amounts in reporting currency</caption><thead><tr>");
        for (String heading : headings) html.append("<th scope=\"col\">").append(escape(heading)).append("</th>");
        html.append("</tr></thead><tbody>");
    }

    private static void row(StringBuilder html, String... cells) {
        html.append("<tr>");
        for (String cell : cells) html.append("<td>").append(escape(cell)).append("</td>");
        html.append("</tr>\n");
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
