package br.com.financial.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sqlite.SQLiteDataSource;

class SqliteV16MigrationIntegrationTest {

  private Path tempDir;
  private Path dbFile;

  @BeforeEach
  void setUp() throws IOException {
    tempDir = Files.createTempDirectory("sqlite-v16-migration-test-");
    dbFile = tempDir.resolve("financial.db");
  }

  @AfterEach
  void tearDown() {
    if (tempDir != null && Files.exists(tempDir)) {
      try (Stream<Path> walk = Files.walk(tempDir)) {
        walk.sorted(Comparator.reverseOrder())
            .forEach(
                p -> {
                  try {
                    Files.deleteIfExists(p);
                  } catch (IOException ignored) {
                    // best-effort cleanup on Windows
                  }
                });
      } catch (IOException ignored) {
        // ignore
      }
    }
  }

  private SQLiteDataSource buildDataSource() {
    SQLiteDataSource ds = new SQLiteDataSource();
    ds.setUrl(
        "jdbc:sqlite:"
            + dbFile.toAbsolutePath()
            + "?foreign_keys=on&journal_mode=WAL&busy_timeout=10000&synchronous=NORMAL");
    return ds;
  }

  private Flyway buildFlyway(SQLiteDataSource ds, String targetVersion) {
    var config =
        Flyway.configure()
            .dataSource(ds)
            .locations("classpath:db/migration/sqlite")
            .validateOnMigrate(true);
    if (targetVersion != null) {
      config.target(MigrationVersion.fromVersion(targetVersion));
    }
    return config.load();
  }

  @Test
  void shouldApplyAllSqliteMigrationsCleanlyOnFreshDatabase() throws SQLException {
    SQLiteDataSource ds = buildDataSource();
    Flyway flyway = buildFlyway(ds, null);

    var result = flyway.migrate();
    assertThat(result.targetSchemaVersion).isEqualTo("17");

    try (Connection conn = ds.getConnection();
        Statement stmt = conn.createStatement()) {
      stmt.execute("PRAGMA foreign_keys = ON");
      DesktopBackupArchive.verifyIntegrity(conn);

      try (ResultSet fkRs = stmt.executeQuery("PRAGMA foreign_key_check")) {
        assertThat(fkRs.next()).isFalse();
      }

      assertThat(hasColumn(conn, "reservations", "completed_at")).isFalse();
      assertThat(hasColumn(conn, "reservations", "salle_at")).isTrue();
      assertThat(hasColumn(conn, "reservations", "origin")).isTrue();
      assertThat(hasColumn(conn, "reservations", "sale_name")).isTrue();
      assertThat(hasColumn(conn, "reservations", "custom_name")).isTrue();
    }
  }

