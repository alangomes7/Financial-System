package br.com.financial.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository extends JpaRepository<UserModel, UUID> {

  Optional<UserModel> findByEmailIgnoreCase(String email);

  boolean existsByEmailIgnoreCase(String email);

  Page<UserModel> findDistinctByRoles_Name(String roleName, Pageable pageable);
}
