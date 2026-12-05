package br.com.financial.notification;

import br.com.financial.customer.CustomerModel;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification_preferences")
public class NotificationPreferenceModel {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "customer_id", nullable = false)
  private CustomerModel customer;

  @Column(name = "email_enabled", nullable = false)
  private boolean emailEnabled = true;

  @Column(name = "whatsapp_enabled", nullable = false)
  private boolean whatsappEnabled;

  @Column(name = "opted_out", nullable = false)
  private boolean optedOut;

  @Column(name = "email_consent_at")
  private Instant emailConsentAt;

  @Column(name = "whatsapp_consent_at")
  private Instant whatsappConsentAt;

  @Column(name = "last_inbound_whatsapp_at")
  private Instant lastInboundWhatsappAt;

  @Column(name = "whatsapp_opt_out_at")
  private Instant whatsappOptOutAt;

  @Column(name = "updated_by")
  private UUID updatedBy;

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

  public void setCustomer(CustomerModel v) {
    customer = v;
  }

  public boolean isEmailEnabled() {
    return emailEnabled;
  }

  public void setEmailEnabled(boolean v) {
    emailEnabled = v;
  }

  public boolean isWhatsappEnabled() {
    return whatsappEnabled;
  }

  public void setWhatsappEnabled(boolean v) {
    whatsappEnabled = v;
  }

  public boolean isOptedOut() {
    return optedOut;
  }

  public void setOptedOut(boolean v) {
    optedOut = v;
  }

  public Instant getEmailConsentAt() {
    return emailConsentAt;
  }

  public void setEmailConsentAt(Instant v) {
    emailConsentAt = v;
  }

  public Instant getWhatsappConsentAt() {
    return whatsappConsentAt;
  }

  public void setWhatsappConsentAt(Instant v) {
    whatsappConsentAt = v;
  }

  public Instant getLastInboundWhatsappAt() {
    return lastInboundWhatsappAt;
  }

  public void setLastInboundWhatsappAt(Instant v) {
    lastInboundWhatsappAt = v;
  }

  public Instant getWhatsappOptOutAt() {
    return whatsappOptOutAt;
  }

  public void setWhatsappOptOutAt(Instant v) {
    whatsappOptOutAt = v;
  }

  public UUID getUpdatedBy() {
    return updatedBy;
  }

  public void setUpdatedBy(UUID v) {
    updatedBy = v;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(Instant v) {
    updatedAt = v;
  }
}
