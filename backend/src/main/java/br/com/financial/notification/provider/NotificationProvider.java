package br.com.financial.notification.provider;

import br.com.financial.notification.dto.NotificationRequest;
import br.com.financial.notification.dto.NotificationResult;
import br.com.financial.notification.entity.NotificationChannel;

public interface NotificationProvider {

  String getProviderName();

  boolean supports(NotificationChannel channel);

  NotificationResult send(NotificationRequest request);
}
