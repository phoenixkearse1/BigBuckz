package com.bigbuckz.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

/** Executes new query SQL against H2; deliberately does not emulate PostgreSQL triggers. */
class JournalQueryTest {
    JdbcTemplate jdbc;
    JournalRepository journals;
    JournalLineRepository lines;

    @BeforeEach void setup() {
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:h2:mem:journal_queries;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));
        jdbc.execute("DROP ALL OBJECTS");
        jdbc.execute("CREATE TABLE accounts(id BIGINT PRIMARY KEY,account_name VARCHAR(100))");
        jdbc.execute("""
            CREATE TABLE journal_entry_lines(id BIGINT PRIMARY KEY,journal_entry_id BIGINT,
                line_number INT,account_id BIGINT,side VARCHAR(10),amount NUMERIC(18,2),description VARCHAR(2000))
            """);
        jdbc.execute("""
            CREATE TABLE v_bb_s3_journal_totals(journal_entry_id BIGINT PRIMARY KEY,entry_date DATE,
                description VARCHAR(2000),status VARCHAR(12),created_by_user_id BIGINT,reviewed_by_user_id BIGINT,
                rejection_comment VARCHAR(2000),submitted_at TIMESTAMP WITH TIME ZONE,
                reviewed_at TIMESTAMP WITH TIME ZONE,posted_at TIMESTAMP WITH TIME ZONE,
                line_count BIGINT,total_debits NUMERIC(20,2),total_credits NUMERIC(20,2),is_balanced BOOLEAN)
            """);
        jdbc.update("INSERT INTO accounts VALUES(1,'Cash'),(2,'Supplies')");
        jdbc.update("""
            INSERT INTO v_bb_s3_journal_totals(journal_entry_id,entry_date,description,status,
              created_by_user_id,line_count,total_debits,total_credits,is_balanced)
            VALUES(1,'2026-11-01','First','PENDING',7,2,10,10,true),
                  (2,'2026-11-02','Second','DRAFT',7,1,20,0,false)
            """);
        jdbc.update("""
            INSERT INTO journal_entry_lines VALUES
                (11,1,1,1,'CREDIT',10,'Credit'),(12,1,2,2,'DEBIT',10,'Debit'),
                (13,2,1,1,'DEBIT',20,'Other')
            """);
        journals = new JournalRepository(jdbc);
        lines = new JournalLineRepository(jdbc);
    }

    @Test void nullableFiltersWorkAndLimitFollowsOrdering() {
        var result = journals.search(null,null,null,null,null,1);
        assertEquals(1,result.size());
        assertEquals(2L,result.getFirst().id());
    }

    @Test void combinesDateStatusCaseInsensitiveAccountAndExactAmount() {
        var result = journals.search("PENDING",LocalDate.of(2026,11,1),LocalDate.of(2026,11,1),
            "cAsH",new BigDecimal("10.00"),100);
        assertEquals(1,result.size());
        assertEquals(1L,result.getFirst().id());
        assertTrue(journals.search(null,null,null,"Cash",new BigDecimal("99.00"),100).isEmpty());
    }

    @Test void accountSearchTreatsWildcardCharactersLiterally() {
        assertTrue(journals.search(null,null,null,"%",null,100).isEmpty());
    }

    @Test void detailsReturnDebitsBeforeCreditsRegardlessOfLineNumber() {
        var result = lines.findByJournal(1);
        assertEquals("DEBIT",result.getFirst().side());
        assertEquals("CREDIT",result.getLast().side());
    }

    @Test void offsetReachesJournalsBeyondFirstFiveHundred() {
        jdbc.update("""
            INSERT INTO v_bb_s3_journal_totals(journal_entry_id,entry_date,description,status,
                created_by_user_id,line_count,total_debits,total_credits,is_balanced)
            SELECT x,DATE '2026-11-02','Page fixture','DRAFT',7,0,0,0,false FROM SYSTEM_RANGE(3,503)
            """);
        assertEquals(500,journals.search(null,null,null,null,null,500,0).size());
        var last = journals.search(null,null,null,null,null,500,500);
        assertEquals(3,last.size());
        assertEquals(3L,last.getFirst().id()); assertEquals(1L,last.getLast().id());
        assertTrue(journals.search(null,null,null,null,null,500,503).isEmpty());
    }
}
