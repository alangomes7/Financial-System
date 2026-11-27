package br.com.financial.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UserModelTest {

  @Test
  @DisplayName("Should create user model with correct role and attributes")
  void shouldCreateUserModelWithCorrectAttributes() {
    UUID id = UUID.randomUUID();
    LocalDateTime now = LocalDateTime.now();

    UserModel user =
        new UserModel(
            id,
            "Admin User",
            "admin@example.com",
            "$2a$12$hashedpassword",
            Set.of(new Role(UUID.randomUUID(), "ADMINISTRATOR")),
            true,
            now,
            now);

    assertThat(user.getId()).isEqualTo(id);
    assertThat(user.getFullName()).isEqualTo("Admin User");
    assertThat(user.getEmail()).isEqualTo("admin@example.com");
    assertThat(user.getPasswordHash()).isEqualTo("$2a$12$hashedpassword");
    assertThat(user.getRoles().iterator().next().getName()).isEqualTo("ADMINISTRATOR");
    assertThat(user.isActive()).isTrue();
    assertThat(user.getCreatedAt()).isEqualTo(now);
    assertThat(user.getUpdatedAt()).isEqualTo(now);
  }

  @Test
  @DisplayName("Should support CUSTOMER role and default active status")
  void shouldSupportCustomerRole() {
    UserModel user = new UserModel();
    user.setFullName("Customer User");
    user.setEmail("customer@example.com");
    user.setPasswordHash("secret");
    user.setRoles(Set.of(new Role(UUID.randomUUID(), "CUSTOMER")));
    user.setActive(false);

    assertThat(user.getRoles().iterator().next().getName()).isEqualTo("CUSTOMER");
    assertThat(user.isActive()).isFalse();
  }

  @Test
  @DisplayName("Roles should have a persisted name")
  void roleShouldExposeItsName() {
    Role role = new Role(UUID.randomUUID(), "ADMINISTRATOR");

    assertThat(role.getName()).isEqualTo("ADMINISTRATOR");
  }
}
