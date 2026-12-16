package br.com.financial.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class FlywaySchemaAndConstraintsIntegrationTest extends AbstractIntegrationTest {

  @Test
  void shouldHaveAppliedFlywayMigrationsV1AndV2() {
    Integer appliedCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM flyway_schema_history WHERE success = true AND version IN ('1', '2')",
            Integer.class);
    assertThat(appliedCount).isEqualTo(2);
  }

  @Test
  void shouldEnforceCompanyTaxIdentifierUniquenessAndStatusCheckConstraint() {
    UUID company1 = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        company1,
        "11222333000181",
        "Company One",
        "one@example.com",
        "ACTIVE");

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    "11222333000181",
                    "Company Duplicate",
                    "dup@example.com",
                    "ACTIVE"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    "52998224725",
                    "Company Bad Status",
                    "bad@example.com",
                    "PENDING"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldEnforceOneToOneCompanyAccountAndCaseInsensitiveUniqueEmails() {
    UUID companyId = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyId,
        "11222333000181",
        "Company One",
        "one@example.com",
        "ACTIVE");

    jdbcTemplate.update(
        "INSERT INTO company_accounts (id, company_id, email, password_hash, enabled) VALUES (?, ?, ?, ?, ?)",
        UUID.randomUUID(),
        companyId,
        "Owner@One.com",
        "hashed-secret",
        true);

    // Second account for same company_id must violate 1:1 unique constraint
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO company_accounts (id, company_id, email, password_hash, enabled) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyId,
                    "second@one.com",
                    "hashed-secret",
                    true))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Different company, same email with different case must violate lower(email) unique index
    UUID company2 = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        company2,
        "52998224725",
        "Company Two",
        "two@example.com",
        "ACTIVE");

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO company_accounts (id, company_id, email, password_hash, enabled) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    company2,
                    "owner@one.com",
                    "hashed-secret",
                    true))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Case-insensitive unique email on system_admins
    jdbcTemplate.update(
        "INSERT INTO system_admins (id, name, email, password_hash, enabled) VALUES (?, ?, ?, ?, ?)",
        UUID.randomUUID(),
        "Admin 1",
        "Admin@Platform.com",
        "hashed-secret",
        true);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO system_admins (id, name, email, password_hash, enabled) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    "Admin 2",
                    "admin@platform.com",
                    "hashed-secret",
                    true))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
