package br.com.financial.pdf.design;

import br.com.financial.pdf.design.CompanyPdfAssetService.AssetDownload;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/settings/pdf-design")
@PreAuthorize("hasRole('COMPANY_ACCOUNT')")
@RequiredArgsConstructor
public class CompanyPdfSettingsController {

  private final CompanyPdfSettingsService pdfSettingsService;
  private final CompanyPdfAssetService pdfAssetService;

  @GetMapping
  public ResponseEntity<CompanyPdfSettingsResponse> getPdfDesign() {
    return ResponseEntity.ok(pdfSettingsService.getCurrentPdfSettings());
  }

  @PutMapping
  public ResponseEntity<CompanyPdfSettingsResponse> updatePdfDesign(
      @RequestBody UpdateCompanyPdfSettingsRequest request) {
    return ResponseEntity.ok(pdfSettingsService.updateCurrentPdfSettings(request));
  }

  @PostMapping("/reset")
  public ResponseEntity<CompanyPdfSettingsResponse> resetPdfDesign() {
    return ResponseEntity.ok(pdfSettingsService.resetCurrentPdfSettings());
  }

  @PostMapping("/preview")
  public ResponseEntity<byte[]> previewPdf(
      @RequestBody(required = false) UpdateCompanyPdfSettingsRequest draft) {
    byte[] bytes = pdfSettingsService.generatePreviewPdf(draft);
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_PDF);
    headers.setContentDisposition(
        ContentDisposition.inline().filename("pdf-design-preview.pdf").build());
    headers.setContentLength(bytes.length);
    return new ResponseEntity<>(bytes, headers, HttpStatus.OK);
  }

  @GetMapping("/assets")
  public ResponseEntity<List<PdfAssetResponse>> listAssets() {
    return ResponseEntity.ok(pdfAssetService.listAssets());
  }

  @PostMapping(value = "/assets", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<PdfAssetResponse> uploadAsset(@RequestPart("file") MultipartFile file) {
    return ResponseEntity.status(HttpStatus.CREATED).body(pdfAssetService.uploadAsset(file));
  }

  @GetMapping("/assets/{assetId}")
  public ResponseEntity<Resource> getAsset(@PathVariable UUID assetId) {
    AssetDownload download = pdfAssetService.loadAsset(assetId);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(download.contentType()))
        .cacheControl(CacheControl.maxAge(5, TimeUnit.MINUTES).cachePrivate())
        .body(download.resource());
  }

  @DeleteMapping("/assets/{assetId}")
  public ResponseEntity<Void> deleteAsset(@PathVariable UUID assetId) {
    pdfAssetService.deleteAsset(assetId);
    return ResponseEntity.noContent().build();
  }
}
