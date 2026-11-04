package com.bigbuckz.service;

import com.bigbuckz.dto.AccountEventResponse;
import com.bigbuckz.dto.AccountRequest;
import com.bigbuckz.dto.AccountResponse;
import com.bigbuckz.exception.AccountOperationException;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class AccountService {

    private static final Logger logger = LoggerFactory.getLogger(AccountService.class);

    private final JdbcTemplate jdbcTemplate;
    private final UserRepository userRepository;

    public AccountService(
        JdbcTemplate jdbcTemplate,
        UserRepository userRepository
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.userRepository = userRepository;
    }

    public List<AccountResponse> getAccounts(
        String query,
        String category,
        String subcategory,
        Boolean active,
        BigDecimal minBalance,
        BigDecimal maxBalance
    ) {
        StringBuilder sql = new StringBuilder("""
            SELECT
                v.*,
                a.category_id,
                a.subcategory_id
            FROM v_chart_of_accounts v
            JOIN accounts a
                ON a.id = v.account_id
            WHERE 1 = 1
            """);

        List<Object> params = new ArrayList<>();

        if (query != null && !query.isBlank()) {
            sql.append("""
                AND (
                    LOWER(v.account_name) LIKE LOWER(?)
                    OR CAST(v.account_number AS TEXT) LIKE ?
                )
                """);
            String search = "%" + query.trim() + "%";
            params.add(search);
            params.add(search);
        }

        if (category != null && !category.isBlank()) {
            sql.append("AND LOWER(v.category) = LOWER(?) ");
            params.add(category.trim());
        }

        if (subcategory != null && !subcategory.isBlank()) {
            sql.append("AND LOWER(v.subcategory) = LOWER(?) ");
            params.add(subcategory.trim());
        }

        if (active != null) {
            sql.append("AND v.active = ? ");
            params.add(active);
        }

        if (minBalance != null) {
            sql.append("AND v.balance >= ? ");
            params.add(minBalance);
        }

        if (maxBalance != null) {
            sql.append("AND v.balance <= ? ");
            params.add(maxBalance);
        }

        sql.append("""
            ORDER BY CASE v.category
                WHEN 'Asset' THEN 1 WHEN 'Liability' THEN 2 WHEN 'Equity' THEN 3
                WHEN 'Revenue' THEN 4 WHEN 'Expense' THEN 5 ELSE 6 END,
                v.display_order, v.account_number
            """);

        return jdbcTemplate.query(
            sql.toString(),
            this::mapAccount,
            params.toArray()
        );
    }

    public AccountResponse getAccountById(Long id) {
        List<AccountResponse> rows = jdbcTemplate.query(
            """
            SELECT
                v.*,
                a.category_id,
                a.subcategory_id
            FROM v_chart_of_accounts v
            JOIN accounts a
                ON a.id = v.account_id
            WHERE v.account_id = ?
            """,
            this::mapAccount,
            id
        );

        if (rows.isEmpty()) {
            throw new AccountOperationException(HttpStatus.NOT_FOUND, "Account not found.");
        }

        return rows.getFirst();
    }

    public List<Map<String, Object>> getCategories() {
        return jdbcTemplate.queryForList(
            """
            SELECT
                id,
                category_name,
                default_normal_side,
                default_statement,
                number_range_start,
                number_range_end
            FROM account_categories
            ORDER BY id
            """
        );
    }

    public List<Map<String, Object>> getSubcategories(Short categoryId) {
        if (categoryId == null) {
            return jdbcTemplate.queryForList(
                """
                SELECT
                    s.id,
                    s.category_id,
                    c.category_name,
                    s.subcategory_name
                FROM account_subcategories s
                JOIN account_categories c
                    ON c.id = s.category_id
                ORDER BY c.category_name, s.subcategory_name
                """
            );
        }

        return jdbcTemplate.queryForList(
            """
            SELECT
                s.id,
                s.category_id,
                c.category_name,
                s.subcategory_name
            FROM account_subcategories s
            JOIN account_categories c
                ON c.id = s.category_id
            WHERE s.category_id = ?
            ORDER BY s.subcategory_name
            """,
            categoryId
        );
    }

    public List<AccountEventResponse> getAccountEvents(Long accountId) {
        getAccountById(accountId);

        return jdbcTemplate.query(
            """
            SELECT *
            FROM v_account_event_log
            WHERE account_id = ?
            ORDER BY changed_at DESC, event_id DESC
            """,
            (rs, rowNum) -> new AccountEventResponse(
                rs.getLong("event_id"),
                rs.getLong("account_id"),
                rs.getLong("account_number"),
                rs.getString("account_name"),
                rs.getString("event_type"),
                rs.getString("before_data"),
                rs.getString("after_data"),
                rs.getLong("changed_by_user_id"),
                rs.getString("changed_by_username"),
                rs.getObject(
                    "changed_at",
                    java.time.OffsetDateTime.class
                )
            ),
            accountId
        );
    }

    @Transactional
    public AccountResponse createAccount(
        AccountRequest request,
        String username
    ) {
        User user = requireUser(username);
        validateRequest(request);

        CategoryDefaults defaults =
            getCategoryDefaults(
                request.getCategoryId(),
                request.getSubcategoryId()
            );

        validateAccountPrefix(request.getAccountNumber(), defaults.category());

        String normalSide = normalizeNormalSide(
            request.getNormalSide(),
            defaults.normalSide()
        );

        String statement = normalizeStatement(
            request.getStatement(),
            defaults.statement()
        );

        BigDecimal initialBalance =
            moneyOrZero(request.getInitialBalance());

        BigDecimal debit =
            moneyOrZero(request.getDebit());

        BigDecimal credit =
            moneyOrZero(request.getCredit());

        BigDecimal balance =
            request.getBalance() == null
                ? initialBalance
                : request.getBalance();

        try {
            Long id = jdbcTemplate.queryForObject(
                """
                INSERT INTO accounts (
                    account_name,
                    account_number,
                    account_description,
                    normal_side,
                    category_id,
                    subcategory_id,
                    initial_balance,
                    debit,
                    credit,
                    balance,
                    display_order,
                    statement,
                    comment,
                    created_by_user_id,
                    last_modified_by_user_id
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """,
                Long.class,
                request.getAccountName().trim(),
                request.getAccountNumber(),
                request.getAccountDescription().trim(),
                normalSide,
                request.getCategoryId(),
                request.getSubcategoryId(),
                initialBalance,
                debit,
                credit,
                balance,
                request.getDisplayOrder(),
                statement,
                blankToNull(request.getComment()),
                user.getId(),
                user.getId()
            );

            return getAccountById(id);
        } catch (DataAccessException ex) {
            throw translateDatabaseException(ex);
        }
    }

    @Transactional
    public AccountResponse updateAccount(
        Long id,
        AccountRequest request,
        String username
    ) {
        User user = requireUser(username);
        getAccountById(id);
        validateRequest(request);

        CategoryDefaults defaults =
            getCategoryDefaults(
                request.getCategoryId(),
                request.getSubcategoryId()
            );

        validateAccountPrefix(request.getAccountNumber(), defaults.category());

        String normalSide = normalizeNormalSide(
            request.getNormalSide(),
            defaults.normalSide()
        );

        String statement = normalizeStatement(
            request.getStatement(),
            defaults.statement()
        );

        BigDecimal initialBalance =
            moneyOrZero(request.getInitialBalance());

        BigDecimal debit =
            moneyOrZero(request.getDebit());

        BigDecimal credit =
            moneyOrZero(request.getCredit());

        BigDecimal balance =
            request.getBalance() == null
                ? initialBalance
                : request.getBalance();

        try {
            int updated = jdbcTemplate.update(
                """
                UPDATE accounts
                SET
                    account_name = ?,
                    account_number = ?,
                    account_description = ?,
                    normal_side = ?,
                    category_id = ?,
                    subcategory_id = ?,
                    initial_balance = ?,
                    debit = ?,
                    credit = ?,
                    balance = ?,
                    display_order = ?,
                    statement = ?,
                    comment = ?,
                    last_modified_by_user_id = ?
                WHERE id = ?
                """,
                request.getAccountName().trim(),
                request.getAccountNumber(),
                request.getAccountDescription().trim(),
                normalSide,
                request.getCategoryId(),
                request.getSubcategoryId(),
                initialBalance,
                debit,
                credit,
                balance,
                request.getDisplayOrder(),
                statement,
                blankToNull(request.getComment()),
                user.getId(),
                id
            );

            if (updated == 0) {
                throw new AccountOperationException(HttpStatus.NOT_FOUND, "Account not found.");
            }

            return getAccountById(id);
        } catch (DataAccessException ex) {
            throw translateDatabaseException(ex);
        }
    }

    @Transactional
    public AccountResponse deactivateAccount(
        Long id,
        String username
    ) {
        User user = requireUser(username);
        getAccountById(id);

        try {
            int updated = jdbcTemplate.update(
                """
                UPDATE accounts
                SET
                    active = FALSE,
                    last_modified_by_user_id = ?
                WHERE id = ?
                """,
                user.getId(),
                id
            );

            if (updated == 0) {
                throw new AccountOperationException(HttpStatus.NOT_FOUND, "Account not found.");
            }

            return getAccountById(id);
        } catch (DataAccessException ex) {
            throw translateDatabaseException(ex);
        }
    }

    @Transactional
    public AccountResponse reactivateAccount(
        Long id,
        String username
    ) {
        User user = requireUser(username);
        getAccountById(id);

        try {
            int updated = jdbcTemplate.update(
                """
                UPDATE accounts
                SET
                    active = TRUE,
                    last_modified_by_user_id = ?
                WHERE id = ?
                """,
                user.getId(),
                id
            );

            if (updated == 0) {
                throw new AccountOperationException(HttpStatus.NOT_FOUND, "Account not found.");
            }

            return getAccountById(id);
        } catch (DataAccessException ex) {
            throw translateDatabaseException(ex);
        }
    }

    private User requireUser(String username) {
        return userRepository.findByUsername(username)
            .orElseThrow(() ->
                new IllegalArgumentException(
                    "Authenticated user was not found."
                )
            );
    }

    private CategoryDefaults getCategoryDefaults(
        Short categoryId,
        Short subcategoryId
    ) {
        List<CategoryDefaults> rows = jdbcTemplate.query(
            """
            SELECT
                c.category_name,
                c.default_normal_side,
                c.default_statement
            FROM account_categories c
            JOIN account_subcategories s
                ON s.category_id = c.id
            WHERE c.id = ?
              AND s.id = ?
            """,
            (rs, rowNum) -> new CategoryDefaults(
                rs.getString("category_name"),
                rs.getString("default_normal_side"),
                rs.getString("default_statement")
            ),
            categoryId,
            subcategoryId
        );

        if (rows.isEmpty()) {
            throw new IllegalArgumentException(
                "The selected subcategory does not belong to the selected category."
            );
        }

        return rows.getFirst();
    }

    private void validateAccountPrefix(Long number, String category) {
        String prefix = switch (category) {
            case "Asset" -> "1";
            case "Liability" -> "2";
            case "Equity" -> "3";
            case "Revenue" -> "4";
            case "Expense" -> "5";
            default -> throw new IllegalArgumentException("Unsupported account category.");
        };
        if (number < 1_000_000_000L || number > 5_999_999_999L || number.toString().length() != 10) {
            throw new IllegalArgumentException("Account number must contain exactly ten digits (1000000000–5999999999).");
        }
        if (!number.toString().startsWith(prefix)) {
            throw new IllegalArgumentException(
                "Account number must start with " + prefix + " for " + category + " accounts."
            );
        }
    }

    private void validateRequest(AccountRequest request) {
        if (request == null) {
            throw new IllegalArgumentException(
                "Account information is required."
            );
        }

        if (request.getAccountName() == null ||
            request.getAccountName().isBlank()) {
            throw new IllegalArgumentException(
                "Account name is required."
            );
        }

        if (request.getAccountNumber() == null ||
            request.getAccountNumber() <= 0) {
            throw new IllegalArgumentException(
                "Account number must be a positive whole number."
            );
        }

        if (request.getAccountDescription() == null ||
            request.getAccountDescription().isBlank()) {
            throw new IllegalArgumentException(
                "Account description is required."
            );
        }

        if (request.getCategoryId() == null ||
            request.getSubcategoryId() == null) {
            throw new IllegalArgumentException(
                "Account category and subcategory are required."
            );
        }

        if (request.getDisplayOrder() == null ||
            request.getDisplayOrder() <= 0) {
            throw new IllegalArgumentException(
                "Account display order must be a positive whole number."
            );
        }

        validateLength(request.getAccountName(), 150, "Account name");
        validateLength(request.getAccountDescription(), 1000, "Account description");
        validateLength(request.getComment(), 2000, "Comment");
        validateMoney(request.getInitialBalance(), "Initial balance");
        validateMoney(request.getDebit(), "Debit");
        validateMoney(request.getCredit(), "Credit");
        validateMoney(request.getBalance(), "Balance");

        if (request.getDebit() != null &&
            request.getDebit().signum() < 0) {
            throw new IllegalArgumentException(
                "Debit cannot be negative."
            );
        }

        if (request.getCredit() != null &&
            request.getCredit().signum() < 0) {
            throw new IllegalArgumentException(
                "Credit cannot be negative."
            );
        }
    }

    private void validateLength(String value, int maxLength, String field) {
        if (value != null) {
            String trimmed = value.trim();
            if (trimmed.codePointCount(0, trimmed.length()) > maxLength) {
                throw new IllegalArgumentException(field + " must be at most " + maxLength + " characters.");
            }
        }
    }

    private void validateMoney(BigDecimal value, String field) {
        if (value == null) {
            return;
        }
        if (value.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(
                field + " must have at most two decimal places."
            );
        }
        if (value.abs().compareTo(new BigDecimal("9999999999999.99")) > 0) {
            throw new IllegalArgumentException(
                field + " exceeds the supported monetary range."
            );
        }
    }

    private String normalizeNormalSide(
        String requested,
        String fallback
    ) {
        String value =
            requested == null || requested.isBlank()
                ? fallback
                : requested;

        if (value == null) {
            throw new IllegalArgumentException(
                "Normal side is required."
            );
        }

        value = value.trim().toUpperCase(Locale.ROOT);

        if (!value.equals("DEBIT") &&
            !value.equals("CREDIT")) {
            throw new IllegalArgumentException(
                "Normal side must be DEBIT or CREDIT."
            );
        }

        return value;
    }

    private String normalizeStatement(
        String requested,
        String fallback
    ) {
        String value =
            requested == null || requested.isBlank()
                ? fallback
                : requested;

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                "Statement is required."
            );
        }

        value = value.trim().toUpperCase(Locale.ROOT);
        validateLength(value, 10, "Statement");
        return value;
    }

    private BigDecimal moneyOrZero(BigDecimal value) {
        return value == null
            ? BigDecimal.ZERO.setScale(2)
            : value;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank()
            ? null
            : value.trim();
    }

    private RuntimeException translateDatabaseException(
        DataAccessException ex
    ) {
        String message =
            ex.getMostSpecificCause() == null
                ? ex.getMessage()
                : ex.getMostSpecificCause().getMessage();

        String lower = message == null ? "" : message.toLowerCase(Locale.ROOT);

        if (lower.contains("uq_accounts_account_number")) {
            return new AccountOperationException(
                HttpStatus.CONFLICT, "An account with this account number already exists."
            );
        }

        if (lower.contains("uq_accounts_name_ci")) {
            return new AccountOperationException(
                HttpStatus.CONFLICT, "An account with this account name already exists."
            );
        }

        if (lower.contains(
            "account cannot be deactivated because its balance is greater than zero"
        )) {
            return new IllegalArgumentException(
                "Account cannot be deactivated because its balance is greater than zero."
            );
        }

        if (lower.contains("fk_accounts_subcategory_category")) {
            return new IllegalArgumentException(
                "The selected subcategory does not belong to the selected category."
            );
        }

        logger.error("Account save failed ({})", ex.getClass().getSimpleName());
        return new AccountOperationException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to save the account.", ex);
    }

    private AccountResponse mapAccount(
        ResultSet rs,
        int rowNum
    ) throws SQLException {
        return new AccountResponse(
            rs.getLong("account_id"),
            rs.getLong("account_number"),
            rs.getString("account_name"),
            rs.getString("account_description"),
            rs.getShort("category_id"),
            rs.getString("category"),
            rs.getShort("subcategory_id"),
            rs.getString("subcategory"),
            rs.getString("normal_side"),
            rs.getBigDecimal("initial_balance"),
            rs.getBigDecimal("debit"),
            rs.getBigDecimal("credit"),
            rs.getBigDecimal("balance"),
            rs.getInt("display_order"),
            rs.getString("statement"),
            rs.getString("comment"),
            rs.getBoolean("active"),
            rs.getObject(
                "date_added",
                java.time.OffsetDateTime.class
            ),
            rs.getObject(
                "created_at",
                java.time.OffsetDateTime.class
            ),
            rs.getObject(
                "updated_at",
                java.time.OffsetDateTime.class
            ),
            getNullableLong(rs, "created_by_user_id"),
            rs.getString("created_by_username"),
            getNullableLong(rs, "last_modified_by_user_id"),
            rs.getString("last_modified_by_username"),
            rs.getObject(
                "deactivated_at",
                java.time.OffsetDateTime.class
            ),
            getNullableLong(rs, "deactivated_by_user_id"),
            rs.getString("deactivated_by_username")
        );
    }

    private Long getNullableLong(
        ResultSet rs,
        String column
    ) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private record CategoryDefaults(
        String category,
        String normalSide,
        String statement
    ) {
    }
}
