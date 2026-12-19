package br.com.financial.customer.repository;

import br.com.financial.customer.entity.Customer;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

  boolean existsByCompanyIdAndCpfAndDeletedAtIsNull(UUID companyId, String cpf);

  boolean existsByCompanyIdAndCpfAndIdNotAndDeletedAtIsNull(UUID companyId, String cpf, UUID id);

  boolean existsByCompanyIdAndDocumentNumber(UUID companyId, String documentNumber);

  boolean existsByCompanyIdAndDocumentNumberAndIdNot(
      UUID companyId, String documentNumber, UUID id);

  Optional<Customer> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);

  Optional<Customer> findByIdAndCompanyId(UUID id, UUID companyId);

  List<Customer> findAllByIdInAndCompanyId(Collection<UUID> ids, UUID companyId);

  List<Customer> findAllByCompanyIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID companyId);

  List<Customer> findAllByCompanyIdOrderByCreatedAtDesc(UUID companyId);

  @Query(
      """
      SELECT c FROM Customer c
      WHERE c.companyId = :companyId
        AND c.deletedAt IS NULL
        AND (
          LOWER(c.name) LIKE LOWER(CONCAT('%', :search, '%'))
          OR (:digits <> '' AND (c.documentNumber LIKE CONCAT('%', :digits, '%') OR c.cpf LIKE CONCAT('%', :digits, '%')))
        )
      ORDER BY c.createdAt DESC
      """)
  List<Customer> searchActiveByCompanyId(
      @Param("companyId") UUID companyId,
      @Param("search") String search,
      @Param("digits") String digits);

  @Query(
      """
      SELECT c FROM Customer c
      WHERE c.companyId = :companyId
        AND (
          LOWER(c.name) LIKE LOWER(CONCAT('%', :search, '%'))
          OR (:digits <> '' AND (c.documentNumber LIKE CONCAT('%', :digits, '%') OR c.cpf LIKE CONCAT('%', :digits, '%')))
        )
      ORDER BY c.createdAt DESC
      """)
  List<Customer> searchAllByCompanyId(
      @Param("companyId") UUID companyId,
      @Param("search") String search,
      @Param("digits") String digits);

  @Query("SELECT c.photoStorageKey FROM Customer c WHERE c.photoStorageKey IS NOT NULL")
  Set<String> findAllPhotoStorageKeys();
}
