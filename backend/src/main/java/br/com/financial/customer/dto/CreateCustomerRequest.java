package br.com.financial.customer.dto;

import br.com.financial.common.validation.ValidCpf;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCustomerRequest(
    @NotBlank(message = "CPF is required") @ValidCpf String cpf,
    @NotBlank(message = "Name is required") @Size(max = 150) String name,
    @Size(max = 500) String photo,
    @Size(max = 20) String whatsapp,
    @Valid CustomerAddressDto address) {}
