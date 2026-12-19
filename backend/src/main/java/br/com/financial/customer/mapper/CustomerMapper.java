package br.com.financial.customer.mapper;

import br.com.financial.customer.dto.CustomerAddressDto;
import br.com.financial.customer.dto.CustomerResponse;
import br.com.financial.customer.entity.Customer;
import br.com.financial.customer.entity.CustomerAddress;
import java.util.Locale;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class CustomerMapper {

  public CustomerAddress toAddress(CustomerAddressDto dto) {
    if (dto == null) {
      return null;
    }
    CustomerAddress address = new CustomerAddress();
    address.setPostalCode(normalizePostalCode(dto.postalCode()));
    address.setStreet(trimToNull(dto.street()));
    address.setNumber(trimToNull(dto.number()));
    address.setComplement(trimToNull(dto.complement()));
    address.setNeighborhood(trimToNull(dto.neighborhood()));
    address.setCity(trimToNull(dto.city()));
    address.setState(normalizeState(dto.state()));
    return address;
  }

  public CustomerResponse toResponse(Customer customer) {
    return toResponse(customer, false);
  }

  public CustomerResponse toResponse(Customer customer, boolean hasHistoricalRecords) {
    CustomerAddressDto addressDto = null;
    if (customer.getAddress() != null) {
      CustomerAddress address = customer.getAddress();
      addressDto =
          new CustomerAddressDto(
              address.getPostalCode(),
              address.getStreet(),
              address.getNumber(),
              address.getComplement(),
              address.getNeighborhood(),
              address.getCity(),
              address.getState());
    }
    String resolvedPhoto =
        StringUtils.hasText(customer.getPhotoStorageKey())
            ? "/api/customers/" + customer.getId() + "/photo"
            : customer.getPhoto();
    String resolvedDoc =
        StringUtils.hasText(customer.getDocumentNumber())
            ? customer.getDocumentNumber()
            : customer.getCpf();
    return new CustomerResponse(
        customer.getId(),
        resolvedDoc,
        customer.getCustomerType(),
        resolvedDoc,
        customer.getName(),
        resolvedPhoto,
        customer.getWhatsapp(),
        addressDto,
        customer.getDeletedAt() == null,
        customer.getDeletedAt(),
        hasHistoricalRecords,
        customer.getCreatedAt(),
        customer.getUpdatedAt());
  }

  private static String trimToNull(String value) {
    return StringUtils.hasText(value) ? value.trim() : null;
  }

  private static String normalizePostalCode(String postalCode) {
    if (!StringUtils.hasText(postalCode)) {
      return null;
    }
    String digits = postalCode.replaceAll("\\D", "");
    return digits.isEmpty() ? null : digits;
  }

  private static String normalizeState(String state) {
    if (!StringUtils.hasText(state)) {
      return null;
    }
    return state.trim().toUpperCase(Locale.ROOT);
  }
}
