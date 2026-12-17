package br.com.financial.notification.entity;

public enum NotificationChannel {
  WHATSAPP,
  EXTERNAL,
  EMAIL,
  SMS;

  public boolean isSystemWhatsApp() {
    return this == WHATSAPP;
  }

  public boolean isExternal() {
    return this != WHATSAPP;
  }
}
