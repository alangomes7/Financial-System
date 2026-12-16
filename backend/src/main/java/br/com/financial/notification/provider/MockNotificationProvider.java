package br.com.financial.notification.provider;

import br.com.financial.notification.dto.NotificationRequest;
import br.com.financial.notification.dto.NotificationResult;
import br.com.financial.notification.entity.NotificationChannel;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class MockNotificationProvider implements NotificationProvider {

  public static final String PROVIDER_NAME = "MOCK";

  public enum MockBehavior {
    SUCCESS,
    TEMPORARY_FAILURE,
    PERMANENT_FAILURE
  }

  private final AtomicReference<MockBehavior> behavior =
      new AtomicReference<>(MockBehavior.SUCCESS);

  public void setBehavior(MockBehavior behavior) {
    this.behavior.set(behavior == null ? MockBehavior.SUCCESS : behavior);
  }

  public void reset() {
    this.behavior.set(MockBehavior.SUCCESS);
  }

  @Override
  public String getProviderName() {
    return PROVIDER_NAME;
  }

  @Override
  public boolean supports(NotificationChannel channel) {
    return channel != null;
  }

  @Override
  public NotificationResult send(NotificationRequest request) {
    MockBehavior currentBehavior = behavior.get();
    return switch (currentBehavior) {
      case SUCCESS -> {
        String externalId = "mock-" + UUID.randomUUID();
        log.info(
            "Mock notification sent: companyId={}, reminderId={}, channel={}, recipient={}, externalId={}",
            request.companyId(),
            request.reminderId(),
            request.channel(),
            request.recipientContact(),
            externalId);
        yield NotificationResult.sent(
            PROVIDER_NAME, externalId, "{\"provider\":\"MOCK\",\"status\":\"accepted\"}");
      }
      case TEMPORARY_FAILURE -> {
        log.warn(
            "Mock notification temporary failure: companyId={}, reminderId={}",
            request.companyId(),
            request.reminderId());
        yield NotificationResult.failedTemporary(
            PROVIDER_NAME,
            "Temporary provider timeout",
            "{\"provider\":\"MOCK\",\"error\":\"temporary_timeout\"}");
      }
      case PERMANENT_FAILURE -> {
        log.warn(
            "Mock notification permanent failure: companyId={}, reminderId={}",
            request.companyId(),
            request.reminderId());
        yield NotificationResult.failedPermanent(
            PROVIDER_NAME,
            "Permanent delivery rejection",
            "{\"provider\":\"MOCK\",\"error\":\"invalid_recipient\"}");
      }
    };
  }
}
