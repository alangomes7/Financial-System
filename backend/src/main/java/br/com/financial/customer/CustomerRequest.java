package br.com.financial.customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CustomerRequest(
    @NotBlank(message = "Collaborator name is required")
        @Size(max = 255, message = "Collaborator name must not exceed 255 characters")
        String colaborador,
    @NotBlank(message = "Contact number is required")
        @Pattern(
            regexp =
                "^(?:\\+55\\s?)?(?:\\([1-9][0-9]\\)\\s?|[1-9][0-9]\\s?)9?[0-9]{4}[-\\s]?[0-9]{4}$",
            message = "Contact number must be a valid Brazilian telephone number")
        @Size(max = 30, message = "Contact number must not exceed 30 characters")
        String numeroContato,
    @NotBlank(message = "CPF is required") @ValidCpf String cpf,
    @NotBlank(message = "RG is required")
        @Size(max = 30, message = "RG must not exceed 30 characters")
        String rg,
    @NotBlank(message = "Google Drive email is required")
        @Email(message = "Google Drive email must be valid")
        @Size(max = 255, message = "Google Drive email must not exceed 255 characters")
        String emailGoogleDrive,
    @NotBlank(message = "CEP is required")
        @Pattern(regexp = "^\\d{5}-?\\d{3}$", message = "CEP must use the XXXXX-XXX format")
        String cep,
    @NotBlank(message = "Street is required")
        @Size(max = 255, message = "Street must not exceed 255 characters")
        String rua,
    @NotBlank(message = "Address number is required")
        @Size(max = 30, message = "Address number must not exceed 30 characters")
        String numeroEndereco,
    @Size(max = 255, message = "Address complement must not exceed 255 characters")
        String complemento,
    @NotBlank(message = "Neighborhood is required")
        @Size(max = 120, message = "Neighborhood must not exceed 120 characters")
        String bairro,
    @NotBlank(message = "City is required")
        @Size(max = 120, message = "City must not exceed 120 characters")
        String cidade,
    @NotBlank(message = "UF is required")
        @Pattern(
            regexp =
                "(?i)^(AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO)$",
            message = "UF must be a valid Brazilian state abbreviation")
        String uf,
    @Size(max = 50, message = "CTF must not exceed 50 characters") String ctf,
    UUID criatorio) {}
