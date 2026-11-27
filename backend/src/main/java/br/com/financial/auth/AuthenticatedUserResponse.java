package br.com.financial.auth;

import java.util.List;
import java.util.UUID;

public record AuthenticatedUserResponse(
    UUID id, String fullName, String email, List<String> roles) {}
