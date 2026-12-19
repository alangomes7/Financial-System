package br.com.financial.customer.dto;

import br.com.financial.customer.entity.CustomerType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCustomerRequest(
    String cpf,
    CustomerType customerType,
    String documentNumber,
    @NotBlank(message = "Name is required") @Size(max = 150) String name,
    @Size(max = 500) String photo,
    @Size(max = 20) String whatsapp,
    @Valid CustomerAddressDto address) {

  public CreateCustomerRequest(
      String cpf, String name, String photo, String whatsapp, CustomerAddressDto address) {
    this(cpf, null, null, name, photo, whatsapp, address);
  }
}
