package br.com.financial.user;

import java.util.UUID;

public record UserActivationResponse(UUID id, boolean active) {}
