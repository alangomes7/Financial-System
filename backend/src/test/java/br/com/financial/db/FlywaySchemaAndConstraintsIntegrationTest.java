package br.com.financial.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class FlywaySchemaAndConstraintsIntegrationTest extends AbstractIntegrationTest {

  @Test
  void shouldHaveAppliedFlywayMigrationsV1ThroughV19() {
    Integer appliedCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM flyway_schema_history WHERE success = true AND version IN ('1', '2', '3', '4', '5', '6', '7', '8', '9', '10', '11', '12', '13', '14', '15', '16', '17', '18', '19')",
            Integer.class);
    assertThat(appliedCount).isEqualTo(19);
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

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO companies (id, tax_identifier, cnpj, name, email, status) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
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
                    UUID.randomUUID(),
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
                    UUID.randomUUID(),
                    "45997418000153",
                    "   ",
                    "Blank Ctf",
                    "blankctf@example.com",
                    "ACTIVE"))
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

  @Test
  void shouldEnforceCustomerConstraintsAndSoftDeleteUniqueCpf() {
    UUID companyA = UUID.randomUUID();
    UUID companyB = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyA,
        "11222333000181",
        "Company A",
        "a@example.com",
        "ACTIVE");
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyB,
        "52998224725",
        "Company B",
        "b@example.com",
        "ACTIVE");

    // Invalid CPF length
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO customers (id, company_id, cpf, name) VALUES (?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    "1234567890",
                    "Bad CPF"))
        .isInstanceOf(DataIntegrityViolationException.class);

    UUID customerA1 = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO customers (id, company_id, cpf, name) VALUES (?, ?, ?, ?)",
        customerA1,
        companyA,
        "52998224725",
        "Customer A1");

    // Duplicate active CPF in same company must fail
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO customers (id, company_id, cpf, name) VALUES (?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    "52998224725",
                    "Customer A1 Dup"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Same CPF in another company must succeed
    jdbcTemplate.update(
        "INSERT INTO customers (id, company_id, cpf, name) VALUES (?, ?, ?, ?)",
        UUID.randomUUID(),
        companyB,
        "52998224725",
        "Customer B1");

    // Soft deleting Customer A1 allows re-creating another active customer with same CPF
    jdbcTemplate.update(
        "UPDATE customers SET deleted_at = NOW() WHERE id = ?",
        customerA1);
    jdbcTemplate.update(
        "INSERT INTO customers (id, company_id, cpf, name) VALUES (?, ?, ?, ?)",
        UUID.randomUUID(),
        companyA,
        "52998224725",
        "Customer A1 Recreated");
  }

  @Test
  void shouldEnforceProductAndStockMovementConstraintsAndTenantCompositeForeignKey() {
    UUID companyA = UUID.randomUUID();
    UUID companyB = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyA,
        "11222333000181",
        "Company A",
        "a@example.com",
        "ACTIVE");
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyB,
        "52998224725",
        "Company B",
        "b@example.com",
        "ACTIVE");

    // Negative product quantity or price rejected
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO products (id, company_id, name, quantity, price) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    "Bad Qty",
                    -1,
                    10.00))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO products (id, company_id, name, quantity, price) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    "Bad Price",
                    1,
                    -0.01))
        .isInstanceOf(DataIntegrityViolationException.class);

    UUID productA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO products (id, company_id, name, quantity, price) VALUES (?, ?, ?, ?, ?)",
        productA,
        companyA,
        "Product A",
        10,
        25.50);

    // Cross-tenant stock_movement referencing Company A product under Company B must fail composite FK
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO stock_movements (id, company_id, product_id, movement_type, quantity_change, previous_quantity, new_quantity) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyB,
                    productA,
                    "PURCHASE",
                    5,
                    10,
                    15))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Invalid movement type
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO stock_movements (id, company_id, product_id, movement_type, quantity_change, previous_quantity, new_quantity) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    productA,
                    "UNKNOWN",
                    5,
                    10,
                    15))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Zero quantity_change rejected
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO stock_movements (id, company_id, product_id, movement_type, quantity_change, previous_quantity, new_quantity) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    productA,
                    "ADJUSTMENT",
                    0,
                    10,
                    10))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Negative new_quantity rejected
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO stock_movements (id, company_id, product_id, movement_type, quantity_change, previous_quantity, new_quantity) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    productA,
                    "SALE",
                    -11,
                    10,
                    -1))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Mismatched quantity math rejected
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO stock_movements (id, company_id, product_id, movement_type, quantity_change, previous_quantity, new_quantity) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    productA,
                    "PURCHASE",
                    5,
                    10,
                    20))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldEnforceSalesSaleItemsInstallmentsAndTenantCompositeForeignKeys() {
    UUID companyA = UUID.randomUUID();
    UUID companyB = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyA,
        "11222333000181",
        "Company A",
        "a@example.com",
        "ACTIVE");
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyB,
        "52998224725",
        "Company B",
        "b@example.com",
        "ACTIVE");

    UUID customerA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO customers (id, company_id, cpf, name) VALUES (?, ?, ?, ?)",
        customerA,
        companyA,
        "52998224725",
        "Customer A");

    UUID productA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO products (id, company_id, name, quantity, price) VALUES (?, ?, ?, ?, ?)",
        productA,
        companyA,
        "Product A",
        10,
        20.00);

    // Cross-tenant sale referencing Company A customer under Company B must fail composite FK
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO sales (id, company_id, customer_id, sale_number, total_amount, discount_amount, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyB,
                    customerA,
                    1,
                    20.00,
                    0.00,
                    "DRAFT"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // CANCELLED without cancelled_at must fail check constraint
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO sales (id, company_id, customer_id, sale_number, total_amount, discount_amount, status, cancelled_at) VALUES (?, ?, ?, ?, ?, ?, ?, NULL)",
                    UUID.randomUUID(),
                    companyA,
                    customerA,
                    1,
                    20.00,
                    0.00,
                    "CANCELLED"))
        .isInstanceOf(DataIntegrityViolationException.class);

    UUID saleA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO sales (id, company_id, customer_id, sale_number, total_amount, discount_amount, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
        saleA,
        companyA,
        customerA,
        1,
        40.00,
        0.00,
        "DRAFT");

    // Sale item subtotal math check constraint
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO sale_items (id, company_id, sale_id, product_id, product_name, quantity, unit_price, subtotal) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    saleA,
                    productA,
                    "Product A",
                    2,
                    20.00,
                    39.00))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Cross-tenant stock_movement referencing Company A sale under Company B must fail
    UUID productB = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO products (id, company_id, name, quantity, price) VALUES (?, ?, ?, ?, ?)",
        productB,
        companyB,
        "Product B",
        10,
        20.00);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO stock_movements (id, company_id, product_id, sale_id, movement_type, quantity_change, previous_quantity, new_quantity) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyB,
                    productB,
                    saleA,
                    "SALE",
                    -2,
                    10,
                    8))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Duplicate installment_number on same sale must fail
    UUID installmentA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO installments (id, company_id, sale_id, installment_number, amount, due_date) VALUES (?, ?, ?, ?, ?, CURRENT_DATE)",
        installmentA,
        companyA,
        saleA,
        1,
        20.00);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO installments (id, company_id, sale_id, installment_number, amount, due_date) VALUES (?, ?, ?, ?, ?, CURRENT_DATE)",
                    UUID.randomUUID(),
                    companyA,
                    saleA,
                    1,
                    20.00))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Cross-tenant payment referencing Company A installment under Company B must fail composite FK
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO payments (id, company_id, installment_id, amount, payment_method, status) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyB,
                    installmentA,
                    10.00,
                    "PIX",
                    "CONFIRMED"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Non-positive payment amount, invalid method, or invalid status must fail check constraints
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO payments (id, company_id, installment_id, amount, payment_method, status) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    installmentA,
                    0.00,
                    "PIX",
                    "CONFIRMED"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO payments (id, company_id, installment_id, amount, payment_method, status) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    installmentA,
                    10.00,
                    "CRYPTO",
                    "CONFIRMED"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO payments (id, company_id, installment_id, amount, payment_method, status) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    installmentA,
                    10.00,
                    "PIX",
                    "PENDING"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldEnforceCompanySettingsRemindersAttachmentsAndDeliveriesConstraints() {
    UUID companyA = UUID.randomUUID();
    UUID companyB = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyA,
        "11222333000181",
        "Company A",
        "a@example.com",
        "ACTIVE");
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyB,
        "52998224725",
        "Company B",
        "b@example.com",
        "ACTIVE");

    UUID customerA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO customers (id, company_id, cpf, name) VALUES (?, ?, ?, ?)",
        customerA,
        companyA,
        "52998224725",
        "Customer A");

    // 1:1 company_settings
    jdbcTemplate.update(
        "INSERT INTO company_settings (id, company_id) VALUES (?, ?)",
        UUID.randomUUID(),
        companyA);
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO company_settings (id, company_id) VALUES (?, ?)",
                    UUID.randomUUID(),
                    companyA))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Cross-tenant reminder referencing Company A customer under Company B must fail
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reminders (id, company_id, customer_id, channel, trigger_type, status, message) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyB,
                    customerA,
                    "WHATSAPP",
                    "MANUAL",
                    "PENDING",
                    "Cross-tenant"))
        .isInstanceOf(DataIntegrityViolationException.class);

    UUID reminderA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO reminders (id, company_id, customer_id, channel, trigger_type, status, message, idempotency_key) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
        reminderA,
        companyA,
        customerA,
        "WHATSAPP",
        "AUTOMATIC",
        "PENDING",
        "Hello",
        "AUTO:test:2026-12-15");

    // Duplicate idempotency key for same company must fail
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reminders (id, company_id, customer_id, channel, trigger_type, status, message, idempotency_key) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    customerA,
                    "WHATSAPP",
                    "AUTOMATIC",
                    "PENDING",
                    "Dup",
                    "AUTO:test:2026-12-15"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Cross-tenant attachment or zero file_size must fail
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reminder_attachments (id, company_id, reminder_id, file_name, file_url, file_type, file_size) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyB,
                    reminderA,
                    "invoice.pdf",
                    "https://cdn.example.com/invoice.pdf",
                    "application/pdf",
                    1024))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reminder_attachments (id, company_id, reminder_id, file_name, file_url, file_type, file_size) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    reminderA,
                    "empty.pdf",
                    "https://cdn.example.com/empty.pdf",
                    "application/pdf",
                    0))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Duplicate delivery attempt_number for same reminder must fail
    jdbcTemplate.update(
        "INSERT INTO reminder_deliveries (id, company_id, reminder_id, attempt_number, provider_name, status) VALUES (?, ?, ?, ?, ?, ?)",
        UUID.randomUUID(),
        companyA,
        reminderA,
        1,
        "MOCK",
        "FAILED");

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reminder_deliveries (id, company_id, reminder_id, attempt_number, provider_name, status) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    reminderA,
                    1,
                    "MOCK",
                    "SENT"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldEnforceWhatsAppIntegrationAndWebhookEventConstraints() {
    UUID companyA = UUID.randomUUID();
    UUID companyB = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyA,
        "11222333000181",
        "Company A",
        "a@example.com",
        "ACTIVE");
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, ?, ?, ?, ?)",
        companyB,
        "52998224725",
        "Company B",
        "b@example.com",
        "ACTIVE");

    jdbcTemplate.update(
        "INSERT INTO whatsapp_integrations (id, company_id, waba_id, phone_number_id, encrypted_access_token, status) VALUES (?, ?, ?, ?, ?, ?)",
        UUID.randomUUID(),
        companyA,
        "waba-1",
        "phone-1",
        "enc-tok",
        "CONNECTED");

    // 1:1 company_id and unique phone_number_id
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO whatsapp_integrations (id, company_id, waba_id, phone_number_id, encrypted_access_token, status) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    "waba-2",
                    "phone-2",
                    "enc-tok",
                    "CONNECTED"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO whatsapp_integrations (id, company_id, waba_id, phone_number_id, encrypted_access_token, status) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyB,
                    "waba-2",
                    "phone-1",
                    "enc-tok",
                    "CONNECTED"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Unique event_key on webhook_events
    jdbcTemplate.update(
        "INSERT INTO webhook_events (id, company_id, event_key, event_type, payload, processing_status) VALUES (?, ?, ?, ?, ?, ?)",
        UUID.randomUUID(),
        companyA,
        "WA:wamid.1:delivered:100",
        "MESSAGE_STATUS_DELIVERED",
        "{}",
        "PROCESSED");

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO webhook_events (id, company_id, event_key, event_type, payload, processing_status) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    "WA:wamid.1:delivered:100",
                    "MESSAGE_STATUS_DELIVERED",
                    "{}",
                    "PROCESSED"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
