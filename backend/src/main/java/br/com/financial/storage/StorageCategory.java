package br.com.financial.storage;

public enum StorageCategory {
  CUSTOMER_PHOTOS("customers/photos"),
  COMPANY_LOGOS("companies/logos"),
  PDF_ASSETS("companies/pdf-assets");

  private final String path;

  StorageCategory(String path) {
    this.path = path;
  }

  public String getPath() {
    return path;
  }
}
