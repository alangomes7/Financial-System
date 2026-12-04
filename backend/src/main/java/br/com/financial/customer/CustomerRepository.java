package br.com.financial.customer;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface CustomerRepository extends JpaRepository<CustomerModel, UUID> {

  Optional<CustomerModel> findByIdAndCompanyId(UUID id, UUID companyId);

  boolean existsByCompanyIdAndCpf(UUID companyId, String cpf);

  boolean existsByCompanyIdAndCpfAndIdNot(UUID companyId, String cpf, UUID id);

  @Query(
      """
      SELECT c FROM CustomerModel c
      WHERE c.companyId = :companyId
        AND (:active IS NULL OR c.active = :active)
        AND (
          :search IS NULL
          OR LOWER(c.colaborador) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR (c.cpf IS NOT NULL AND LOWER(c.cpf) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
          OR (c.emailGoogleDrive IS NOT NULL AND LOWER(c.emailGoogleDrive) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
        )
      """)
  Page<CustomerModel> searchCustomers(
      @Param("companyId") UUID companyId,
      @Param("search") String search,
      @Param("active") Boolean active,
      Pageable pageable);
}
