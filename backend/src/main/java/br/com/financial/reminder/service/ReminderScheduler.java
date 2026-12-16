package br.com.financial.reminder.service;

import br.com.financial.notification.service.NotificationService;
import br.com.financial.reminder.repository.ReminderRepository;
import br.com.financial.settings.entity.CompanySettings;
import br.com.financial.settings.repository.CompanySettingsRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReminderScheduler {

  private static final int BATCH_SIZE = 50;

  private final ReminderRepository reminderRepository;
  private final NotificationService notificationService;
  private final CompanySettingsRepository companySettingsRepository;
  private final ReminderService reminderService;
  private final Clock clock;

  @Scheduled(fixedDelayString = "${app.notifications.poll-interval-ms:30000}")
  public int processDueAndRetryableReminders() {
    Instant now = Instant.now(clock);
    List<UUID> dueIds = reminderRepository.findDueOrRetryableReminderIds(now, BATCH_SIZE);
    int processed = 0;

    for (UUID reminderId : dueIds) {
      try {
        if (notificationService.processReminder(null, reminderId, false).isPresent()) {
          processed++;
        }
      } catch (RuntimeException ex) {
        log.error("Failed processing scheduled reminder {}", reminderId, ex);
      }
    }
    return processed;
  }

  @Scheduled(fixedDelayString = "${app.notifications.automatic-generation-interval-ms:300000}")
  public int generateAutomaticRemindersForAllEnabledCompanies() {
    List<CompanySettings> enabledSettings =
        companySettingsRepository.findAllByAutomaticRemindersEnabledTrue();
    int totalGenerated = 0;

    for (CompanySettings settings : enabledSettings) {
      try {
        totalGenerated +=
            reminderService.generateAutomaticRemindersForCompany(settings.getCompanyId());
      } catch (RuntimeException ex) {
        log.error(
            "Failed generating automatic reminders for company {}", settings.getCompanyId(), ex);
      }
    }
    return totalGenerated;
  }
}