  @Test
  void shouldMigrateExistingV15ReservationsWithCompletedAtPopulatedAndNullPreservingAllRelationships()
      throws SQLException {
    SQLiteDataSource ds = buildDataSource();

    // 1. Migrate up to V15 (exact state of existing desktop databases before V16)
    Flyway flywayV15 = buildFlyway(ds, "15");
    assertThat(flywayV15.migrate().targetSchemaVersion).isEqualTo("15");

    String companyId = UUID.randomUUID().toString();
    String customerId = UUID.randomUUID().toString();
    String productId = UUID.randomUUID().toString();

    String resCompletedWithSalleAt = UUID.randomUUID().toString();
    String resCompletedLegacySalleAt = UUID.randomUUID().toString();
    String resSalleNullCompletedAt = UUID.randomUUID().toString();
    String resPendingNullCompletedAt = UUID.randomUUID().toString();
    String resConfirmedNullCompletedAt = UUID.randomUUID().toString();
    String resCancelledNullCompletedAt = UUID.randomUUID().toString();

    String itemId1 = UUID.randomUUID().toString();
    String itemId2 = UUID.randomUUID().toString();
    String installmentId1 = UUID.randomUUID().toString();
    String paymentId1 = UUID.randomUUID().toString();
    String paymentId2 = UUID.randomUUID().toString();
    String movementId1 = UUID.randomUUID().toString();

    // 2. Seed rich V15 dataset covering COMPLETED (completed_at populated), SALLE/PENDING/CONFIRMED/CANCELLED (completed_at NULL), and all FKs
    try (Connection conn = ds.getConnection();
        Statement stmt = conn.createStatement()) {
      stmt.execute("PRAGMA foreign_keys = ON");

      stmt.executeUpdate(
          "INSERT INTO companies (id, tax_identifier, name, email, status) VALUES ('"
              + companyId
              + "', '11222333000181', 'Aviario V15', 'v15@test.local', 'ACTIVE')");
      stmt.executeUpdate(
          "INSERT INTO customers (id, company_id, cpf, customer_type, document_number, name) VALUES ('"
              + customerId
              + "', '"
              + companyId
              + "', '52998224725', 'INDIVIDUAL', '52998224725', 'Cliente V15')");
      stmt.executeUpdate(
          "INSERT INTO products (id, company_id, name, quantity, price) VALUES ('"
              + productId
              + "', '"
              + companyId
              + "', 'Papagaio', 10, 3500.00)");

      // Reservation #1: COMPLETED with both salle_at and completed_at populated
      stmt.executeUpdate(
          "INSERT INTO reservations (id, company_id, customer_id, reservation_number, reservation_date, total_amount, discount_amount, status, origin, confirmed_at, salle_at, completed_at, cancelled_at, stock_allocated, sale_name, custom_name, created_at, updated_at) VALUES ('"
              + resCompletedWithSalleAt
              + "', '"
              + companyId
              + "', '"
              + customerId
              + "', 1, 1797737900000, 7000.00, 0.00, 'COMPLETED', 'RESERVATION', 1797737989989, 1797882799362, 1797903730070, NULL, 1, 'Venda 1', 1, 1797737900000, 1797903730081)");

      // Reservation #2: COMPLETED migrated from legacy sale with completed_at populated
      stmt.executeUpdate(
          "INSERT INTO reservations (id, company_id, customer_id, reservation_number, reservation_date, total_amount, discount_amount, status, origin, confirmed_at, salle_at, completed_at, cancelled_at, stock_allocated, legacy_sale_number, created_at, updated_at) VALUES ('"
              + resCompletedLegacySalleAt
              + "', '"
              + companyId
              + "', '"
              + customerId
              + "', 2, 1797738000000, 8000.00, 0.00, 'COMPLETED', 'SALLE', NULL, 1797738096074, 1797903696616, NULL, 1, 2, 1797738000000, 1797903696657)");

      // Reservation #3: SALLE with completed_at NULL
      stmt.executeUpdate(
          "INSERT INTO reservations (id, company_id, customer_id, reservation_number, reservation_date, total_amount, discount_amount, status, origin, salle_at, completed_at, stock_allocated, sale_name, custom_name, created_at, updated_at) VALUES ('"
              + resSalleNullCompletedAt
              + "', '"
              + companyId
              + "', '"
              + customerId
              + "', 3, 1797865200000, 500.00, 0.00, 'SALLE', 'RESERVATION', 1797905463549, NULL, 1, 'Dria - Passaro', 0, 1797905371806, 1797905463553)");

      // Reservation #4: PENDING with completed_at NULL
      stmt.executeUpdate(
          "INSERT INTO reservations (id, company_id, customer_id, reservation_number, reservation_date, total_amount, discount_amount, status, origin, completed_at, stock_allocated) VALUES ('"
              + resPendingNullCompletedAt
              + "', '"
              + companyId
              + "', '"
              + customerId
              + "', 4, 1797865300000, 1200.00, 0.00, 'PENDING', 'RESERVATION', NULL, 1)");

      // Reservation #5: CONFIRMED with completed_at NULL
      stmt.executeUpdate(
          "INSERT INTO reservations (id, company_id, customer_id, reservation_number, reservation_date, total_amount, discount_amount, status, origin, confirmed_at, completed_at, stock_allocated) VALUES ('"
              + resConfirmedNullCompletedAt
              + "', '"
              + companyId
              + "', '"
              + customerId
              + "', 5, 1797865400000, 1500.00, 0.00, 'CONFIRMED', 'RESERVATION', 1797865450000, NULL, 1)");

      // Reservation #6: CANCELLED with cancelled_at populated and completed_at NULL
      stmt.executeUpdate(
          "INSERT INTO reservations (id, company_id, customer_id, reservation_number, reservation_date, total_amount, discount_amount, status, origin, completed_at, cancelled_at, stock_allocated) VALUES ('"
              + resCancelledNullCompletedAt
              + "', '"
              + companyId
              + "', '"
              + customerId
              + "', 6, 1797865500000, 900.00, 0.00, 'CANCELLED', 'RESERVATION', NULL, 1797865600000, 0)");

      // Child rows across all FK tables (including ON DELETE CASCADE tables reservation_items & reservation_status_history)
      stmt.executeUpdate(
          "INSERT INTO reservation_items (id, company_id, reservation_id, product_id, product_name, quantity, unit_price) VALUES ('"
              + itemId1
              + "', '"
              + companyId
              + "', '"
              + resCompletedWithSalleAt
              + "', '"
              + productId
              + "', 'Papagaio', 2, 3500.00)");
      stmt.executeUpdate(
          "INSERT INTO reservation_items (id, company_id, reservation_id, product_id, product_name, quantity, unit_price) VALUES ('"
              + itemId2
              + "', '"
              + companyId
              + "', '"
              + resSalleNullCompletedAt
              + "', '"
              + productId
              + "', 'Papagaio', 1, 500.00)");

      stmt.executeUpdate(
          "INSERT INTO reservation_installments (id, company_id, reservation_id, installment_number, amount, original_amount, due_date) VALUES ('"
              + installmentId1
              + "', '"
              + companyId
              + "', '"
              + resCompletedWithSalleAt
              + "', 1, 7000.00, 7000.00, '2026-12-30')");

      stmt.executeUpdate(
          "INSERT INTO reservation_payments (id, company_id, reservation_id, reservation_installment_id, amount, payment_method, status) VALUES ('"
              + paymentId1
              + "', '"
              + companyId
              + "', '"
              + resCompletedWithSalleAt
              + "', '"
              + installmentId1
              + "', 7000.00, 'PIX', 'CONFIRMED')");
      stmt.executeUpdate(
          "INSERT INTO reservation_payments (id, company_id, reservation_id, reservation_installment_id, amount, payment_method, status) VALUES ('"
              + paymentId2
              + "', '"
              + companyId
              + "', '"
              + resSalleNullCompletedAt
              + "', NULL, 200.00, 'CASH', 'CONFIRMED')");

      stmt.executeUpdate(
          "INSERT INTO stock_movements (id, company_id, product_id, reservation_id, movement_type, quantity_change, previous_quantity, new_quantity, reason) VALUES ('"
              + movementId1
              + "', '"
              + companyId
              + "', '"
              + productId
              + "', '"
              + resCompletedWithSalleAt
              + "', 'SALE', -2, 12, 10, 'Reservation #1')");

      stmt.executeUpdate(
          "INSERT INTO reservation_status_history (id, company_id, reservation_id, from_status, to_status, changed_by) VALUES ('"
              + UUID.randomUUID()
              + "', '"
              + companyId
              + "', '"
              + resCompletedWithSalleAt
              + "', 'SALLE', 'COMPLETED', 'owner@test.local')");
      stmt.executeUpdate(
          "INSERT INTO reservation_status_history (id, company_id, reservation_id, from_status, to_status, changed_by) VALUES ('"
              + UUID.randomUUID()
              + "', '"
              + companyId
              + "', '"
              + resCompletedLegacySalleAt
              + "', 'COMPLETED', 'COMPLETED', 'system-migration')");
    }

    // 3. Simulate a database where the previous broken V16 failed & rolled back
    try (Connection conn = ds.getConnection();
        Statement stmt = conn.createStatement()) {
      stmt.execute("PRAGMA foreign_keys = ON");
      assertThatThrownBy(
              () ->
                  stmt.executeUpdate(
                      "UPDATE reservations SET status = 'SALLE' WHERE status = 'COMPLETED'"))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("ck_reservations_completed_at_consistency");
    }

    // 4. Run Flyway migrate to V16 and verify clean upgrade without data loss
    Flyway flywayLatest = buildFlyway(ds, "16");
    var upgradeResult = flywayLatest.migrate();
    assertThat(upgradeResult.migrationsExecuted).isEqualTo(1);
    assertThat(upgradeResult.targetSchemaVersion).isEqualTo("16");

    try (Connection conn = ds.getConnection();
        Statement stmt = conn.createStatement()) {
      stmt.execute("PRAGMA foreign_keys = ON");
      DesktopBackupArchive.verifyIntegrity(conn);

      try (ResultSet fkRs = stmt.executeQuery("PRAGMA foreign_key_check")) {
        assertThat(fkRs.next()).isFalse();
      }

      // Every table count and record relationship is intact
      assertThat(countRows(stmt, "reservations")).isEqualTo(6);
      assertThat(countRows(stmt, "reservation_items")).isEqualTo(2);
      assertThat(countRows(stmt, "reservation_installments")).isEqualTo(1);
      assertThat(countRows(stmt, "reservation_payments")).isEqualTo(2);
      assertThat(countRows(stmt, "stock_movements")).isEqualTo(1);
      assertThat(countRows(stmt, "reservation_status_history")).isEqualTo(2);

      // completed_at column and COMPLETED status no longer exist
      assertThat(hasColumn(conn, "reservations", "completed_at")).isFalse();
      assertThat(
              countWhere(
                  stmt, "reservations", "status = 'COMPLETED'"))
          .isZero();
      assertThat(
              countWhere(
                  stmt,
                  "reservation_status_history",
                  "to_status = 'COMPLETED' OR from_status = 'COMPLETED'"))
          .isZero();

      // Verify exact migrated status & preserved timestamps per reservation ID
      Map<String, String> statuses = new LinkedHashMap<>();
      try (ResultSet rs =
          stmt.executeQuery(
              "SELECT id, status, salle_at, confirmed_at, cancelled_at, sale_name, legacy_sale_number FROM reservations")) {
        while (rs.next()) {
          String id = rs.getString("id");
          statuses.put(id, rs.getString("status"));
          if (id.equals(resCompletedWithSalleAt)) {
            assertThat(rs.getLong("salle_at")).isEqualTo(1797882799362L);
            assertThat(rs.getLong("confirmed_at")).isEqualTo(1797737989989L);
            assertThat(rs.getString("sale_name")).isEqualTo("Venda 1");
          } else if (id.equals(resCompletedLegacySalleAt)) {
            assertThat(rs.getLong("salle_at")).isEqualTo(1797738096074L);
            assertThat(rs.getInt("legacy_sale_number")).isEqualTo(2);
          } else if (id.equals(resCancelledNullCompletedAt)) {
            assertThat(rs.getLong("cancelled_at")).isEqualTo(1797865600000L);
          }
        }
      }

      assertThat(statuses)
          .containsEntry(resCompletedWithSalleAt, "SALLE")
          .containsEntry(resCompletedLegacySalleAt, "SALLE")
          .containsEntry(resSalleNullCompletedAt, "SALLE")
          .containsEntry(resPendingNullCompletedAt, "PENDING")
          .containsEntry(resConfirmedNullCompletedAt, "CONFIRMED")
          .containsEntry(resCancelledNullCompletedAt, "CANCELLED");

      // Reintroducing COMPLETED is strictly rejected by the rebuilt CHECK constraints
      assertThatThrownBy(
              () ->
                  stmt.executeUpdate(
                      "UPDATE reservations SET status = 'COMPLETED' WHERE id = '"
                          + resCompletedWithSalleAt
                          + "'"))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("ck_reservations_status");

      assertThatThrownBy(
              () ->
                  stmt.executeUpdate(
                      "UPDATE reservation_status_history SET to_status = 'COMPLETED'"))
          .isInstanceOf(SQLException.class)
          .hasMessageContaining("ck_reservation_status_history_to_status");

      // Foreign key constraints remain active (deleting a reservation with payments is restricted)
      assertThatThrownBy(
              () ->
                  stmt.executeUpdate(
                      "DELETE FROM reservations WHERE id = '" + resCompletedWithSalleAt + "'"))
          .isInstanceOf(SQLException.class);
    }
  }

  private static boolean hasColumn(Connection conn, String table, String column)
      throws SQLException {
    try (Statement stmt = conn.createStatement();
        ResultSet rs = stmt.executeQuery("PRAGMA table_info(" + table + ")")) {
      while (rs.next()) {
        if (column.equalsIgnoreCase(rs.getString("name"))) {
          return true;
        }
      }
      return false;
    }
  }

  private static long countRows(Statement stmt, String table) throws SQLException {
    try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + table)) {
      return rs.next() ? rs.getLong(1) : 0L;
    }
  }

  private static long countWhere(Statement stmt, String table, String whereClause)
      throws SQLException {
    try (ResultSet rs =
        stmt.executeQuery("SELECT COUNT(*) FROM " + table + " WHERE " + whereClause)) {
      return rs.next() ? rs.getLong(1) : 0L;
    }
  }
}
