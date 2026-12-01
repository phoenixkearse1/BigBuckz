package com.bigbuckz.service;

import com.bigbuckz.dto.*;
import com.bigbuckz.exception.JournalOperationException;
import com.bigbuckz.model.Role;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Uses a specifically marked disposable loopback database; every test rolls back. */
@EnabledIfSystemProperty(named="closing.postgres.url", matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/bigbuckz_closing_local")
class ClosingPostgresTest {
    private JdbcTemplate jdbc;
    private TransactionTemplate tx;
    private JournalService service;
    private long authorId;
    private final LocalDate date=LocalDate.of(2010,5,31);

    @BeforeEach void setup() {
        String url=System.getProperty("closing.postgres.url");
        String password=System.getenv("BIGBUCKZ_CLOSING_TEST_PASSWORD");
        if (password==null) throw new IllegalStateException("Local test password is required");
        var source=new DriverManagerDataSource(url,"postgres",password);
        jdbc=new JdbcTemplate(source);
        String marker=jdbc.queryForObject("SELECT shobj_description(oid,'pg_database') FROM pg_database WHERE datname=current_database()",String.class);
        if (!"BigBuckz disposable closing workflow tests".equals(marker)) throw new IllegalStateException("Disposable database marker missing");
        tx=new TransactionTemplate(new DataSourceTransactionManager(source));
        var users=mock(UserRepository.class);
        authorId=actor(users,"aaccountant0926","ACCOUNTANT");
        actor(users,"mmanager0926","MANAGER");
        service=new JournalService(new JournalRepository(jdbc),new JournalLineRepository(jdbc),users);
    }

    private long actor(UserRepository users,String username,String role) {
        long id=jdbc.queryForObject("SELECT id FROM public.users WHERE username=?",Long.class,username);
        var user=new User(); user.setId(id); user.setRole(new Role(role)); user.setAccountStatus("ACTIVE");
        when(users.findByUsername(username)).thenReturn(Optional.of(user));
        return id;
    }
    private long account(String name) {
        return jdbc.queryForObject("SELECT id FROM public.accounts WHERE account_name=?",Long.class,name);
    }
    private void line(long journal,int number,String name,String side,String amount) {
        service.addLine("aaccountant0926",journal,new JournalLineRequest(number,account(name),side,new BigDecimal(amount),null));
    }
    private void attachFixture(long journal) {
        jdbc.update("""
            INSERT INTO public.journal_source_documents(journal_entry_id,original_filename,mime_type,storage_object_path,file_size_bytes,uploaded_by_user_id)
            VALUES (?,'fixture.pdf','application/pdf',?,1,?)
            """,journal,"local-fixture-"+journal+".pdf",authorId);
    }
    private long draft() {
        return service.createClosing("aaccountant0926",new JournalCreateRequest(date,"Closing fixture")).journal().id();
    }

    private String ratios() {
        return jdbc.queryForObject("""
            SELECT jsonb_agg(to_jsonb(r) ORDER BY r.ratio_code)::text
            FROM public.bb_s5_calculate_ratios(DATE '2010-05-01', DATE '2010-05-31') r
            """, String.class);
    }

    @Test void closingRequiresSourceDocumentBeforeSubmission() {
        tx.executeWithoutResult(status -> {
            long id=draft();
            line(id,1,"Service Revenue","DEBIT","13425.00");
            line(id,2,"Retained Earnings","CREDIT","13425.00");
            assertEquals("JRN012",assertThrows(JournalOperationException.class,
                () -> service.submit("aaccountant0926",id)).getCode());
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM public.ledger_entries WHERE journal_entry_id=?",Integer.class,id));
            status.setRollbackOnly();
        });
    }

    @Test void suggestionsAndApprovalPostTheSolvedClosingExactlyOnce() {
        tx.executeWithoutResult(status -> {
            String before=ratios();
            long id=draft();
            var advice=service.closingAdvice("aaccountant0926",id);
            var revenue=advice.accounts().stream().filter(x -> x.accountId()==account("Service Revenue")).findFirst().orElseThrow();
            assertEquals("DEBIT",revenue.side());
            assertEquals(0,new BigDecimal("13425.00").compareTo(revenue.amount()));
            line(id,1,"Service Revenue","DEBIT","13425.00");
            line(id,2,"Insurance Expense","CREDIT","150.00");
            line(id,3,"Depreciation Expense","CREDIT","500.00");
            line(id,4,"Rent Expense","CREDIT","1500.00");
            line(id,5,"Supplies Expense","CREDIT","980.00");
            line(id,6,"Salaries Expense","CREDIT","5320.00");
            line(id,7,"Telephone Expense","CREDIT","130.00");
            line(id,8,"Utilities Expense","CREDIT","200.00");
            line(id,9,"Advertising Expense","CREDIT","120.00");
            var remaining=service.closingAdvice("aaccountant0926",id);
            assertEquals("CREDIT",remaining.balancingSide());
            assertEquals(0,new BigDecimal("4525.00").compareTo(remaining.balancingAmount()));
            line(id,10,"Retained Earnings","CREDIT","4525.00");
            attachFixture(id);
            service.submit("aaccountant0926",id);
            assertEquals("APPROVED",service.approve("mmanager0926",id).journal().status());
            assertEquals(before,ratios());
            assertEquals(10,jdbc.queryForObject("SELECT count(*) FROM public.ledger_entries WHERE journal_entry_id=?",Integer.class,id));
            assertEquals(0,new BigDecimal("31820.00").compareTo(jdbc.queryForObject(
                "SELECT sum(debit_balance) FROM public.bb_s4_post_closing_trial_balance(?)",BigDecimal.class,date)));
            assertEquals(0,new BigDecimal("40720.00").compareTo(jdbc.queryForObject(
                "SELECT sum(debit_balance) FROM public.bb_s4_trial_balance(?)",BigDecimal.class,date)));
            assertThrows(JournalOperationException.class, () -> service.approve("mmanager0926",id));
            long duplicate=draft();
            line(duplicate,1,"Service Revenue","DEBIT","13425.00");
            line(duplicate,2,"Retained Earnings","CREDIT","13425.00");
            attachFixture(duplicate);
            service.submit("aaccountant0926",duplicate);
            assertEquals("CLOSING_BALANCE_CHANGED",assertThrows(JournalOperationException.class,
                () -> service.approve("mmanager0926",duplicate)).getCode());
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM public.ledger_entries WHERE journal_entry_id=?",Integer.class,duplicate));
            status.setRollbackOnly();
        });
    }

    @Test void incorrectClosingCannotPostAndRejectedEntryHasNoLedgerEffect() {
        tx.executeWithoutResult(status -> {
            long id=draft();
            line(id,1,"Service Revenue","DEBIT","1.00");
            line(id,2,"Retained Earnings","CREDIT","1.00");
            attachFixture(id);
            service.submit("aaccountant0926",id);
            var error=assertThrows(JournalOperationException.class, () -> service.approve("mmanager0926",id));
            assertEquals("CLOSING_BALANCE_CHANGED",error.getCode());
            service.reject("mmanager0926",id,new JournalReviewRequest("Correct the amount"));
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM public.ledger_entries WHERE journal_entry_id=?",Integer.class,id));
            status.setRollbackOnly();
        });
    }

    @Test void deletingUnsubmittedClosingDraftAlsoRemovesItsMarker() {
        tx.executeWithoutResult(status -> {
            long id=draft();
            service.deleteDraft("aaccountant0926",id);
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM public.bb_s4_closing_journals WHERE journal_id=?",Integer.class,id));
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM public.journal_entries WHERE id=?",Integer.class,id));
            status.setRollbackOnly();
        });
    }

    @Test void closingCannotOmitOtherNonzeroTemporaryAccounts() {
        tx.executeWithoutResult(status -> {
            long id=draft();
            line(id,1,"Service Revenue","DEBIT","13425.00");
            line(id,2,"Retained Earnings","CREDIT","13425.00");
            attachFixture(id);
            service.submit("aaccountant0926",id);
            assertEquals("CLOSING_BALANCE_CHANGED",assertThrows(JournalOperationException.class,
                () -> service.approve("mmanager0926",id)).getCode());
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM public.ledger_entries WHERE journal_entry_id=?",Integer.class,id));
            status.setRollbackOnly();
        });
    }

    @Test void closingCannotUseAnUnrelatedPermanentAccount() {
        tx.executeWithoutResult(status -> {
            long id=draft();
            line(id,1,"Service Revenue","DEBIT","13425.00");
            line(id,2,"Cash","CREDIT","13425.00");
            attachFixture(id);
            service.submit("aaccountant0926",id);
            assertEquals("CLOSING_BALANCE_CHANGED",assertThrows(JournalOperationException.class,
                () -> service.approve("mmanager0926",id)).getCode());
            assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM public.ledger_entries WHERE journal_entry_id=?",Integer.class,id));
            status.setRollbackOnly();
        });
    }
}
