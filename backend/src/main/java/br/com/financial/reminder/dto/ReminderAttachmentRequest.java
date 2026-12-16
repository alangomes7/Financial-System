package br.com.financial.reminder.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReminderAttachmentRequest(
    @NotBlank(message = "File name is required") @Size(max = 255) String fileName,
    @NotBlank(message = "File URL is required") @Size(max = 2000) String fileUrl,
    @NotBlank(message = "File type is required") @Size(max = 100) String fileType,
    @NotNull(message = "File size is required")
        @Min(value = 1, message = "File size must be positive")
        Long fileSize) {}
