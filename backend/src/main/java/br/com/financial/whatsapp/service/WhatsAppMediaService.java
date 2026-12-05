package br.com.financial.whatsapp.service;

import br.com.financial.audit.AuditAction;
import br.com.financial.audit.AuditService;
import br.com.financial.auth.AccountType;
import br.com.financial.expense.AttachmentDownload;
import br.com.financial.expense.AttachmentStorage;
import br.com.financial.shared.exceptions.ResourceNotFoundException;
import br.com.financial.whatsapp.entity.WhatsAppMediaEntity;
import br.com.financial.whatsapp.repository.WhatsAppMediaRepository;
import br.com.financial.whatsapp.service.WhatsAppMediaValidator.ValidatedMedia;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WhatsAppMediaService {

  private final WhatsAppMediaRepository mediaRepository;
  private final AttachmentStorage attachmentStorage;
  private final AuditService auditService;

  public WhatsAppMediaService(
      WhatsAppMediaRepository mediaRepository,
      AttachmentStorage attachmentStorage,
      AuditService auditService) {
    this.mediaRepository = mediaRepository;
    this.attachmentStorage = attachmentStorage;
    this.auditService = auditService;
  }

  @Transactional
  public WhatsAppMediaEntity storeValidatedMedia(
      UUID companyId, UUID messageId, UUID actorId, ValidatedMedia validated) {
    String storageKey = "wa-" + UUID.randomUUID() + validated.extension();
    attachmentStorage.store(companyId, storageKey, validated.content());

    WhatsAppMediaEntity entity = new WhatsAppMediaEntity();
    entity.setCompanyId(companyId);
    entity.setMessageId(messageId);
    entity.setOriginalFilename(validated.originalFilename());
    entity.setContentType(validated.contentType());
    entity.setFileSize(validated.content().length);
    entity.setStorageKey(storageKey);
    entity.setSha256Checksum(validated.sha256Checksum());
    WhatsAppMediaEntity saved = mediaRepository.save(entity);

    auditService.record(
        companyId,
        actorId,
        AccountType.COMPANY,
        AuditAction.WHATSAPP_MEDIA_UPLOADED,
        "WHATSAPP_MEDIA",
        saved.getId());
    return saved;
  }

  @Transactional(readOnly = true)
  public AttachmentDownload loadMediaForDownload(UUID companyId, UUID mediaId) {
    WhatsAppMediaEntity entity =
        mediaRepository
            .findByIdAndCompanyId(mediaId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("WhatsApp media not found"));
    byte[] bytes = attachmentStorage.load(companyId, entity.getStorageKey());
    return new AttachmentDownload(
        entity.getOriginalFilename(), entity.getContentType(), entity.getFileSize(), bytes);
  }
}
