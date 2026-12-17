package br.com.financial.settings.service;

import br.com.financial.common.exception.BadRequestException;
import br.com.financial.notification.entity.NotificationChannel;
import br.com.financial.security.TenantAccessGuard;
import br.com.financial.settings.dto.CompanySettingsResponse;
import br.com.financial.settings.dto.UpdateCompanySettingsRequest;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.repository.CompanySettingsRepository;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CompanySettingsService {

  private final CompanySettingsRepository companySettingsRepository;
  private final TenantAccessGuard tenantAccessGuard;

  @Transactional
  public CompanySettingsResponse getCurrentSettings() {
    UUID companyId = tenantAccessGuard.requireTenantId();
    CompanySettings settings = getOrCreateDefaults(companyId);
    return toResponse(settings);
  }

  @Transactional
  public CompanySettingsResponse updateCurrentSettings(UpdateCompanySettingsRequest request) {
    UUID companyId = tenantAccessGuard.requireTenantId();
    ZoneId zoneId = parseZoneId(request.timezone());

    CompanySettings settings = getOrCreateDefaults(companyId);
    settings.setAutomaticRemindersEnabled(request.automaticRemindersEnabled());
    settings.setReminderDaysBefore(request.reminderDaysBefore());
    settings.setReminderDaysAfter(request.reminderDaysAfter());
    settings.setMaxRemindersPerInstallment(request.maxRemindersPerInstallment());
    settings.setMinimumReminderIntervalDays(request.minimumReminderIntervalDays());
    settings.setTimezone(zoneId.getId());
    if (request.defaultReminderChannel() != null) {
      settings.setDefaultReminderChannel(request.defaultReminderChannel());
    } else if (settings.getDefaultReminderChannel() == null) {
      settings.setDefaultReminderChannel(NotificationChannel.WHATSAPP);
    }

    settings = companySettingsRepository.save(settings);
    return toResponse(settings);
  }

  @Transactional(readOnly = true)
  public CompanySettings resolveSettingsOrDefault(UUID companyId) {
    return companySettingsRepository
        .findByCompanyId(companyId)
        .orElseGet(() -> defaultEntity(companyId));
  }

  public ZoneId resolveZoneId(CompanySettings settings) {
    return parseZoneId(settings.getTimezone());
  }

  private CompanySettings getOrCreateDefaults(UUID companyId) {
    return companySettingsRepository
        .findByCompanyId(companyId)
        .orElseGet(() -> companySettingsRepository.save(defaultEntity(companyId)));
  }

  private static CompanySettings defaultEntity(UUID companyId) {
    CompanySettings settings = new CompanySettings();
    settings.setCompanyId(companyId);
    return settings;
  }

  private static ZoneId parseZoneId(String rawTimezone) {
    try {
      return ZoneId.of(rawTimezone.trim());
    } catch (DateTimeException ex) {
      throw new BadRequestException("Invalid timezone identifier: " + rawTimezone);
    }
  }

  private static CompanySettingsResponse toResponse(CompanySettings settings) {
    return new CompanySettingsResponse(
        settings.getId(),
        settings.getCompanyId(),
        settings.isAutomaticRemindersEnabled(),
        settings.getReminderDaysBefore(),
        settings.getReminderDaysAfter(),
        settings.getMaxRemindersPerInstallment(),
        settings.getMinimumReminderIntervalDays(),
        settings.getTimezone(),
        settings.getDefaultReminderChannel() != null
            ? settings.getDefaultReminderChannel()
            : NotificationChannel.WHATSAPP,
        settings.getCreatedAt(),
        settings.getUpdatedAt());
  }
}
