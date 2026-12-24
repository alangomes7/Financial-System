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
    String postalCode = normalizePostalCode(dto.postalCode());
    String street = trimToNull(dto.street());
    String number = trimToNull(dto.number());
    String complement = trimToNull(dto.complement());
    String neighborhood = trimToNull(dto.neighborhood());
    String city = trimToNull(dto.city());
    String state = normalizeState(dto.state());
    if (postalCode == null
        && street == null
        && number == null
        && complement == null
        && neighborhood == null
        && city == null
        && state == null) {
      return null;
    }
    CompanyAddress address = new CompanyAddress();
    address.setPostalCode(postalCode);
    address.setStreet(street);
    address.setNumber(number);
    address.setComplement(complement);
    address.setNeighborhood(neighborhood);
    address.setCity(city);
    address.setState(state);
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
    String cnpj = company.getCnpj();
    String cpf = company.getCpf();
    if (cnpj == null && cpf == null && StringUtils.hasText(company.getTaxIdentifier())) {
      String digits = company.getTaxIdentifier().replaceAll("\\D", "");
      if (digits.length() == 14) {
        cnpj = digits;
      } else if (digits.length() == 11) {
        cpf = digits;
      }
    }

    return new CompanyResponse(
        company.getId(),
        company.getTaxIdentifier(),
        cnpj,
        cpf,
        company.getCtfNumber(),
        company.getName(),
        company.getLegalName(),
        company.getEmail(),
        company.getPhone(),
        company.getWhatsapp(),
        company.getWebsite(),
        company.getAdditionalInformation(),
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
