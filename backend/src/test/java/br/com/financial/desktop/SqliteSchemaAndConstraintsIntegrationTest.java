package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.support.AbstractSqliteIntegrationTest;
import java.nio.file.Files;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class SqliteSchemaAndConstraintsIntegrationTest extends AbstractSqliteIntegrationTest {

  @Test
  void shouldCreateNestedDatabaseFileConfigurePragmasAndApplySqliteMigrations() {
    assertThat(Files.exists(sqliteDbPath)).isTrue();

    Integer foreignKeys = jdbcTemplate.queryForObject("PRAGMA foreign_keys", Integer.class);
    assertThat(foreignKeys).isEqualTo(1);

    String journalMode = jdbcTemplate.queryForObject("PRAGMA journal_mode", String.class);
    assertThat(journalMode).isEqualToIgnoringCase("wal");

    Integer appliedCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1 AND version IN ('1', '2', '3', '4', '5', '6', '7', '19', '20', '21')",
            Integer.class);
    assertThat(appliedCount).isEqualTo(10);

    Integer legacyTablesCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN ('customer_credits', 'customer_credit_applications', 'customer_debits', 'payment_reconciliation_adjustments')",
            Integer.class);
    assertThat(legacyTablesCount).isZero();

    Integer newTablesCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN ('payment_allocations', 'installment_balance_adjustments')",
            Integer.class);
    assertThat(newTablesCount).isEqualTo(2);
  }

  @Test
  void shouldEnforceCompanyAccountAndCustomerConstraintsOnSqlite() {
    UUID companyA = UUID.randomUUID();
    UUID companyB = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyA.toString(),
        "11222333000181",
        "Company A",
        "a@example.com",
        "ACTIVE");
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyB.toString(),
        "52998224725",
        "Company B",
        "b@example.com",
        "ACTIVE");

    // Duplicate tax_identifier rejected
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    "11222333000181",
                    "Dup",
                    "dup@example.com",
                    "ACTIVE"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Invalid status and tax_identifier length rejected
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    "45997418000153",
                    "Bad Status",
                    "bad@example.com",
                    "PENDING"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    "12345",
                    "Bad Len",
                    "len@example.com",
                    "ACTIVE"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Invalid cnpj / cpf length and blank ctf_number rejected
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO companies (id, tax_identifier, cnpj, name, email, status) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    "45997418000153",
                    "12345",
                    "Bad Cnpj Len",
                    "badcnpj@example.com",
                    "ACTIVE"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO companies (id, tax_identifier, cpf, name, email, status) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    "45997418000153",
                    "123",
                    "Bad Cpf Len",
                    "badcpf@example.com",
                    "ACTIVE"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO companies (id, tax_identifier, ctf_number, name, email, status) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    "45997418000153",
                    "   ",
                    "Blank CTF",
                    "blankctf@example.com",
                    "ACTIVE"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // 1:1 company_accounts and case-insensitive email uniqueness
    jdbcTemplate.update(
        "INSERT INTO company_accounts (id, company_id, email, password_hash, enabled) VALUES (?, ?, ?, ?, ?)",
        UUID.randomUUID().toString(),
        companyA.toString(),
        "Owner@Alpha.com",
        "hashed",
        1);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO company_accounts (id, company_id, email, password_hash, enabled) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyB.toString(),
                    "owner@alpha.com",
                    "hashed",
                    1))
        .isInstanceOf(DataIntegrityViolationException.class);

    jdbcTemplate.update(
        "INSERT INTO system_admins (id, name, email, password_hash, enabled) VALUES (?, ?, ?, ?, ?)",
        UUID.randomUUID().toString(),
        "Admin 1",
        "Admin@Desktop.com",
        "hashed",
        1);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO system_admins (id, name, email, password_hash, enabled) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    "Admin 2",
                    "admin@desktop.com",
                    "hashed",
                    1))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Customer partial soft-delete unique index
    UUID customerA1 = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO customers (id, company_id, cpf, document_number, name) VALUES (?, ?, ?, ?, ?)",
        customerA1.toString(),
        companyA.toString(),
        "52998224725",
        "52998224725",
        "Customer A1");

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO customers (id, company_id, cpf, document_number, name) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyA.toString(),
                    "52998224725",
                    "52998224725",
                    "Customer A1 Dup"))
        .isInstanceOf(DataIntegrityViolationException.class);

    jdbcTemplate.update(
        "UPDATE customers SET deleted_at = CURRENT_TIMESTAMP WHERE id = ?", customerA1.toString());
    // Active/soft-deleted customer uniqueness enforced by uq (company_id, document_number)
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO customers (id, company_id, cpf, document_number, name) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyA.toString(),
                    "52998224725",
                    "52998224725",
                    "Customer A1 Recreated"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldEnforceTenantCompositeForeignKeysAndBusinessCheckConstraintsOnSqlite() {
    UUID companyA = UUID.randomUUID();
    UUID companyB = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyA.toString(),
        "11222333000181",
        "Company A",
        "a@example.com",
        "ACTIVE");
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyB.toString(),
        "52998224725",
        "Company B",
        "b@example.com",
        "ACTIVE");

    UUID customerA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO customers (id, company_id, cpf, document_number, name) VALUES (?, ?, ?, ?, ?)",
        customerA.toString(),
        companyA.toString(),
        "52998224725",
        "52998224725",
        "Customer A");

    UUID productA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO products (id, company_id, name, quantity, price) VALUES (?, ?, ?, ?, ?)",
        productA.toString(),
        companyA.toString(),
        "Widget",
        10,
        19.99);

    // Negative product quantity rejected
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO products (id, company_id, name, quantity, price) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyA.toString(),
                    "Negative",
                    -1,
                    10.00))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Cross-tenant stock movement rejected
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO stock_movements (id, company_id, product_id, movement_type, quantity_change, previous_quantity, new_quantity) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyB.toString(),
                    productA.toString(),
                    "PURCHASE",
                    5,
                    10,
                    15))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Cross-tenant reservation rejected
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservations (id, company_id, customer_id, reservation_number, total_amount, discount_amount, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyB.toString(),
                    customerA.toString(),
                    1,
                    19.99,
                    0.00,
                    "PENDING"))
        .isInstanceOf(DataIntegrityViolationException.class);

    UUID reservationA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO reservations (id, company_id, customer_id, reservation_number, total_amount, discount_amount, payment_day, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
        reservationA.toString(),
        companyA.toString(),
        customerA.toString(),
        1,
        59.97,
        0.00,
        31,
        "PENDING");

    // V20: payment_day 0 and 32 rejected on SQLite
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "UPDATE reservations SET payment_day = ? WHERE id = ?",
                    0,
                    reservationA.toString()))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "UPDATE reservations SET payment_day = ? WHERE id = ?",
                    32,
                    reservationA.toString()))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Reservation item insert succeeds
    jdbcTemplate.update(
        "INSERT INTO reservation_items (id, company_id, reservation_id, product_id, product_name, quantity, unit_price) VALUES (?, ?, ?, ?, ?, ?, ?)",
        UUID.randomUUID().toString(),
        companyA.toString(),
        reservationA.toString(),
        productA.toString(),
        "Widget",
        3,
        19.99);

    // Reservation installment + cross-tenant payment rejected
    UUID installmentA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO reservation_installments (id, company_id, reservation_id, installment_number, amount, original_amount, due_date) VALUES (?, ?, ?, ?, ?, ?, CURRENT_DATE)",
        installmentA.toString(),
        companyA.toString(),
        reservationA.toString(),
        1,
        59.97,
        59.97);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservation_payments (id, company_id, reservation_id, reservation_installment_id, amount, payment_method, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyB.toString(),
                    reservationA.toString(),
                    installmentA.toString(),
                    10.00,
                    "PIX",
                    "CONFIRMED"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Invalid reservation status rejected
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservations (id, company_id, customer_id, reservation_number, total_amount, discount_amount, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyA.toString(),
                    customerA.toString(),
                    2,
                    10.00,
                    0.00,
                    "INVALID_STATUS"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // company_pdf_settings unique per company and valid page_size check
    jdbcTemplate.update(
        "INSERT INTO company_pdf_settings (id, company_id, page_size, page_orientation, header_enabled, footer_enabled) VALUES (?, ?, ?, ?, ?, ?)",
        UUID.randomUUID().toString(),
        companyA.toString(),
        "A4",
        "PORTRAIT",
        1,
        1);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO company_pdf_settings (id, company_id, page_size, page_orientation, header_enabled, footer_enabled) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyA.toString(),
                    "A4",
                    "PORTRAIT",
                    1,
                    1))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO company_pdf_settings (id, company_id, page_size, page_orientation, header_enabled, footer_enabled) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyB.toString(),
                    "INVALID_SIZE",
                    "PORTRAIT",
                    1,
                    1))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
