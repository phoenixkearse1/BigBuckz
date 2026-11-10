package com.bigbuckz.service;

import com.bigbuckz.dto.AccountRequest;
import com.bigbuckz.exception.AccountOperationException;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AccountServiceTest {
    private JdbcTemplate jdbc;
    private UserRepository users;
    private AccountService service;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        users = mock(UserRepository.class);
        User user = new User();
        user.setId(7L);
        when(users.findByUsername("admin")).thenReturn(Optional.of(user));
        service = new AccountService(jdbc, users);
    }

    private AccountRequest validRequest() {
        AccountRequest request = new AccountRequest();
        request.setAccountName(" Cash ");
        request.setAccountDescription(" Operating cash ");
        request.setAccountNumber(1000000000L);
        request.setCategoryId((short) 1);
        request.setSubcategoryId((short) 1);
        request.setDisplayOrder(1);
        return request;
    }

    @Test
    void rejectsRequiredFieldsAndNonpositiveNumbersBeforeDatabaseAccess() {
        List<Consumer<AccountRequest>> invalid = List.of(
            r -> r.setAccountName(null), r -> r.setAccountName(" "),
            r -> r.setAccountDescription(null), r -> r.setAccountDescription(" "),
            r -> r.setAccountNumber(null), r -> r.setAccountNumber(0L), r -> r.setAccountNumber(-1L),
            r -> r.setCategoryId(null), r -> r.setSubcategoryId(null),
            r -> r.setDisplayOrder(null), r -> r.setDisplayOrder(0), r -> r.setDisplayOrder(-1)
        );
        for (Consumer<AccountRequest> mutate : invalid) {
            AccountRequest request = validRequest();
            mutate.accept(request);
            assertThatThrownBy(() -> service.createAccount(request, "admin"))
                .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> service.createAccount(null, "admin"))
            .isInstanceOf(IllegalArgumentException.class).hasMessage("Account information is required.");
        verifyNoInteractions(jdbc);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.001", "-0.001", "10000000000000", "-10000000000000"})
    void rejectsPrecisionAndOverflowForEveryMoneyField(String value) {
        for (String field : List.of("initial", "debit", "credit", "balance")) {
            AccountRequest request = validRequest();
            setMoney(request, field, new BigDecimal(value));
            assertThatThrownBy(() -> service.createAccount(request, "admin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(value.contains("000000000000") ? "range" : "decimal places");
        }
        verifyNoInteractions(jdbc);
    }

    private void setMoney(AccountRequest request, String field, BigDecimal value) {
        switch (field) {
            case "initial" -> request.setInitialBalance(value);
            case "debit" -> request.setDebit(value);
            case "credit" -> request.setCredit(value);
            case "balance" -> request.setBalance(value);
            default -> throw new AssertionError(field);
        }
    }

    @Test
    void rejectsNegativeDebitAndCredit() {
        for (String field : List.of("debit", "credit")) {
            AccountRequest request = validRequest();
            setMoney(request, field, new BigDecimal("-0.01"));
            assertThatThrownBy(() -> service.createAccount(request, "admin"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("cannot be negative");
        }
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsSchemaLengthOverflowBeforeWriting() {
        for (Consumer<AccountRequest> mutate : List.<Consumer<AccountRequest>>of(
            r -> r.setAccountName("a".repeat(151)),
            r -> r.setAccountDescription("a".repeat(1001)),
            r -> r.setComment("a".repeat(2001))
        )) {
            AccountRequest request = validRequest();
            mutate.accept(request);
            assertThatThrownBy(() -> service.createAccount(request, "admin"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("at most");
        }
        verifyNoInteractions(jdbc);
    }

    @SuppressWarnings("unchecked")
    private void stubCategory() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getString("category_name")).thenReturn("Asset");
        when(rs.getString("default_normal_side")).thenReturn("DEBIT");
        when(rs.getString("default_statement")).thenReturn("BS");
        when(jdbc.query(contains("FROM account_categories c"), any(RowMapper.class), any(Object[].class)))
            .thenAnswer(call -> List.of(((RowMapper<?>) call.getArgument(1)).mapRow(rs, 0)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "1.2", "1.230", "9999999999999.99"})
    void createPreservesExactMoneyAndCategoryDefaults(String value) throws Exception {
        stubCategory();
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(21L);
        // The account read is independently tested; this isolates the write parameters.
        AccountService spy = spy(service);
        doReturn(null).when(spy).getAccountById(21L);
        AccountRequest request = validRequest();
        request.setInitialBalance(new BigDecimal(value));
        spy.createAccount(request, "admin");
        var args = org.mockito.ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(contains("INSERT INTO accounts"), eq(Long.class), args.capture());
        Object[] values = args.getValue();
        assertThat(values[0]).isEqualTo("Cash");
        assertThat(values[2]).isEqualTo("Operating cash");
        assertThat(values[3]).isEqualTo("DEBIT");
        assertThat(values[6]).isEqualTo(new BigDecimal(value));
        assertThat(values[7]).isEqualTo(new BigDecimal("0.00"));
        assertThat(values[8]).isEqualTo(new BigDecimal("0.00"));
        assertThat(values[9]).isEqualTo(new BigDecimal(value));
        assertThat(values[11]).isEqualTo("BS");
        assertThat(values[13]).isEqualTo(7L);
        assertThat(values[14]).isEqualTo(7L);
    }

    @ParameterizedTest
    @ValueSource(longs = {1L, 999999999L, 10000000000L, 599999999L, 6000000000L})
    void rejectsNonTenDigitAccountNumbersBeforeWriting(long accountNumber) throws Exception {
        stubCategory();
        AccountRequest request = validRequest();
        request.setAccountNumber(accountNumber);
        assertThatThrownBy(() -> service.createAccount(request, "admin"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("exactly 10 digits");
        verify(jdbc, never()).queryForObject(anyString(), eq(Long.class), any(Object[].class));
    }

    @Test
    void rejectsWrongCategoryPrefixForTenDigitAccount() throws Exception {
        stubCategory();
        AccountRequest request = validRequest();
        request.setAccountNumber(2000000000L);
        assertThatThrownBy(() -> service.createAccount(request, "admin"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("must start with 1");
        verify(jdbc, never()).queryForObject(anyString(), eq(Long.class), any(Object[].class));
    }

    @Test
    void rejectsMismatchedCategoryBeforeWriting() {
        assertThatThrownBy(() -> service.createAccount(validRequest(), "admin"))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("subcategory does not belong");
        verify(jdbc, never()).queryForObject(anyString(), eq(Long.class), any(Object[].class));
    }

    @Test
    void rejectsInvalidNormalSideAndOverlongStatement() throws Exception {
        stubCategory();
        AccountRequest request = validRequest();
        request.setNormalSide("SIDEWAYS");
        assertThatThrownBy(() -> service.createAccount(request, "admin"))
            .hasMessage("Normal side must be DEBIT or CREDIT.");
        request.setNormalSide(" debit ");
        request.setStatement("a".repeat(11));
        assertThatThrownBy(() -> service.createAccount(request, "admin"))
            .hasMessageContaining("Statement must be at most 10 characters");
    }

    @ParameterizedTest
    @CsvSource({
        "uq_accounts_account_number,An account with this account number already exists.,409",
        "uq_accounts_name_ci,An account with this account name already exists.,409",
        "fk_accounts_subcategory_category,The selected subcategory does not belong to the selected category.,400",
        "SQL private detail,Unable to save the account.,500"
    })
    void translatesCreateAndUpdateFailuresWithoutLeakingSql(String databaseMessage, String expected, int status) throws Exception {
        stubCategory();
        var failure = new DataIntegrityViolationException(databaseMessage);
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenThrow(failure);
        assertFailureStatus(catchThrowable(() -> service.createAccount(validRequest(), "admin")), expected, status);
        AccountService spy = spy(service);
        doReturn(null).when(spy).getAccountById(21L);
        when(jdbc.update(anyString(), any(Object[].class))).thenThrow(failure);
        assertFailureStatus(catchThrowable(() -> spy.updateAccount(21L, validRequest(), "admin")), expected, status);
    }

    @Test
    void deactivationUsesActorAndLeavesBalanceProtectionToDatabase() {
        AccountService spy = spy(service);
        doReturn(null).when(spy).getAccountById(21L);
        when(jdbc.update(anyString(), any(Object[].class))).thenThrow(new DataIntegrityViolationException(
            "Account cannot be deactivated because its balance is greater than zero."));
        assertThatThrownBy(() -> spy.deactivateAccount(21L, "admin"))
            .hasMessage("Account cannot be deactivated because its balance is greater than zero.");
        verify(jdbc).update(contains("active = FALSE"), eq(7L), eq(21L));
    }

    @Test
    void stateChangesUseAuthenticatedActorAndReturnRefreshedAccount() {
        AccountService spy = spy(service);
        doReturn(null).when(spy).getAccountById(21L);
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
        spy.deactivateAccount(21L, "admin");
        spy.reactivateAccount(21L, "admin");
        verify(jdbc).update(contains("active = FALSE"), eq(7L), eq(21L));
        verify(jdbc).update(contains("active = TRUE"), eq(7L), eq(21L));
        verify(spy, times(4)).getAccountById(21L);
    }

    @Test
    void invalidUpdateIsRejectedBeforeAnyWrite() {
        AccountService spy = spy(service);
        doReturn(null).when(spy).getAccountById(21L);
        List<Consumer<AccountRequest>> mutations = List.of(
            r -> r.setAccountName(" "), r -> r.setAccountNumber(0L),
            r -> r.setDisplayOrder(0), r -> r.setInitialBalance(new BigDecimal("0.001")),
            r -> r.setDebit(new BigDecimal("-0.01")), r -> r.setCredit(new BigDecimal("0.001")),
            r -> r.setBalance(new BigDecimal("10000000000000"))
        );
        for (Consumer<AccountRequest> mutate : mutations) {
            AccountRequest request = validRequest();
            mutate.accept(request);
            assertThatThrownBy(() -> spy.updateAccount(21L, request, "admin"))
                .isInstanceOf(IllegalArgumentException.class);
        }
        verifyNoInteractions(jdbc);
    }

    @Test
    void vanishedAccountsCannotBeReportedAsUpdatedOrReactivated() throws Exception {
        stubCategory();
        AccountService spy = spy(service);
        doReturn(null).when(spy).getAccountById(21L);
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(0);
        assertThatThrownBy(() -> spy.updateAccount(21L, validRequest(), "admin"))
            .hasMessage("Account not found.");
        assertThatThrownBy(() -> spy.deactivateAccount(21L, "admin"))
            .hasMessage("Account not found.");
        assertThatThrownBy(() -> spy.reactivateAccount(21L, "admin"))
            .hasMessage("Account not found.");
    }

    @Test
    void missingAccountAndUnknownActorAreRejected() {
        assertThatThrownBy(() -> service.getAccountById(999L)).hasMessage("Account not found.");
        assertThatThrownBy(() -> service.createAccount(validRequest(), "unknown"))
            .hasMessage("Authenticated user was not found.");
    }

    @Test
    void combinesFiltersWithBoundParametersAndStableOrdering() {
        service.getAccounts(" cash' OR 1=1 ", " Asset ", " Current Assets ", false,
            new BigDecimal("-10.00"), new BigDecimal("50.00"));
        var sql = org.mockito.ArgumentCaptor.forClass(String.class);
        var args = org.mockito.ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), args.capture());
        assertThat(sql.getValue()).contains("v.active = ?", "v.balance >= ?", "v.balance <= ?",
            "ORDER BY CASE v.category", "v.display_order, v.account_number").doesNotContain("OR 1=1");
        assertThat(args.getValue()).containsExactly("%cash' OR 1=1%", "%cash' OR 1=1%", "Asset",
            "Current Assets", false, new BigDecimal("-10.00"), new BigDecimal("50.00"));
    }

    @Test
    void blankSearchAddsNoFilters() {
        service.getAccounts(" ", " ", null, null, null, null);
        verify(jdbc).query(anyString(), any(RowMapper.class), eq(new Object[0]));
    }
    @Test
    void existingAccountWithNoEventsReturnsEmptyHistory() {
        AccountService spy = spy(service);
        doReturn(null).when(spy).getAccountById(21L);
        assertThat(spy.getAccountEvents(21L)).isEmpty();
        verify(jdbc).query(contains("ORDER BY changed_at DESC, event_id DESC"), any(RowMapper.class), eq(21L));
    }

    private void assertFailureStatus(Throwable failure, String message, int status) {
        assertThat(failure).hasMessage(message);
        if (status == 400) {
            assertThat(failure).isInstanceOf(IllegalArgumentException.class);
        } else {
            assertThat(failure).isInstanceOfSatisfying(AccountOperationException.class,
                ex -> assertThat(ex.getStatus().value()).isEqualTo(status));
        }
    }

    @Test
    void unexpectedDatabaseFailureWithoutMessageStillReturnsSafeServerError() throws Exception {
        stubCategory();
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class)))
            .thenThrow(new DataIntegrityViolationException(null));
        assertFailureStatus(catchThrowable(() -> service.createAccount(validRequest(), "admin")),
            "Unable to save the account.", 500);
    }

}
