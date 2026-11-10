package com.bigbuckz.service;

import com.bigbuckz.controller.AccountController;
import com.bigbuckz.dto.AccountRequest;
import com.bigbuckz.exception.AccountExceptionHandler;
import com.bigbuckz.exception.GlobalExceptionHandler;
import com.bigbuckz.dto.AccountResponse;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Opt-in tests restricted to a disposable loopback database; never reads application credentials. */
@EnabledIfSystemProperty(named = "sprint2.postgres.url",
    matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/bigbuckz_sprint2_test")
class AccountPostgresTest {
    private SingleConnectionDataSource source;
    private JdbcTemplate jdbc;
    private TransactionTemplate transaction;
    private AccountService service;
    private String schema;

    @BeforeEach
    void isolatedSchema() throws Exception {
        String url = System.getProperty("sprint2.postgres.url");
        // Defense in depth: an arbitrary remote URL must never run this schema setup.
        if (!url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/bigbuckz_sprint2_test")) {
            throw new IllegalArgumentException("Only the disposable loopback test database is allowed.");
        }
        source = new SingleConnectionDataSource(
            DriverManager.getConnection(url, "postgres", "sprint2-test-only"), true);
        jdbc = new JdbcTemplate(source);
        schema = "sprint2_" + UUID.randomUUID().toString().replace("-", "");
        jdbc.execute("CREATE SCHEMA " + schema);
        jdbc.execute("SET search_path TO " + schema);
        jdbc.execute("CREATE TABLE users (id BIGINT PRIMARY KEY, username VARCHAR(100) NOT NULL)");
        jdbc.update("INSERT INTO users VALUES (7, 'admin'), (8, 'reviewer')");
        // Run the actual team SQL, including PL/pgSQL functions, in this disposable schema only.
        jdbc.execute(Files.readString(Path.of("../database/sprint2_chart_of_accounts.sql")));
        transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
        UserRepository users = mock(UserRepository.class);
        User admin = new User();
        admin.setId(7L);
        User reviewer = new User();
        reviewer.setId(8L);
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(users.findByUsername("reviewer")).thenReturn(Optional.of(reviewer));
        service = new AccountService(jdbc, users);
    }

    @AfterEach
    void cleanupDisposableSchema() {
        if (source != null) {
            try {
                // End any failed SQL transaction before removing only this test's generated schema.
                jdbc.execute("ROLLBACK");
                if (schema != null) {
                    jdbc.execute("DROP SCHEMA " + schema + " CASCADE");
                }
            } finally {
                source.destroy();
            }
        }
    }

    private AccountRequest account(String name, int number, String balance) {
        AccountRequest request = new AccountRequest();
        request.setAccountName(name);
        request.setAccountNumber((long) number * 10_000_000L);
        request.setAccountDescription("Isolated test account");
        request.setCategoryId(jdbc.queryForObject(
            "SELECT id FROM account_categories WHERE category_name = 'Asset'", Short.class));
        request.setSubcategoryId(jdbc.queryForObject(
            "SELECT id FROM account_subcategories WHERE subcategory_name = 'Current Assets'", Short.class));
        request.setDisplayOrder(number);
        request.setInitialBalance(new BigDecimal(balance));
        return request;
    }

    private AccountResponse create(AccountRequest request) {
        return transaction.execute(status -> service.createAccount(request, "admin"));
    }

    @Test
    void lifecycleProducesUniqueEventsExactSnapshotsAndActors() {
        AccountRequest request = account("Cash", 100, "0.00");
        AccountResponse created = create(request);
        assertThat(created.balance()).isEqualByComparingTo("0.00");
        request.setAccountDescription("Changed description");
        transaction.execute(status -> service.updateAccount(created.accountId(), request, "reviewer"));
        AccountResponse inactive = transaction.execute(status -> service.deactivateAccount(created.accountId(), "admin"));
        assertThat(inactive.active()).isFalse();
        assertThat(inactive.deactivatedAt()).isNotNull();
        assertThat(inactive.deactivatedByUserId()).isEqualTo(7L);
        AccountResponse active = transaction.execute(status -> service.reactivateAccount(created.accountId(), "reviewer"));
        assertThat(active.active()).isTrue();
        assertThat(active.deactivatedAt()).isNull();
        assertThat(active.deactivatedByUserId()).isNull();
        var events = service.getAccountEvents(created.accountId());
        assertThat(events).extracting(e -> e.eventType())
            .containsExactly("REACTIVATE", "DEACTIVATE", "UPDATE", "CREATE");
        assertThat(events).extracting(e -> e.eventId()).doesNotHaveDuplicates();
        assertThat(events).allSatisfy(e -> assertThat(e.changedAt()).isNotNull());
        assertThat(events).extracting(e -> e.changedByUserId()).containsExactly(8L, 7L, 8L, 7L);
        assertThat(events.getLast().beforeData()).isNull();
        assertThat(jdbc.queryForObject("""
            SELECT count(*) FROM (
                SELECT before_data, lag(after_data) OVER (ORDER BY event_id) AS previous_after
                FROM account_event_log WHERE account_id = ?
            ) chain WHERE before_data = previous_after
            """, Integer.class, created.accountId())).isEqualTo(3);
        assertThat(jdbc.queryForObject("""
            SELECT e.after_data = to_jsonb(a)
            FROM account_event_log e JOIN accounts a ON a.id = e.account_id
            WHERE e.account_id = ? AND e.event_type = 'REACTIVATE'
            """, Boolean.class, created.accountId())).isTrue();
        assertThat(jdbc.queryForObject("""
            SELECT count(*) FROM account_event_log
            WHERE event_type = 'UPDATE'
              AND before_data ->> 'account_description' = 'Isolated test account'
              AND after_data ->> 'account_description' = 'Changed description'
            """, Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
            SELECT count(*) FROM account_event_log
            WHERE event_type = 'DEACTIVATE'
              AND (before_data ->> 'active')::boolean = true
              AND (after_data ->> 'active')::boolean = false
              AND after_data ->> 'deactivated_at' IS NOT NULL
              AND (after_data ->> 'deactivated_by_user_id')::bigint = 7
            """, Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
            SELECT count(*) FROM account_event_log
            WHERE event_type = 'CREATE' AND before_data IS NULL
              AND after_data ->> 'account_name' = 'Cash'
            """, Integer.class)).isEqualTo(1);
    }

    @Test
    void databaseRejectsDuplicatesOnCreateAndUpdateWithoutExtraEvents() {
        AccountRequest cash = account("Cash", 100, "0");
        AccountResponse created = create(cash);
        assertThatThrownBy(() -> create(account(" cash ", 101, "0")))
            .hasMessage("An account with this account name already exists.");
        assertThatThrownBy(() -> create(account("Bank", 100, "0")))
            .hasMessage("An account with this account number already exists.");
        AccountRequest bank = account("Bank", 101, "0");
        AccountResponse second = create(bank);
        bank.setAccountName("CASH");
        assertThatThrownBy(() -> transaction.execute(status -> service.updateAccount(second.accountId(), bank, "admin")))
            .hasMessage("An account with this account name already exists.");
        bank.setAccountName("Bank");
        bank.setAccountNumber(1000000000L);
        assertThatThrownBy(() -> transaction.execute(status -> service.updateAccount(second.accountId(), bank, "admin")))
            .hasMessage("An account with this account number already exists.");
        transaction.execute(status -> service.updateAccount(created.accountId(), cash, "admin"));
        assertThat(service.getAccountEvents(second.accountId())).hasSize(1);
        assertThat(service.getAccountEvents(created.accountId())).hasSize(2);
    }

    @Test
    void positiveBalanceCannotDeactivateAndFailedTransactionsLeaveNoAuditEvent() {
        AccountResponse account = create(account("Cash", 100, "10.01"));
        assertThatThrownBy(() -> transaction.execute(status -> service.deactivateAccount(account.accountId(), "admin")))
            .hasMessageContaining("balance is greater than zero");
        assertThat(service.getAccountById(account.accountId()).active()).isTrue();
        assertThat(service.getAccountEvents(account.accountId())).hasSize(1);
        assertThatThrownBy(() -> transaction.execute(status -> {
            service.createAccount(account("Rolled back", 101, "0"), "admin");
            throw new IllegalStateException("Force rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(service.getAccounts("Rolled back", null, null, null, null, null)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account_event_log", Integer.class)).isEqualTo(1);
    }

    @Test
    void filtersAreInclusiveAndMoneyPersistsWithoutRounding() {
        create(account("Cash", 100, "1.230"));
        create(account("Bank", 101, "2.34"));
        assertThat(service.getAccounts("cash", "asset", "current assets", true,
            new BigDecimal("1.23"), new BigDecimal("1.23")))
            .singleElement().satisfies(a -> assertThat(a.balance()).isEqualByComparingTo("1.23"));
        assertThat(service.getAccounts("101", null, null, null, null, null))
            .singleElement().satisfies(a -> assertThat(a.accountName()).isEqualTo("Bank"));
        assertThat(service.getAccounts(null, null, null, false, null, null)).isEmpty();
        assertThat(service.getAccounts("' OR 1=1 --", null, null, null, null, null)).isEmpty();
    }

    @Test
    void individualFiltersBlankQueriesAndDisplayOrderingUseStoredValues() {
        AccountRequest cash = account("Cash", 100, "0");
        cash.setDisplayOrder(2);
        create(cash);
        AccountRequest bank = account("Bank", 101, "10.50");
        bank.setDisplayOrder(1);
        create(bank);
        AccountRequest equipment = account("Equipment", 102, "20.50");
        equipment.setSubcategoryId(jdbc.queryForObject(
            "SELECT id FROM account_subcategories WHERE subcategory_name = 'Non-Current Assets'", Short.class));
        equipment.setDisplayOrder(1);
        create(equipment);
        assertThat(service.getAccounts(" ", " ", " ", null, null, null))
            .extracting(AccountResponse::accountNumber).containsExactly(1010000000L, 1020000000L, 1000000000L);
        assertThat(service.getAccounts("CASH", null, null, null, null, null)).hasSize(1);
        assertThat(service.getAccounts(null, "asset", null, null, null, null)).hasSize(3);
        assertThat(service.getAccounts(null, null, "current assets", null, null, null)).hasSize(2);
        assertThat(service.getAccounts(null, null, null, true, null, null)).hasSize(3);
        assertThat(service.getAccounts(null, null, null, null, new BigDecimal("10.50"), null)).hasSize(2);
        assertThat(service.getAccounts(null, null, null, null, null, new BigDecimal("10.50"))).hasSize(2);
        assertThat(service.getAccounts(null, "liability", null, null, null, null)).isEmpty();
    }

    @Test
    void categoryLookupAndRelationshipChecksRejectInvalidReferencesWithoutEvents() {
        AccountRequest request = account("Cash", 100, "0");
        assertThat(service.getCategories()).hasSize(5);
        assertThat(service.getSubcategories(null)).hasSize(7);
        assertThat(service.getSubcategories(request.getCategoryId())).hasSize(2);
        assertThat(service.getSubcategories((short) 999)).isEmpty();
        request.setSubcategoryId(jdbc.queryForObject(
            "SELECT id FROM account_subcategories WHERE subcategory_name = 'Operating Expense'", Short.class));
        assertThatThrownBy(() -> create(request)).hasMessageContaining("subcategory does not belong");
        request.setSubcategoryId((short) 999);
        assertThatThrownBy(() -> create(request)).hasMessageContaining("subcategory does not belong");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account_event_log", Integer.class)).isZero();
        AccountResponse valid = create(account("Cash", 100, "0"));
        assertThat(valid.normalSide()).isEqualTo("DEBIT");
        assertThat(valid.statement()).isEqualTo("BS");
        Short expenseId = jdbc.queryForObject(
            "SELECT id FROM account_subcategories WHERE subcategory_name = 'Operating Expense'", Short.class);
        assertThatThrownBy(() -> transaction.execute(status -> jdbc.update(
            "UPDATE accounts SET subcategory_id = ? WHERE id = ?", expenseId, valid.accountId())))
            .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(service.getAccountEvents(valid.accountId())).hasSize(1);
    }

    @Test
    void monetaryFieldsPersistExactlyAtSchemaBoundariesOnCreateAndUpdate() {
        AccountRequest request = account("Cash", 100, "9999999999999.99");
        request.setDebit(new BigDecimal("9999999999999.99"));
        request.setCredit(new BigDecimal("0.01"));
        request.setBalance(new BigDecimal("-9999999999999.99"));
        AccountResponse created = create(request);
        assertThat(created.initialBalance()).isEqualByComparingTo("9999999999999.99");
        assertThat(created.debit()).isEqualByComparingTo("9999999999999.99");
        assertThat(created.credit()).isEqualByComparingTo("0.01");
        assertThat(created.balance()).isEqualByComparingTo("-9999999999999.99");
        request.setInitialBalance(new BigDecimal("0.100"));
        request.setDebit(new BigDecimal("0.20"));
        request.setCredit(new BigDecimal("0.30"));
        request.setBalance(new BigDecimal("0.30"));
        AccountResponse updated = transaction.execute(status -> service.updateAccount(created.accountId(), request, "admin"));
        assertThat(updated.initialBalance()).isEqualByComparingTo("0.10");
        assertThat(updated.debit()).isEqualByComparingTo("0.20");
        assertThat(updated.credit()).isEqualByComparingTo("0.30");
        assertThat(updated.balance()).isEqualByComparingTo("0.30");
    }

    @Test
    void historyIsAccountScopedAndMissingAccountsFailWithoutWrites() {
        AccountResponse cash = create(account("Cash", 100, "0"));
        AccountResponse bank = create(account("Bank", 101, "0"));
        assertThat(service.getAccountEvents(cash.accountId())).singleElement().satisfies(event -> {
            assertThat(event.accountId()).isEqualTo(cash.accountId());
            assertThat(event.changedByUsername()).isEqualTo("admin");
            assertThat(event.afterData()).contains("Cash");
        });
        assertThat(service.getAccountEvents(bank.accountId())).singleElement()
            .satisfies(event -> assertThat(event.accountId()).isEqualTo(bank.accountId()));
        assertThatThrownBy(() -> service.getAccountEvents(999L)).hasMessage("Account not found.");
        assertThatThrownBy(() -> transaction.execute(status -> service.updateAccount(999L,
            account("Unknown", 102, "0"), "admin"))).hasMessage("Account not found.");
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT event_id) FROM account_event_log", Integer.class))
            .isEqualTo(2);
    }

    @Test
    void realControllerAndPostgresPreserveApiFieldsAndStateTransitions() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new AccountController(service))
            .setControllerAdvice(new AccountExceptionHandler(), new GlobalExceptionHandler()).build();
        var actor = new TestingAuthenticationToken("admin", null, "ROLE_ADMIN");
        String body = JsonMapper.builder().build().writeValueAsString(account("Cash", 100, "0"));
        String response = mvc.perform(post("/api/accounts").principal(actor)
            .contentType("application/json").content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.accountName").value("Cash"))
            .andExpect(jsonPath("$.accountNumber").value(1000000000L))
            .andExpect(jsonPath("$.createdByUsername").value("admin"))
            .andReturn().getResponse().getContentAsString();
        long id = JsonMapper.builder().build().readTree(response).get("accountId").asLong();
        mvc.perform(get("/api/accounts/" + id)).andExpect(status().isOk())
            .andExpect(jsonPath("$.category").value("Asset"))
            .andExpect(jsonPath("$.balance").value(0.00));
        mvc.perform(put("/api/accounts/" + id).principal(actor).contentType("application/json")
            .content(body.replace("Isolated test account", "Updated through HTTP")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.accountDescription").value("Updated through HTTP"));
        mvc.perform(put("/api/accounts/" + id + "/deactivate").principal(actor))
            .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        mvc.perform(put("/api/accounts/" + id + "/reactivate").principal(actor))
            .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        mvc.perform(get("/api/accounts/" + id + "/events")).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(4))
            .andExpect(jsonPath("$[0].eventType").value("REACTIVATE"))
            .andExpect(jsonPath("$[0].afterData").isString());
        mvc.perform(delete("/api/accounts/" + id)).andExpect(status().isMethodNotAllowed());
    }

    @ParameterizedTest
    @CsvSource({"Liability,Current Liabilities,BS", "Revenue,Operating Revenue,IS"})
    void creditCategoryDefaultsAndExplicitNormalSideAreNormalized(String category, String subcategory, String statement) {
        AccountRequest request = account("Credit account", category.equals("Liability") ? 200 : 400, "0");
        request.setCategoryId(jdbc.queryForObject(
            "SELECT id FROM account_categories WHERE category_name = ?", Short.class, category));
        request.setSubcategoryId(jdbc.queryForObject(
            "SELECT id FROM account_subcategories WHERE subcategory_name = ?", Short.class, subcategory));
        AccountResponse created = create(request);
        assertThat(created.normalSide()).isEqualTo("CREDIT");
        assertThat(created.statement()).isEqualTo(statement);
        request.setNormalSide(" credit ");
        request.setStatement(" " + statement.toLowerCase(java.util.Locale.ROOT) + " ");
        AccountResponse updated = transaction.execute(status -> service.updateAccount(created.accountId(), request, "admin"));
        assertThat(updated.normalSide()).isEqualTo("CREDIT");
        assertThat(updated.statement()).isEqualTo(statement);
        request.setNormalSide(" ");
        request.setStatement(" ");
        AccountResponse fallback = transaction.execute(status -> service.updateAccount(created.accountId(), request, "admin"));
        assertThat(fallback.normalSide()).isEqualTo("CREDIT");
        assertThat(fallback.statement()).isEqualTo(statement);
    }

    @ParameterizedTest
    @CsvSource({"name,150,a", "description,1000,a", "comment,2000,a",
        "name,150,😀", "description,1000,😀", "comment,2000,😀"})
    void schemaLengthBoundariesPersistAndOverflowIsRejected(String field, int limit, String character) {
        AccountRequest request = account("Cash", 100, "0");
        String boundary = character.repeat(limit);
        setText(request, field, boundary);
        AccountResponse created = create(request);
        assertThat(switch (field) {
            case "name" -> created.accountName();
            case "description" -> created.accountDescription();
            case "comment" -> created.comment();
            default -> throw new AssertionError(field);
        }).isEqualTo(boundary);
        setText(request, field, boundary + character);
        assertThatThrownBy(() -> create(request)).hasMessageContaining("at most " + limit);
        assertThatThrownBy(() -> transaction.execute(status -> service.updateAccount(created.accountId(), request, "admin")))
            .hasMessageContaining("at most " + limit);
        assertThat(service.getAccountEvents(created.accountId())).hasSize(1);
    }

    private void setText(AccountRequest request, String field, String value) {
        switch (field) {
            case "name" -> request.setAccountName(value);
            case "description" -> request.setAccountDescription(value);
            case "comment" -> request.setComment(value);
            default -> throw new AssertionError(field);
        }
    }

    @ParameterizedTest
    @CsvSource({"account_number,0", "account_number,-1", "display_order,0", "display_order,-1",
        "debit,-0.01", "credit,-0.01"})
    void actualDatabaseConstraintsRejectInvalidValuesWithoutAuditChanges(String field, String value) {
        AccountResponse created = create(account("Cash", 100, "0"));
        // Column names come only from the fixed test allowlist; values remain bound parameters.
        assertThat(java.util.Set.of("account_number", "display_order", "debit", "credit")).contains(field);
        assertThatThrownBy(() -> transaction.execute(status -> jdbc.update(
            "UPDATE accounts SET " + field + " = ? WHERE id = ?", new BigDecimal(value), created.accountId())))
            .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(service.getAccountEvents(created.accountId())).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({"0,1", "-1,1", "1,0", "1,-1", "999,1", "1,999"})
    void invalidCategoryIdentifiersCannotCreateAccounts(short category, short subcategory) {
        AccountRequest request = account("Cash", 100, "0");
        request.setCategoryId(category);
        request.setSubcategoryId(subcategory);
        assertThatThrownBy(() -> create(request)).hasMessageContaining("subcategory does not belong");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM accounts", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account_event_log", Integer.class)).isZero();
    }

    @Test
    void auditHistoryUsesEventIdAsTiebreakerForIdenticalTimestamps() {
        AccountRequest request = account("Cash", 100, "0");
        AccountResponse created = create(request);
        transaction.executeWithoutResult(status -> {
            request.setAccountDescription("First change");
            service.updateAccount(created.accountId(), request, "admin");
            request.setAccountDescription("Second change");
            service.updateAccount(created.accountId(), request, "reviewer");
        });
        var history = service.getAccountEvents(created.accountId());
        assertThat(history).hasSize(3);
        assertThat(history.get(0).changedAt()).isEqualTo(history.get(1).changedAt());
        assertThat(history.get(0).eventId()).isGreaterThan(history.get(1).eventId());
        assertThat(history.get(0).afterData()).contains("Second change");
        assertThat(history.get(1).afterData()).contains("First change");
        assertThat(history.get(0).changedByUserId()).isEqualTo(8L);
    }

    @Test
    void lookupEndpointsPreserveCategorySubcategoryAndFilteredAccountResponses() throws Exception {
        AccountRequest request = account("Cash", 100, "0");
        AccountResponse created = create(request);
        var mvc = MockMvcBuilders.standaloneSetup(new AccountController(service))
            .setControllerAdvice(new AccountExceptionHandler(), new GlobalExceptionHandler()).build();
        mvc.perform(get("/api/accounts/categories")).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(5))
            .andExpect(jsonPath("$[0].category_name").value("Asset"))
            .andExpect(jsonPath("$[0].default_normal_side").value("DEBIT"))
            .andExpect(jsonPath("$[0].number_range_start").value(org.hamcrest.Matchers.nullValue()));
        mvc.perform(get("/api/accounts/subcategories")).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(7));
        mvc.perform(get("/api/accounts/subcategories").param("categoryId", request.getCategoryId().toString()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].category_name").value("Asset"))
            .andExpect(jsonPath("$[0].subcategory_name").value("Current Assets"));
        mvc.perform(get("/api/accounts").param("q", "cash").param("category", "asset")
            .param("subcategory", "current assets").param("active", "true")
            .param("minBalance", "0.00").param("maxBalance", "0.00"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].accountId").value(created.accountId().intValue()))
            .andExpect(jsonPath("$[0].accountName").value("Cash"))
            .andExpect(jsonPath("$[0].subcategory").value("Current Assets"));
        mvc.perform(get("/api/accounts/subcategories").param("categoryId", "999"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void realDuplicateAndMissingAccountFailuresUseApprovedStatuses() throws Exception {
        AccountResponse cash = create(account("Cash", 100, "0"));
        AccountResponse bank = create(account("Bank", 101, "0"));
        var mvc = MockMvcBuilders.standaloneSetup(new AccountController(service))
            .setControllerAdvice(new AccountExceptionHandler(), new GlobalExceptionHandler()).build();
        var actor = new TestingAuthenticationToken("admin", null, "ROLE_ADMIN");
        var mapper = JsonMapper.builder().build();
        for (boolean duplicateName : java.util.List.of(true, false)) {
            AccountRequest duplicate = account(duplicateName ? " cash " : "Other", duplicateName ? 102 : 100, "0");
            String message = "An account with this account " + (duplicateName ? "name" : "number") + " already exists.";
            mvc.perform(post("/api/accounts").principal(actor).contentType("application/json")
                .content(mapper.writeValueAsString(duplicate)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value(message))
                .andExpect(jsonPath("$.length()").value(1));
            mvc.perform(put("/api/accounts/" + bank.accountId()).principal(actor).contentType("application/json")
                .content(mapper.writeValueAsString(duplicate)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value(message))
                .andExpect(jsonPath("$.length()").value(1));
        }
        mvc.perform(get("/api/accounts/999")).andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error").value("Account not found."));
        mvc.perform(get("/api/accounts/999/events")).andExpect(status().isNotFound());
        mvc.perform(put("/api/accounts/999").principal(actor).contentType("application/json")
            .content(mapper.writeValueAsString(account("Missing", 102, "0"))))
            .andExpect(status().isNotFound());
        mvc.perform(put("/api/accounts/999/deactivate").principal(actor)).andExpect(status().isNotFound());
        mvc.perform(put("/api/accounts/999/reactivate").principal(actor)).andExpect(status().isNotFound());
        assertThat(service.getAccountEvents(cash.accountId())).hasSize(1);
        assertThat(service.getAccountEvents(bank.accountId())).hasSize(1);
    }

    @Test
    void unexpectedRealDatabaseFailureReturnsSafe500WithoutPartialAccountOrAuditRows() throws Exception {
        UserRepository staleUsers = mock(UserRepository.class);
        User staleUser = new User();
        staleUser.setId(999L);
        // Simulate a user removed after lookup, without deleting any fixture record.
        when(staleUsers.findByUsername("admin")).thenReturn(Optional.of(staleUser));
        AccountService failingService = new AccountService(jdbc, staleUsers);
        var mvc = MockMvcBuilders.standaloneSetup(new AccountController(failingService))
            .setControllerAdvice(new AccountExceptionHandler(), new GlobalExceptionHandler()).build();
        var actor = new TestingAuthenticationToken("admin", null, "ROLE_ADMIN");
        mvc.perform(post("/api/accounts").principal(actor).contentType("application/json")
            .content(JsonMapper.builder().build().writeValueAsString(account("Cash", 100, "0"))))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.error").value("Unable to save the account."))
            .andExpect(jsonPath("$.length()").value(1));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM accounts", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account_event_log", Integer.class)).isZero();
    }

    @Test
    void removedSubcategoryIsRejectedAndFixtureRemovalIsRolledBack() {
        AccountRequest request = account("Cash", 100, "0");
        transaction.executeWithoutResult(status -> {
            // Simulate a reference disappearing only in this disposable schema/transaction.
            jdbc.update("DELETE FROM account_subcategories WHERE id = ?", request.getSubcategoryId());
            assertThatThrownBy(() -> service.createAccount(request, "admin"))
                .hasMessage("The selected subcategory does not belong to the selected category.");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM accounts", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM account_event_log", Integer.class)).isZero();
            status.setRollbackOnly();
        });
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account_subcategories WHERE id = ?",
            Integer.class, request.getSubcategoryId())).isEqualTo(1);
        assertThat(create(request).subcategoryId()).isEqualTo(request.getSubcategoryId());
    }

    private void selectCategory(AccountRequest request, String category) {
        request.setCategoryId(jdbc.queryForObject(
            "SELECT id FROM account_categories WHERE category_name = ?", Short.class, category));
        request.setSubcategoryId(jdbc.queryForObject(
            "SELECT min(id) FROM account_subcategories WHERE category_id = ?", Short.class, request.getCategoryId()));
    }

    @ParameterizedTest
    @CsvSource({"Asset,1", "Liability,2", "Equity,3", "Revenue,4", "Expense,5"})
    void prefixRulesCoverThreeDigitCreateUpdateAndCategoryMismatch(String category, int prefix) throws Exception {
        AccountRequest request = account("Prefix test", prefix * 100 + 17, "0");
        selectCategory(request, category);
        AccountResponse created = create(request);
        request.setAccountNumber((long) (prefix * 100 + 23) * 10_000_000L);
        transaction.execute(status -> service.updateAccount(created.accountId(), request, "admin"));
        int eventCount = jdbc.queryForObject("SELECT count(*) FROM account_event_log", Integer.class);
        request.setAccountNumber((long) (prefix == 1 ? 2 : 1) * 1_000_000_000L);
        var mvc = MockMvcBuilders.standaloneSetup(new AccountController(service))
            .setControllerAdvice(new AccountExceptionHandler(), new GlobalExceptionHandler()).build();
        String json = JsonMapper.builder().build().writeValueAsString(request);
        mvc.perform(post("/api/accounts").principal(new TestingAuthenticationToken("admin", null))
                .contentType("application/json").content(json))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("Account number must start with " + prefix + " for " + category + " accounts."));
        mvc.perform(put("/api/accounts/" + created.accountId())
                .principal(new TestingAuthenticationToken("admin", null)).contentType("application/json").content(json))
            .andExpect(status().isBadRequest());
        assertThat(service.getAccountById(created.accountId()).accountNumber()).isEqualTo(prefix * 100 + 23);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM accounts", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account_event_log", Integer.class)).isEqualTo(eventCount);
    }

    @Test
    void groupsCategoriesBeforePerCategoryOrderAndPreservesFilters() {
        String[] categories = {"Asset", "Liability", "Equity", "Revenue", "Expense"};
        for (int i = 4; i >= 0; i--) {
            AccountRequest second = account(categories[i] + " second", (i + 1) * 100, "0");
            selectCategory(second, categories[i]);
            second.setDisplayOrder(2);
            create(second);
            AccountRequest first = account(categories[i] + " first", (i + 1) * 100 + 17, "0");
            selectCategory(first, categories[i]);
            first.setDisplayOrder(1);
            create(first);
        }
        assertThat(service.getAccounts(null, null, null, null, null, null))
            .extracting(AccountResponse::accountNumber)
            .containsExactly(1170000000L, 1000000000L, 2170000000L, 2000000000L, 3170000000L, 3000000000L, 4170000000L, 4000000000L, 5170000000L, 5000000000L);
        assertThat(service.getAccounts(null, "asset", null, true, null, null))
            .extracting(AccountResponse::accountNumber).containsExactly(1170000000L, 1000000000L);
        assertThat(service.getAccounts("first", null, null, null, null, null))
            .extracting(AccountResponse::accountNumber).containsExactly(1170000000L, 2170000000L, 3170000000L, 4170000000L, 5170000000L);
    }

    @Test
    void categoryChangeRequiresMatchingNumberAndLeavesNoPartialWriteOnFailure() {
        AccountRequest request = account("Category change", 117, "0");
        AccountResponse created = create(request);
        selectCategory(request, "Expense");
        assertThatThrownBy(() -> transaction.execute(status ->
            service.updateAccount(created.accountId(), request, "admin")))
            .hasMessage("Account number must start with 5 for Expense accounts.");
        assertThat(service.getAccountById(created.accountId()).category()).isEqualTo("Asset");
        assertThat(service.getAccountEvents(created.accountId())).hasSize(1);
        request.setAccountNumber(5170000000L);
        AccountResponse updated = transaction.execute(status ->
            service.updateAccount(created.accountId(), request, "admin"));
        assertThat(updated.category()).isEqualTo("Expense");
        assertThat(updated.accountNumber()).isEqualTo(517);
        assertThat(service.getAccountEvents(created.accountId())).hasSize(2);
    }

    @Test
    void allRequiredAccountsCanBeAddedIndividuallyThroughApiWithoutAutomaticProvisioning() throws Exception {
        // Three-digit fixture numbers follow the current category prefix rule.
        String[][] names = {
            {"Cash", "Accounts Receivable", "Prepaid Rent", "Prepaid Insurance", "Supplies",
                "Office Equipment", "Accumulated Depreciation, Equipment"},
            {"Accounts Payable", "Salaries Payable", "Unearned Revenue"},
            {"Contributed Capital", "Retained Earnings", "Dividends Declared"},
            {"Service Revenue"},
            {"Insurance Expense", "Depreciation Expense", "Rent Expense", "Supplies Expense",
                "Salaries Expense", "Telephone Expense", "Utilities Expense", "Advertising Expense"}
        };
        String[] categories = {"Asset", "Liability", "Equity", "Revenue", "Expense"};
        var mvc = MockMvcBuilders.standaloneSetup(new AccountController(service))
            .setControllerAdvice(new AccountExceptionHandler(), new GlobalExceptionHandler()).build();
        var actor = new TestingAuthenticationToken("admin", null, "ROLE_ADMIN");
        mvc.perform(get("/api/accounts")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        assertThat(service.getCategories()).hasSize(5);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM accounts", Integer.class)).isZero();
        for (int category = 0; category < categories.length; category++) {
            for (int order = 0; order < names[category].length; order++) {
                AccountRequest request = account(names[category][order], (category + 1) * 100 + order * 10, "0");
                selectCategory(request, categories[category]);
                // Non-asset positions are fixture inputs, not an enforced professor policy.
                request.setDisplayOrder(order + 1);
                mvc.perform(post("/api/accounts").principal(actor).contentType("application/json")
                        .content(JsonMapper.builder().build().writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.accountName").value(names[category][order]))
                    .andExpect(jsonPath("$.category").value(categories[category]))
                    .andExpect(jsonPath("$.createdByUsername").value("admin"));
            }
            var stored = service.getAccounts(null, categories[category], null, null, null, null);
            assertThat(stored).extracting(AccountResponse::accountName).containsExactly(names[category]);
            for (int n = 1; n < stored.size(); n++) {
                assertThat(stored.get(n).accountNumber() - stored.get(n - 1).accountNumber()).isEqualTo(10);
            }
            for (var entry : stored) {
                assertThat(service.getAccountEvents(entry.accountId())).singleElement().satisfies(event -> {
                    assertThat(event.eventType()).isEqualTo("CREATE");
                    assertThat(event.changedByUsername()).isEqualTo("admin");
                    assertThat(event.afterData()).contains(entry.accountName());
                });
            }
        }
        assertThat(service.getAccounts(null, null, null, null, null, null)).hasSize(22);
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT event_id) FROM account_event_log", Integer.class)).isEqualTo(22);
    }

}
