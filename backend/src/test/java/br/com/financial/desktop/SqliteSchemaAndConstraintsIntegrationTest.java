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
            "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1 AND version IN ('1', '2', '3', '4', '5', '6', '7')",
            Integer.class);
    assertThat(appliedCount).isEqualTo(7);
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

    // Customer CPF length & partial soft-delete unique index
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO customers (id, company_id, cpf, name) VALUES (?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyA.toString(),
                    "1234567890",
                    "Bad CPF"))
        .isInstanceOf(DataIntegrityViolationException.class);

    UUID customerA1 = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO customers (id, company_id, cpf, name) VALUES (?, ?, ?, ?)",
        customerA1.toString(),
        companyA.toString(),
        "52998224725",
        "Customer A1");

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO customers (id, company_id, cpf, name) VALUES (?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyA.toString(),
                    "52998224725",
                    "Customer A1 Dup"))
        .isInstanceOf(DataIntegrityViolationException.class);

    jdbcTemplate.update(
        "UPDATE customers SET deleted_at = CURRENT_TIMESTAMP WHERE id = ?", customerA1.toString());
    jdbcTemplate.update(
        "INSERT INTO customers (id, company_id, cpf, name) VALUES (?, ?, ?, ?)",
        UUID.randomUUID().toString(),
        companyA.toString(),
        "52998224725",
        "Customer A1 Recreated");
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
        "INSERT INTO customers (id, company_id, cpf, name) VALUES (?, ?, ?, ?)",
        customerA.toString(),
        companyA.toString(),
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

    // Cross-tenant sale rejected
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO sales (id, company_id, customer_id, total_amount, discount_amount, status) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyB.toString(),
                    customerA.toString(),
                    19.99,
                    0.00,
                    "DRAFT"))
        .isInstanceOf(DataIntegrityViolationException.class);

    UUID saleA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO sales (id, company_id, customer_id, total_amount, discount_amount, status) VALUES (?, ?, ?, ?, ?, ?)",
        saleA.toString(),
        companyA.toString(),
        customerA.toString(),
        59.97,
        0.00,
        "DRAFT");

    // Decimal subtotal check (3 * 19.99 = 59.97) must succeed, mismatched subtotal must fail
    jdbcTemplate.update(
        "INSERT INTO sale_items (id, company_id, sale_id, product_id, product_name, quantity, unit_price, subtotal) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
        UUID.randomUUID().toString(),
        companyA.toString(),
        saleA.toString(),
        productA.toString(),
        "Widget",
        3,
        19.99,
        59.97);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO sale_items (id, company_id, sale_id, product_id, product_name, quantity, unit_price, subtotal) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyA.toString(),
                    saleA.toString(),
                    productA.toString(),
                    "Widget",
                    2,
                    20.00,
                    39.00))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Installment + cross-tenant payment rejected
    UUID installmentA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO installments (id, company_id, sale_id, installment_number, amount, due_date) VALUES (?, ?, ?, ?, ?, CURRENT_DATE)",
        installmentA.toString(),
        companyA.toString(),
        saleA.toString(),
        1,
        59.97);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO payments (id, company_id, installment_id, amount, payment_method, status) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyB.toString(),
                    installmentA.toString(),
                    10.00,
                    "PIX",
                    "CONFIRMED"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Reminder EXTERNAL channel & idempotency_key uniqueness
    jdbcTemplate.update(
        "INSERT INTO company_settings (id, company_id, default_reminder_channel) VALUES (?, ?, ?)",
        UUID.randomUUID().toString(),
        companyA.toString(),
        "EXTERNAL");

    UUID reminderA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO reminders (id, company_id, customer_id, channel, trigger_type, status, message, idempotency_key) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
        reminderA.toString(),
        companyA.toString(),
        customerA.toString(),
        "EXTERNAL",
        "MANUAL",
        "PENDING",
        "Offline reminder",
        "IDEMP:1");

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reminders (id, company_id, customer_id, channel, trigger_type, status, message, idempotency_key) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID().toString(),
                    companyA.toString(),
                    customerA.toString(),
                    "EXTERNAL",
                    "MANUAL",
                    "PENDING",
                    "Dup",
                    "IDEMP:1"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
