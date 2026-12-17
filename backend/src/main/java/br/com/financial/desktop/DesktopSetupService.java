package br.com.financial.desktop;

import br.com.financial.auth.dto.AuthTokenResponse;
import br.com.financial.auth.dto.LoginRequest;
import br.com.financial.auth.service.AuthService;
import br.com.financial.common.exception.BadRequestException;
import br.com.financial.common.exception.ConflictException;
import br.com.financial.company.dto.CompanyResponse;
import br.com.financial.company.dto.CreateCompanyRequest;
import br.com.financial.company.repository.CompanyAccountRepository;
import br.com.financial.company.repository.CompanyRepository;
import br.com.financial.company.service.CompanyService;
import br.com.financial.config.DesktopProperties;
import br.com.financial.desktop.dto.DesktopFirstRunSetupRequest;
import br.com.financial.desktop.dto.DesktopSetupStatusResponse;
import br.com.financial.notification.entity.NotificationChannel;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.repository.CompanySettingsRepository;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Profile("desktop")
@Service
@RequiredArgsConstructor
public class DesktopSetupService {

  private static final String DEFAULT_TIMEZONE = "America/Sao_Paulo";

  private final CompanyRepository companyRepository;
  private final CompanyAccountRepository companyAccountRepository;
  private final CompanyService companyService;
  private final CompanySettingsRepository companySettingsRepository;
  private final AuthService authService;
  private final DesktopProperties desktopProperties;
  private final JdbcTemplate jdbcTemplate;

  @Value("${spring.datasource.url:}")
  private String datasourceUrl;

  @Transactional(readOnly = true)
  public DesktopSetupStatusResponse getStatus() {
    boolean initialized =
        companyRepository.count() > 0 && companyAccountRepository.count() > 0;
    String schemaVersion = DesktopBackupArchive.readSchemaVersion(jdbcTemplate);
    String dbName = extractDatabaseFileName(datasourceUrl);
    return new DesktopSetupStatusResponse(
        initialized, desktopProperties.getAppVersion(), schemaVersion, dbName);
  }

  @Transactional
  public AuthTokenResponse initialize(DesktopFirstRunSetupRequest request) {
    if (companyRepository.count() > 0 || companyAccountRepository.count() > 0) {
      throw new ConflictException("Desktop application is already initialized. Please sign in.");
    }

    ZoneId zoneId = resolveZoneId(request.timezone());

    CompanyResponse company =
        companyService.createCompany(
            new CreateCompanyRequest(
                request.taxIdentifier(),
                request.name(),
                request.email(),
                request.phone(),
                request.address(),
                request.accountEmail(),
                request.accountPassword()));

    CompanySettings settings = new CompanySettings();
    settings.setCompanyId(company.id());
    settings.setTimezone(zoneId.getId());
    settings.setDefaultReminderChannel(NotificationChannel.EXTERNAL);
    companySettingsRepository.save(settings);

    return authService.loginCompany(
        new LoginRequest(request.accountEmail(), request.accountPassword()));
  }

  private static ZoneId resolveZoneId(String rawTimezone) {
    String candidate = StringUtils.hasText(rawTimezone) ? rawTimezone.trim() : DEFAULT_TIMEZONE;
    try {
      return ZoneId.of(candidate);
    } catch (DateTimeException ex) {
      throw new BadRequestException("Invalid timezone identifier: " + candidate);
    }
  }

  private static String extractDatabaseFileName(String url) {
    if (!StringUtils.hasText(url) || !url.startsWith("jdbc:sqlite:")) {
      return "financial.db";
    }
    String raw = url.substring("jdbc:sqlite:".length());
    int q = raw.indexOf('?');
    if (q >= 0) {
      raw = raw.substring(0, q);
    }
    try {
      Path fileName = Path.of(raw.trim()).getFileName();
      return fileName != null ? fileName.toString() : "financial.db";
    } catch (Exception ignored) {
      return "financial.db";
    }
  }
}
