package br.com.financial.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class FlywaySchemaAndConstraintsIntegrationTest extends AbstractIntegrationTest {

  @Test
  void shouldHaveAppliedFlywayMigrationsV1ThroughV35() {
    Integer appliedCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM flyway_schema_history WHERE success = true AND version IN ('1', '2', '3', '4', '5', '6', '7', '8', '9', '10', '11', '12', '13', '14', '15', '16', '17', '18', '19', '20', '21', '22', '23', '24', '25', '26', '27', '28', '29', '30', '31', '32', '33', '34', '35')",
            Integer.class);
    assertThat(appliedCount).isEqualTo(35);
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
  void shouldEnforceCustomerConstraintsAndUniqueDocumentNumberPerCompany() {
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

    // Missing document_number (non-null per V22) must fail
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO customers (id, company_id, cpf, name) VALUES (?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    "52998224725",
                    "Missing Document Number"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Invalid postal_code or state length check constraints still enforced
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO customers (id, company_id, cpf, customer_type, document_number, name, postal_code) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    "52998224725",
                    "INDIVIDUAL",
                    "52998224725",
                    "Bad Postal",
                    "12345"))
        .isInstanceOf(DataIntegrityViolationException.class);

    UUID customerA1 = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO customers (id, company_id, cpf, customer_type, document_number, name) VALUES (?, ?, ?, ?, ?, ?)",
        customerA1,
        companyA,
        "52998224725",
        "INDIVIDUAL",
        "52998224725",
        "Customer A1");

    // COMPANY customer with 14-digit CNPJ succeeds per V22
    jdbcTemplate.update(
        "INSERT INTO customers (id, company_id, cpf, customer_type, document_number, name) VALUES (?, ?, ?, ?, ?, ?)",
        UUID.randomUUID(),
        companyA,
        "11222333000181",
        "COMPANY",
        "11222333000181",
        "Company Customer A");

    // Duplicate active CPF / document_number in same company must fail
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO customers (id, company_id, cpf, customer_type, document_number, name) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    "52998224725",
                    "INDIVIDUAL",
                    "52998224725",
                    "Customer A1 Dup"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Same document_number in another company must succeed (tenant-isolated uniqueness)
    jdbcTemplate.update(
        "INSERT INTO customers (id, company_id, cpf, customer_type, document_number, name) VALUES (?, ?, ?, ?, ?, ?)",
        UUID.randomUUID(),
        companyB,
        "52998224725",
        "INDIVIDUAL",
        "52998224725",
        "Customer B1");

    // V22 uq_customers_company_document_number enforces uniqueness across soft-deleted rows too
    jdbcTemplate.update(
        "UPDATE customers SET deleted_at = NOW() WHERE id = ?",
        customerA1);
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO customers (id, company_id, cpf, customer_type, document_number, name) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    "52998224725",
                    "INDIVIDUAL",
                    "52998224725",
                    "Customer A1 Recreated"))
        .isInstanceOf(DataIntegrityViolationException.class);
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
  void shouldEnforceUnifiedReservationsInstallmentsPaymentsAndTenantCompositeForeignKeys() {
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
        "INSERT INTO customers (id, company_id, cpf, customer_type, document_number, name) VALUES (?, ?, ?, ?, ?, ?)",
        customerA,
        companyA,
        "52998224725",
        "INDIVIDUAL",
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

    // Cross-tenant reservation referencing Company A customer under Company B must fail composite FK
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservations (id, company_id, customer_id, reservation_number, total_amount, discount_amount, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyB,
                    customerA,
                    1,
                    20.00,
                    0.00,
                    "PENDING"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // CANCELLED without cancelled_at must fail check constraint
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservations (id, company_id, customer_id, reservation_number, total_amount, discount_amount, status, cancelled_at) VALUES (?, ?, ?, ?, ?, ?, ?, NULL)",
                    UUID.randomUUID(),
                    companyA,
                    customerA,
                    1,
                    20.00,
                    0.00,
                    "CANCELLED"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // SALLE without salle_at or legacy COMPLETED status must fail V28/V29 check constraints
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservations (id, company_id, customer_id, reservation_number, total_amount, discount_amount, status, salle_at) VALUES (?, ?, ?, ?, ?, ?, ?, NULL)",
                    UUID.randomUUID(),
                    companyA,
                    customerA,
                    1,
                    20.00,
                    0.00,
                    "SALLE"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservations (id, company_id, customer_id, reservation_number, total_amount, discount_amount, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    customerA,
                    1,
                    20.00,
                    0.00,
                    "COMPLETED"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Invalid installment_configuration_mode (V30) or origin (V26) rejected
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservations (id, company_id, customer_id, reservation_number, total_amount, discount_amount, status, installment_configuration_mode) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    customerA,
                    1,
                    20.00,
                    0.00,
                    "PENDING",
                    "INVALID_MODE"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservations (id, company_id, customer_id, reservation_number, total_amount, discount_amount, status, origin) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    customerA,
                    1,
                    20.00,
                    0.00,
                    "PENDING",
                    "EXTERNAL"))
        .isInstanceOf(DataIntegrityViolationException.class);

    UUID reservationA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO reservations (id, company_id, customer_id, reservation_number, total_amount, discount_amount, payment_day, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
        reservationA,
        companyA,
        customerA,
        1,
        40.00,
        0.00,
        31,
        "PENDING");

    // V33: payment_day 29 and 30 allowed; 0 and 32 rejected
    jdbcTemplate.update(
        "UPDATE reservations SET payment_day = ? WHERE id = ?", 29, reservationA);
    jdbcTemplate.update(
        "UPDATE reservations SET payment_day = ? WHERE id = ?", 30, reservationA);
    jdbcTemplate.update(
        "UPDATE reservations SET payment_day = ? WHERE id = ?", 31, reservationA);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "UPDATE reservations SET payment_day = ? WHERE id = ?", 0, reservationA))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "UPDATE reservations SET payment_day = ? WHERE id = ?", 32, reservationA))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Reservation item non-positive quantity check constraint
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservation_items (id, company_id, reservation_id, product_id, product_name, quantity, unit_price) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    reservationA,
                    productA,
                    "Product A",
                    0,
                    20.00))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Cross-tenant stock_movement referencing Company A reservation under Company B must fail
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
                    "INSERT INTO stock_movements (id, company_id, product_id, reservation_id, movement_type, quantity_change, previous_quantity, new_quantity) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyB,
                    productB,
                    reservationA,
                    "SALE",
                    -2,
                    10,
                    8))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Duplicate installment_number on same reservation must fail
    UUID installmentA = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO reservation_installments (id, company_id, reservation_id, installment_number, amount, original_amount, due_date) VALUES (?, ?, ?, ?, ?, ?, CURRENT_DATE)",
        installmentA,
        companyA,
        reservationA,
        1,
        20.00,
        20.00);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservation_installments (id, company_id, reservation_id, installment_number, amount, original_amount, due_date) VALUES (?, ?, ?, ?, ?, ?, CURRENT_DATE)",
                    UUID.randomUUID(),
                    companyA,
                    reservationA,
                    1,
                    20.00,
                    20.00))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Cross-tenant payment referencing Company A reservation/installment under Company B must fail composite FK
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservation_payments (id, company_id, reservation_id, reservation_installment_id, amount, payment_method, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyB,
                    reservationA,
                    installmentA,
                    10.00,
                    "PIX",
                    "CONFIRMED"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Non-positive payment amount, invalid method, or invalid status must fail check constraints
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservation_payments (id, company_id, reservation_id, reservation_installment_id, amount, payment_method, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    reservationA,
                    installmentA,
                    0.00,
                    "PIX",
                    "CONFIRMED"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservation_payments (id, company_id, reservation_id, reservation_installment_id, amount, payment_method, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    reservationA,
                    installmentA,
                    10.00,
                    "CRYPTO",
                    "CONFIRMED"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservation_payments (id, company_id, reservation_id, reservation_installment_id, amount, payment_method, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    reservationA,
                    installmentA,
                    10.00,
                    "PIX",
                    "PENDING"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldVerifyV20DroppedLegacyReminderAndWhatsAppTablesAndEnforceCompanySettingsAndPdfConstraints() {
    // V20 dropped reminders, reminder_attachments, reminder_deliveries, whatsapp_integrations, webhook_events
    Integer droppedTablesCount =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name IN (
                'reminders',
                'reminder_attachments',
                'reminder_deliveries',
                'whatsapp_integrations',
                'webhook_events'
              )
            """,
            Integer.class);
    assertThat(droppedTablesCount).isZero();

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

    // V24: 1:1 company_pdf_settings and page_size / page_orientation check constraints
    jdbcTemplate.update(
        "INSERT INTO company_pdf_settings (id, company_id, page_size, page_orientation) VALUES (?, ?, ?, ?)",
        UUID.randomUUID(),
        companyA,
        "A4",
        "PORTRAIT");

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO company_pdf_settings (id, company_id, page_size, page_orientation) VALUES (?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    "LETTER",
                    "LANDSCAPE"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO company_pdf_settings (id, company_id, page_size, page_orientation) VALUES (?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyB,
                    "TABLOID",
                    "PORTRAIT"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // V25: company_pdf_assets unique storage_key and positive file_size check constraint
    jdbcTemplate.update(
        "INSERT INTO company_pdf_assets (id, company_id, file_name, storage_key, content_type, file_size) VALUES (?, ?, ?, ?, ?, ?)",
        UUID.randomUUID(),
        companyA,
        "header.png",
        "pdf-assets/company-a/header.png",
        "image/png",
        2048L);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO company_pdf_assets (id, company_id, file_name, storage_key, content_type, file_size) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyB,
                    "dup.png",
                    "pdf-assets/company-a/header.png",
                    "image/png",
                    1024L))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO company_pdf_assets (id, company_id, file_name, storage_key, content_type, file_size) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    "empty.png",
                    "pdf-assets/company-a/empty.png",
                    "image/png",
                    0L))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void shouldDropLegacyCreditsTablesAndEnforcePaymentAllocationsAndStatusHistoryConstraints() {
    Integer legacyCount =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM information_schema.tables
            WHERE table_schema = current_schema()
              AND table_name IN (
                'customer_credits',
                'customer_credit_applications',
                'customer_debits',
                'payment_reconciliation_adjustments'
              )
            """,
            Integer.class);
    assertThat(legacyCount).isZero();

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
        "INSERT INTO customers (id, company_id, cpf, customer_type, document_number, name) VALUES (?, ?, ?, ?, ?, ?)",
        customerA,
        companyA,
        "52998224725",
        "INDIVIDUAL",
        "52998224725",
        "Customer A");

    UUID sourceReservationId = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO reservations (id, company_id, customer_id, reservation_number, total_amount, discount_amount, status, salle_at) VALUES (?, ?, ?, ?, ?, ?, ?, NOW())",
        sourceReservationId,
        companyA,
        customerA,
        1,
        200.00,
        0.00,
        "SALLE");

    UUID inst1 = UUID.randomUUID();
    UUID inst2 = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO reservation_installments (id, company_id, reservation_id, installment_number, amount, original_amount, due_date) VALUES (?, ?, ?, ?, ?, ?, CURRENT_DATE)",
        inst1, companyA, sourceReservationId, 1, 100.00, 100.00);
    jdbcTemplate.update(
        "INSERT INTO reservation_installments (id, company_id, reservation_id, installment_number, amount, original_amount, due_date) VALUES (?, ?, ?, ?, ?, ?, CURRENT_DATE)",
        inst2, companyA, sourceReservationId, 2, 100.00, 100.00);

    UUID paymentId = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO reservation_payments (id, company_id, reservation_id, reservation_installment_id, amount, payment_method, status) VALUES (?, ?, ?, ?, ?, ?, ?)",
        paymentId, companyA, sourceReservationId, inst1, 100.00, "PIX", "CONFIRMED");

    // V32: valid allocation succeeds
    jdbcTemplate.update(
        "INSERT INTO payment_allocations (id, company_id, payment_id, reservation_id, installment_id, allocated_amount, allocation_order) VALUES (?, ?, ?, ?, ?, ?, ?)",
        UUID.randomUUID(), companyA, paymentId, sourceReservationId, inst1, 100.00, 1);

    // Duplicate (payment_id, installment_id) fails
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO payment_allocations (id, company_id, payment_id, reservation_id, installment_id, allocated_amount, allocation_order) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(), companyA, paymentId, sourceReservationId, inst1, 10.00, 2))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Non-positive allocation amount fails
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO payment_allocations (id, company_id, payment_id, reservation_id, installment_id, allocated_amount, allocation_order) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(), companyA, paymentId, sourceReservationId, inst2, 0.00, 2))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Cross-tenant allocation fails
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO payment_allocations (id, company_id, payment_id, reservation_id, installment_id, allocated_amount, allocation_order) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(), companyB, paymentId, sourceReservationId, inst2, 10.00, 2))
        .isInstanceOf(DataIntegrityViolationException.class);

    // V32: invalid strategy on installment_balance_adjustments fails
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO installment_balance_adjustments (id, company_id, reservation_id, payment_id, source_installment_id, target_installment_id, amount, strategy) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(), companyA, sourceReservationId, paymentId, inst1, inst2, 10.00, "INVALID"))
        .isInstanceOf(DataIntegrityViolationException.class);

    // V23 & V29: reservation_status_history composite tenant FK and status check constraints (COMPLETED disallowed)
    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservation_status_history (id, company_id, reservation_id, from_status, to_status) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyB,
                    sourceReservationId,
                    "PENDING",
                    "SALLE"))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservation_status_history (id, company_id, reservation_id, from_status, to_status) VALUES (?, ?, ?, ?, ?)",
                    UUID.randomUUID(),
                    companyA,
                    sourceReservationId,
                    "SALLE",
                    "COMPLETED"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
