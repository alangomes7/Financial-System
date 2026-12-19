package br.com.financial.sale.dto;

public record CancelSaleRequest(
    String password, String reason, Boolean excludePendingPayments) {}
