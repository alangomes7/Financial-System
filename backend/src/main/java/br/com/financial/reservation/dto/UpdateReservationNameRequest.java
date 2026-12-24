package br.com.financial.reservation.dto;

import jakarta.validation.constraints.Size;

public record UpdateReservationNameRequest(
    @Size(max = 180, message = "Sale name must not exceed 180 characters") String saleName,
    boolean customName) {}
