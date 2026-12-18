package br.com.financial.storage;

public enum StorageCategory {
  CUSTOMER_PHOTOS("customers/photos"),
  REMINDER_ATTACHMENTS("reminders/attachments");

  private final String path;

  StorageCategory(String path) {
    this.path = path;
  }

  public String getPath() {
    return path;
  }
}
