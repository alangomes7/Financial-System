package br.com.financial.settings.dto;

import jakarta.validation.constraints.Pattern;

public record UpdateCompanyBrandingRequest(
    @Pattern(
            regexp = "^\\s*(#[0-9A-Fa-f]{6})?\\s*$",
            message = "Primary brand color must be a #RRGGBB hex code")
        String brandPrimaryColor,
    @Pattern(
            regexp = "^\\s*(#[0-9A-Fa-f]{6})?\\s*$",
            message = "Secondary brand color must be a #RRGGBB hex code")
        String brandSecondaryColor,
    @Pattern(
            regexp = "^\\s*(#[0-9A-Fa-f]{6})?\\s*$",
            message = "Accent brand color must be a #RRGGBB hex code")
        String brandAccentColor,
    Float logoWidthPt,
    Float logoHeightPt) {

  public UpdateCompanyBrandingRequest(
      String brandPrimaryColor, String brandSecondaryColor, String brandAccentColor) {
    this(brandPrimaryColor, brandSecondaryColor, brandAccentColor, null, null);
  }
}
