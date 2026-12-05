package br.com.financial.whatsapp.controller;

import br.com.financial.auth.AuthenticatedPrincipal;
import br.com.financial.auth.PrincipalResolver;
import br.com.financial.expense.AttachmentDownload;
import br.com.financial.shared.exceptions.InvalidRequestException;
import br.com.financial.shared.pagination.PageResponse;
import br.com.financial.whatsapp.dto.EmbeddedSignupRequest;
import br.com.financial.whatsapp.dto.WhatsAppCustomerPolicyRequest;
import br.com.financial.whatsapp.dto.WhatsAppCustomerPolicyResponse;
import br.com.financial.whatsapp.dto.WhatsAppIntegrationResponse;
import br.com.financial.whatsapp.dto.WhatsAppMessageResponse;
import br.com.financial.whatsapp.dto.WhatsAppMessageStatusResponse;
import br.com.financial.whatsapp.dto.WhatsAppSetupStatusResponse;
import br.com.financial.whatsapp.dto.WhatsAppTemplateRequest;
import br.com.financial.whatsapp.dto.WhatsAppTemplateResponse;
import br.com.financial.whatsapp.dto.WhatsAppTestMessageRequest;
import br.com.financial.whatsapp.dto.WhatsAppTextMessageRequest;
import br.com.financial.whatsapp.entity.WhatsAppMessagePurpose;
import br.com.financial.whatsapp.entity.WhatsAppMessageStatus;
import br.com.financial.whatsapp.entity.WhatsAppTemplateStatus;
import br.com.financial.whatsapp.service.WhatsAppIntegrationService;
import br.com.financial.whatsapp.service.WhatsAppMediaService;
import br.com.financial.whatsapp.service.WhatsAppMessageService;
import br.com.financial.whatsapp.service.WhatsAppPolicyService;
import br.com.financial.whatsapp.service.WhatsAppTemplateService;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping({"/api/v1/whatsapp", "/api/whatsapp"})
@PreAuthorize("hasRole('COMPANY')")
public class WhatsAppController {

  private static final Set<String> SORTABLE_PROPERTIES =
      Set.of("createdAt", "sentAt", "deliveredAt", "readAt", "status", "messageType", "purpose");

  private final PrincipalResolver principalResolver;
  private final WhatsAppIntegrationService integrationService;
  private final WhatsAppMessageService messageService;
  private final WhatsAppMediaService mediaService;
  private final WhatsAppTemplateService templateService;
  private final WhatsAppPolicyService policyService;

  public WhatsAppController(
      PrincipalResolver principalResolver,
      WhatsAppIntegrationService integrationService,
      WhatsAppMessageService messageService,
      WhatsAppMediaService mediaService,
      WhatsAppTemplateService templateService,
      WhatsAppPolicyService policyService) {
    this.principalResolver = principalResolver;
    this.integrationService = integrationService;
    this.messageService = messageService;
    this.mediaService = mediaService;
    this.templateService = templateService;
    this.policyService = policyService;
  }

  @GetMapping("/setup/status")
  public ResponseEntity<WhatsAppSetupStatusResponse> getSetupStatus(Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(integrationService.getSetupStatus(principal.companyId()));
  }

  @GetMapping("/integration")
  public ResponseEntity<WhatsAppIntegrationResponse> getIntegration(Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(integrationService.getIntegration(principal.companyId()));
  }

