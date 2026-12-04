package br.com.financial.notification;

public record PreferenceRequest(
    boolean emailEnabled,
    boolean whatsappEnabled,
    boolean optedOut,
    boolean emailConsent,
    boolean whatsappConsent) {}
