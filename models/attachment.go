package models

import (
    "github.com/google/uuid"
    "time"
)

type Attachment struct {
    ID        uuid.UUID  `gorm:"type:uuid;primaryKey"`
    FileName  string     `gorm:"size:255;not null"`
    MIMEType  string     `gorm:"size:100;not null"`
    SizeBytes int64      `gorm:"not null"`
    URL       string     `gorm:"size:500;not null"`
    OwnerID   uuid.UUID  `gorm:"type:uuid;not null"`
    // Polymorphic links – either Expense or Payable
    ExpenseID *uuid.UUID `gorm:"type:uuid"`
    PayableID *uuid.UUID `gorm:"type:uuid"`
    CreatedAt time.Time
}
