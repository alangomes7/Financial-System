package br.com.financial.company.mapper;

import br.com.financial.company.dto.CompanyAddressDto;
import br.com.financial.company.dto.CompanyResponse;
import br.com.financial.company.entity.Company;
import br.com.financial.company.entity.CompanyAccount;
import br.com.financial.company.entity.CompanyAddress;
import java.util.Locale;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class CompanyMapper {

  public CompanyAddress toAddress(CompanyAddressDto dto) {
    if (dto == null) {
      return null;
    }
    CompanyAddress address = new CompanyAddress();
    address.setPostalCode(normalizePostalCode(dto.postalCode()));
    address.setStreet(trimToNull(dto.street()));
    address.setNumber(trimToNull(dto.number()));
    address.setComplement(trimToNull(dto.complement()));
    address.setNeighborhood(trimToNull(dto.neighborhood()));
    address.setCity(trimToNull(dto.city()));
    address.setState(normalizeState(dto.state()));
    return address;
  }

  public CompanyResponse toResponse(Company company, CompanyAccount account) {
    CompanyAddressDto addressDto = null;
    if (company.getAddress() != null) {
      CompanyAddress address = company.getAddress();
      addressDto =
          new CompanyAddressDto(
              address.getPostalCode(),
              address.getStreet(),
              address.getNumber(),
              address.getComplement(),
              address.getNeighborhood(),
              address.getCity(),
              address.getState());
    }
    return new CompanyResponse(
        company.getId(),
        company.getTaxIdentifier(),
        company.getName(),
        company.getEmail(),
        company.getPhone(),
        addressDto,
        company.getStatus(),
        account != null ? account.getEmail() : null,
        account != null && account.isEnabled(),
        account != null ? account.getLastLoginAt() : null,
        company.getCreatedAt(),
        company.getUpdatedAt());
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
