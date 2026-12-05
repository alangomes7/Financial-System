package br.com.financial.notification;

import br.com.financial.customer.CustomerModel;
import br.com.financial.sale.AccountReceivableModel;
import br.com.financial.sale.SaleModel;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "reminders")
public class ReminderModel {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "customer_id", nullable = false)
  private CustomerModel customer;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "sale_id", nullable = false)
  private SaleModel sale;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "receivable_id")
  private AccountReceivableModel receivable;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "rule_id")
  private ReminderRuleModel rule;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private NotificationChannel channel;

  @Column(name = "recipient_phone", length = 30)
  private String recipientPhone;

  @Column(name = "message_content", columnDefinition = "TEXT")
  private String messageContent;

  @Column(name = "scheduled_at", nullable = false)
  private Instant scheduledAt;

  @Column(name = "sent_at")
  private Instant sentAt;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private ReminderStatus status;

  @Column(name = "deduplication_key", nullable = false)
  private String deduplicationKey;

  @Column(name = "attempt_count", nullable = false)
  private int attemptCount;

  @Column(name = "next_attempt_at")
  private Instant nextAttemptAt;

  @Column(name = "provider_message_id")
  private String providerMessageId;

  @Column(name = "last_error")
  private String lastError;

  @Column(name = "created_by")
  private UUID createdBy;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public UUID getId() {
    return id;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public void setCompanyId(UUID companyId) {
    this.companyId = companyId;
  }

  public CustomerModel getCustomer() {
    return customer;
  }

  public void setCustomer(CustomerModel customer) {
    this.customer = customer;
  }

  public SaleModel getSale() {
    return sale;
  }

  public void setSale(SaleModel sale) {
    this.sale = sale;
  }

  public AccountReceivableModel getReceivable() {
    return receivable;
  }

  public void setReceivable(AccountReceivableModel v) {
    receivable = v;
  }

  public ReminderRuleModel getRule() {
    return rule;
  }

  public void setRule(ReminderRuleModel v) {
    rule = v;
  }

  public NotificationChannel getChannel() {
    return channel;
  }

  public void setChannel(NotificationChannel v) {
    channel = v;
  }

  public String getRecipientPhone() {
    return recipientPhone;
  }

  public void setRecipientPhone(String recipientPhone) {
    this.recipientPhone = recipientPhone;
  }

  public String getMessageContent() {
    return messageContent;
  }

  public void setMessageContent(String messageContent) {
    this.messageContent = messageContent;
  }

  public Instant getScheduledAt() {
    return scheduledAt;
  }

  public void setScheduledAt(Instant v) {
    scheduledAt = v;
  }

  public Instant getSentAt() {
    return sentAt;
  }

  public void setSentAt(Instant sentAt) {
    this.sentAt = sentAt;
  }

  public ReminderStatus getStatus() {
    return status;
  }

  public void setStatus(ReminderStatus v) {
    status = v;
  }

  public String getDeduplicationKey() {
    return deduplicationKey;
  }

  public void setDeduplicationKey(String v) {
    deduplicationKey = v;
  }

  public int getAttemptCount() {
    return attemptCount;
  }

  public void setAttemptCount(int v) {
    attemptCount = v;
  }

  public Instant getNextAttemptAt() {
    return nextAttemptAt;
  }

  public void setNextAttemptAt(Instant v) {
    nextAttemptAt = v;
  }

  public String getProviderMessageId() {
    return providerMessageId;
  }

  public void setProviderMessageId(String v) {
    providerMessageId = v;
  }

  public String getLastError() {
    return lastError;
  }

  public void setLastError(String v) {
    lastError = v;
  }

  public UUID getCreatedBy() {
    return createdBy;
  }

  public void setCreatedBy(UUID v) {
    createdBy = v;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