  @PostMapping("/integration/embedded-signup")
  public ResponseEntity<WhatsAppIntegrationResponse> connectEmbeddedSignup(
      @Valid @RequestBody EmbeddedSignupRequest request, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        integrationService.connectEmbeddedSignup(
            principal.companyId(), principal.accountId(), request));
  }

  @PostMapping("/integration/verify")
  public ResponseEntity<WhatsAppIntegrationResponse> verifyConnection(
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        integrationService.verifyConnection(principal.companyId(), principal.accountId()));
  }

  @DeleteMapping("/integration")
  public ResponseEntity<Void> disconnect(Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    integrationService.disconnect(principal.companyId(), principal.accountId());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/integration/test")
  public ResponseEntity<WhatsAppMessageResponse> sendTestMessage(
      @Valid @RequestBody WhatsAppTestMessageRequest request, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.accepted()
        .body(
            messageService.queueTestMessage(principal.companyId(), principal.accountId(), request));
  }

  @PostMapping("/messages/text")
  public ResponseEntity<WhatsAppMessageResponse> sendText(
      @Valid @RequestBody WhatsAppTextMessageRequest request, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.accepted()
        .body(
            messageService.queueTextOrTemplateMessage(
                principal.companyId(), principal.accountId(), request));
  }

  @PostMapping(value = "/messages/document", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<WhatsAppMessageResponse> sendDocument(
      @RequestParam UUID customerId,
      @RequestParam(required = false) UUID saleId,
      @RequestParam(required = false) WhatsAppMessagePurpose purpose,
      @RequestParam(required = false) String caption,
      @RequestParam String idempotencyKey,
      @RequestParam(required = false) MultipartFile file,
      @RequestParam(defaultValue = "false") boolean useLatestSalePdf,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.accepted()
        .body(
            messageService.queueDocumentMessage(
                principal.companyId(),
                principal.accountId(),
                customerId,
                saleId,
                purpose,
                caption,
                idempotencyKey,
                file,
                useLatestSalePdf));
  }

  @PostMapping(value = "/messages/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<WhatsAppMessageResponse> sendImage(
      @RequestParam UUID customerId,
      @RequestParam(required = false) UUID saleId,
      @RequestParam(required = false) WhatsAppMessagePurpose purpose,
      @RequestParam(required = false) String caption,
      @RequestParam String idempotencyKey,
      @RequestParam MultipartFile file,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.accepted()
        .body(
            messageService.queueImageMessage(
                principal.companyId(),
                principal.accountId(),
                customerId,
                saleId,
                purpose,
                caption,
                idempotencyKey,
                file));
  }

  @GetMapping("/messages")
  public ResponseEntity<PageResponse<WhatsAppMessageResponse>> listMessages(
      @RequestParam(required = false) UUID customerId,
      @RequestParam(required = false) UUID saleId,
      @RequestParam(required = false) WhatsAppMessageStatus status,
      @RequestParam(required = false) WhatsAppMessagePurpose purpose,
      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
          Pageable pageable,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    pageable.getSort().stream()
        .map(Sort.Order::getProperty)
        .filter(property -> !SORTABLE_PROPERTIES.contains(property))
        .findFirst()
        .ifPresent(
            property -> {
              throw new InvalidRequestException("Unsupported sort property: " + property);
            });
    Page<WhatsAppMessageResponse> result =
        messageService.listMessages(
            principal.companyId(), customerId, saleId, status, purpose, pageable);
    return ResponseEntity.ok(PageResponse.from(result));
  }

  @GetMapping("/messages/{id}")
  public ResponseEntity<WhatsAppMessageResponse> getMessage(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(messageService.getMessage(principal.companyId(), id));
  }

  @GetMapping("/messages/{id}/status")
  public ResponseEntity<WhatsAppMessageStatusResponse> getMessageStatus(
      @PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(messageService.getMessageStatus(principal.companyId(), id));
  }

  @GetMapping("/media/{mediaId}")
  public ResponseEntity<byte[]> downloadMedia(
      @PathVariable UUID mediaId, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    AttachmentDownload download = mediaService.loadMediaForDownload(principal.companyId(), mediaId);
    ContentDisposition disposition =
        ContentDisposition.attachment()
            .filename(download.originalFilename(), StandardCharsets.UTF_8)
            .build();
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(download.contentType()))
        .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
        .header("X-Content-Type-Options", "nosniff")
        .body(download.content());
  }

  @GetMapping("/templates")
  public ResponseEntity<List<WhatsAppTemplateResponse>> listTemplates(
      @RequestParam(required = false) WhatsAppTemplateStatus status,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(templateService.listTemplates(principal.companyId(), status));
  }

  @PostMapping("/templates")
  public ResponseEntity<WhatsAppTemplateResponse> upsertTemplate(
      @Valid @RequestBody WhatsAppTemplateRequest request, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(templateService.upsertTemplate(principal.companyId(), request));
  }

  @PostMapping("/templates/sync")
  public ResponseEntity<List<WhatsAppTemplateResponse>> syncTemplates(
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        templateService.syncFromMeta(principal.companyId(), principal.accountId()));
  }

  @DeleteMapping("/templates/{id}")
  public ResponseEntity<Void> deleteTemplate(@PathVariable UUID id, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    templateService.deleteTemplate(principal.companyId(), id);
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/customers/{customerId}/policy")
  public ResponseEntity<WhatsAppCustomerPolicyResponse> getCustomerPolicy(
      @PathVariable UUID customerId, Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(policyService.getCustomerPolicy(principal.companyId(), customerId));
  }

  @PutMapping("/customers/{customerId}/policy")
  public ResponseEntity<WhatsAppCustomerPolicyResponse> updateCustomerPolicy(
      @PathVariable UUID customerId,
      @Valid @RequestBody WhatsAppCustomerPolicyRequest request,
      Authentication authentication) {
    AuthenticatedPrincipal principal = principalResolver.requireCompany(authentication);
    return ResponseEntity.ok(
        policyService.updateCustomerPolicy(
            principal.companyId(), customerId, principal.accountId(), request));
  }
}
