package br.com.financial.notification;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.financial.notification.dto.NotificationRequest;
import br.com.financial.notification.dto.NotificationResult;
import br.com.financial.notification.entity.NotificationChannel;
import br.com.financial.notification.entity.NotificationStatus;
import br.com.financial.notification.provider.MockNotificationProvider;
import br.com.financial.notification.provider.MockNotificationProvider.MockBehavior;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MockNotificationProviderTest {

  private final MockNotificationProvider provider = new MockNotificationProvider();

  @Test
  void shouldSimulateSuccessTemporaryFailureAndPermanentFailure() {
    NotificationRequest request =
        new NotificationRequest(
            UUID.randomUUID(),
            UUID.randomUUID(),
            NotificationChannel.WHATSAPP,
            "Alice",
            "+5511999998888",
            "Reminder message",
            List.of());

    assertThat(provider.getProviderName()).isEqualTo("MOCK");
    assertThat(provider.supports(NotificationChannel.WHATSAPP)).isTrue();

    provider.reset();
    NotificationResult success = provider.send(request);
    assertThat(success.success()).isTrue();
    assertThat(success.status()).isEqualTo(NotificationStatus.SENT);
    assertThat(success.externalMessageId()).startsWith("mock-");
    assertThat(success.retryable()).isFalse();

    provider.setBehavior(MockBehavior.TEMPORARY_FAILURE);
    NotificationResult tempFail = provider.send(request);
    assertThat(tempFail.success()).isFalse();
    assertThat(tempFail.status()).isEqualTo(NotificationStatus.FAILED);
    assertThat(tempFail.retryable()).isTrue();

    provider.setBehavior(MockBehavior.PERMANENT_FAILURE);
    NotificationResult permFail = provider.send(request);
    assertThat(permFail.success()).isFalse();
    assertThat(permFail.status()).isEqualTo(NotificationStatus.FAILED);
    assertThat(permFail.retryable()).isFalse();
  }
}
