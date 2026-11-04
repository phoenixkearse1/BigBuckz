package com.bigbuckz.repository;

import com.bigbuckz.model.Role;
import com.bigbuckz.model.User;
import com.bigbuckz.service.LedgerService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Runs Phoenix's actual ledger view and new query SQL in H2, without emulating posting triggers. */
class LedgerQueryTest {
    LedgerRepository repository;
    LedgerService service;

    @BeforeEach void setup() throws Exception {
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:h2:mem:ledger_queries;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));
        jdbc.execute("DROP ALL OBJECTS");
        jdbc.execute("""
            CREATE TABLE accounts(id BIGINT PRIMARY KEY,account_number BIGINT,account_name VARCHAR(100),
                normal_side VARCHAR(10),initial_balance NUMERIC(15,2))
            """);
        jdbc.execute("""
            CREATE TABLE ledger_entries(id BIGINT PRIMARY KEY,account_id BIGINT,journal_entry_id BIGINT,
                journal_entry_line_id BIGINT,transaction_date DATE,description VARCHAR(2000),
                debit NUMERIC(18,2),credit NUMERIC(18,2),posted_at TIMESTAMP WITH TIME ZONE)
            """);
        jdbc.update("""
            INSERT INTO accounts VALUES(1,1000000000,'Cash','DEBIT',1000),(2,4000000000,'Revenue','CREDIT',200),
                (3,1010000000,'Unused','DEBIT',50)
            """);
        jdbc.update("""
            INSERT INTO ledger_entries VALUES
              (1,1,42,101,'2026-11-01','First',125.50,0,CURRENT_TIMESTAMP),
              (2,2,42,102,'2026-11-01','First',0,125.50,CURRENT_TIMESTAMP),
              (3,1,43,103,'2026-11-02','Second',0,25.50,CURRENT_TIMESTAMP),
              (4,2,43,104,'2026-11-02','Second',25.50,0,CURRENT_TIMESTAMP),
              (5,1,44,105,'2026-11-02','Third',10,0,CURRENT_TIMESTAMP)
            """);
        String sql = Files.readString(Path.of("../database/sprint3_journalizing_ledger.sql"));
        jdbc.execute(sql.substring(sql.indexOf("CREATE OR REPLACE VIEW public.v_bb_s3_ledger AS"),
            sql.indexOf("CREATE OR REPLACE VIEW public.v_bb_s3_pending_journals AS")));
        repository = new LedgerRepository(jdbc);
        var users = mock(UserRepository.class);
        User user = new User(); user.setId(7L); user.setRole(new Role("ACCOUNTANT"));
        when(users.findByUsername("user")).thenReturn(Optional.of(user));
        service = new LedgerService(repository,users);
    }

    @Test void debitNormalBalanceIncludesInitialBalance() {
        var result = service.get("user",1,null,null,null,null,100,0);
        assertEquals(3,result.entries().size());
        assertEquals(new BigDecimal("1125.50"),result.entries().getFirst().balance());
        assertEquals(new BigDecimal("1110.00"),result.entries().getLast().balance());
    }

    @Test void creditNormalBalanceUsesCreditMinusDebit() {
        var result = service.get("user",2,null,null,null,null,100,0);
        assertEquals(new BigDecimal("325.50"),result.entries().getFirst().balance());
        assertEquals(new BigDecimal("300.00"),result.entries().getLast().balance());
    }

    @Test void filtersAndPagingDoNotRestartRunningBalance() {
        var result = service.get("user",1,LocalDate.of(2026,11,2),LocalDate.of(2026,11,2),"cAsH",null,1,0);
        assertEquals(new BigDecimal("1100.00"),result.entries().getFirst().balance());
        assertTrue(result.hasMore()); assertEquals(1,result.nextOffset());
        var next = service.get("user",1,LocalDate.of(2026,11,2),LocalDate.of(2026,11,2),"cAsH",null,1,1);
        assertEquals(new BigDecimal("1110.00"),next.entries().getFirst().balance());
        assertFalse(next.hasMore()); assertNull(next.nextOffset());
        assertEquals(44L,next.entries().getFirst().posting().postReference());
    }

    @Test void exactAmountSearchRetainsEarlierMovements() {
        var result = service.get("user",1,null,null,null,new BigDecimal("10.00"),100,0);
        assertEquals(1,result.entries().size());
        assertEquals(new BigDecimal("1110.00"),result.entries().getFirst().balance());
        assertTrue(service.get("user",1,null,null,"%",null,100,0).entries().isEmpty());
    }

    @Test void emptyAccountRetainsOpeningBalance() {
        var result = service.get("user",3,null,null,null,null,100,0);
        assertEquals(new BigDecimal("50.00"),result.account().initialBalance());
        assertTrue(result.entries().isEmpty());
    }
}
