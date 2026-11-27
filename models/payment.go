package models

import (
    "github.com/google/uuid"
    "time"
)

type Payment struct {
    ID          uuid.UUID `gorm:"type:uuid;primaryKey"`
    PayableID   uuid.UUID `gorm:"type:uuid;index;not null"`
    AmountCents int64     `gorm:"not null"`
    PaidAt      time.Time `gorm:"not null"`
    Method      string    `gorm:"size:50"`
    Reference   string    `gorm:"size:100"`
    CreatedAt   time.Time
}
