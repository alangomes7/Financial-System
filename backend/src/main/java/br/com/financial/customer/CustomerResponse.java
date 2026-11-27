package br.com.financial.customer;

import java.time.LocalDateTime;
import java.util.UUID;

public record CustomerResponse(
    UUID id,
    String colaborador,
    String numeroContato,
    String cpf,
    String rg,
    String emailGoogleDrive,
    String cep,
    String rua,
    String numeroEndereco,
    String complemento,
    String bairro,
    String cidade,
    String uf,
    String ctf,
    UUID criatorio,
    boolean active,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {}
