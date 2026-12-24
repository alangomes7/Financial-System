package br.com.financial.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.financial.support.AbstractIntegrationTest;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

class PostgresV28AndV29MigrationIntegrationTest extends AbstractIntegrationTest {

  @Autowired private Flyway flyway;

  @Test
  void shouldValidateFlywayChecksumsAndEnforceCleanV29ReservationSchema() {
    // 1. Flyway validation passes with zero checksum mismatches
    flyway.validate();

    Integer v28Checksum =
        jdbcTemplate.queryForObject(
            "SELECT checksum FROM flyway_schema_history WHERE version = '28' AND success = TRUE",
            Integer.class);
    assertThat(v28Checksum).isEqualTo(382397833);

    Boolean v29Success =
        jdbcTemplate.queryForObject(
            "SELECT success FROM flyway_schema_history WHERE version = '29'", Boolean.class);
    assertThat(v29Success).isTrue();

    // 2. completed_at column and ck_reservations_completed_at_consistency are dropped in V29
    Integer completedAtCols =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = 'reservations'
              AND column_name = 'completed_at'
            """,
            Integer.class);
    assertThat(completedAtCols).isZero();

    Integer obsoleteConstraintCount =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM pg_constraint
            WHERE conname = 'ck_reservations_completed_at_consistency'
            """,
            Integer.class);
    assertThat(obsoleteConstraintCount).isZero();

    // 3. Reintroducing COMPLETED status is strictly blocked by updated CHECK constraints
    UUID companyId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();
    jdbcTemplate.update(
        "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES (?, '11222333000181', 'PG V29 Co', 'pg29@test.local', 'ACTIVE')",
        companyId);
    jdbcTemplate.update(
        "INSERT INTO customers (id, company_id, cpf, customer_type, document_number, name) VALUES (?, ?, '52998224725', 'INDIVIDUAL', '52998224725', 'PG Customer')",
        customerId,
        companyId);

    assertThatThrownBy(
            () ->
                jdbcTemplate.update(
                    "INSERT INTO reservations (id, company_id, customer_id, reservation_number, total_amount, status) VALUES (?, ?, ?, 1, 100.00, 'COMPLETED')",
                    UUID.randomUUID(),
                    companyId,
                    customerId))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
