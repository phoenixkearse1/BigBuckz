package com.bigbuckz.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.junit.jupiter.api.Assertions.*;

class JournalErrorRepositoryTest {
    private JdbcTemplate jdbc;
    private JournalErrorRepository repository;

    @BeforeEach void setup() {
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:h2:mem:journal_error_catalog;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));
        jdbc.execute("DROP ALL OBJECTS");
        jdbc.execute("CREATE TABLE journal_error_messages(error_code VARCHAR(50) PRIMARY KEY,message VARCHAR(500),active BOOLEAN)");
        repository = new JournalErrorRepository(jdbc);
    }

    @Test void returnsActiveMessageWithoutChangingText() {
        jdbc.update("INSERT INTO journal_error_messages VALUES(?,?,true)", "JRN002", "Debits must equal credits.");
        assertEquals("Debits must equal credits.", repository.findMessage("JRN002"));
    }

    @Test void inactiveAndMissingCodesReturnNoMessage() {
        jdbc.update("INSERT INTO journal_error_messages VALUES(?,?,false)", "JRN002", "Retired message");
        assertNull(repository.findMessage("JRN002"));
        assertNull(repository.findMessage("MISSING"));
    }

    @Test void codeIsBoundAsData() {
        jdbc.update("INSERT INTO journal_error_messages VALUES(?,?,true)", "JRN002", "Balance required");
        assertNull(repository.findMessage("' OR 1=1 --"));
    }
}
