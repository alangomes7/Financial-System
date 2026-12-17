package br.com.financial.desktop.dto;

public record DesktopSetupStatusResponse(
    boolean initialized, String appVersion, String schemaVersion, String databaseFileName) {}
