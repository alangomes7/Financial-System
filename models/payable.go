package models

import (
    "github.com/google/uuid"
    "gorm.io/gorm"
    "time"
)

type PayableStatus int

const (
    PayableOpen PayableStatus = iota
    PayablePartiallyPaid
    PayablePaid
    PayableOverdue
    PayableCancelled
)

type Payable struct {
    ID          uuid.UUID      `gorm:"type:uuid;primaryKey"`
    ExpenseID   uuid.UUID      `gorm:"type:uuid;index"`
    AmountCents int64          `gorm:"not null"`
    DueDate     time.Time      `gorm:"not null"`
    Status      PayableStatus  `gorm:"type:smallint;default:0"`
    Attachments []Attachment   `gorm:"foreignKey:PayableID"`
    Payments    []Payment      `gorm:"foreignKey:PayableID"`
    CreatedAt   time.Time
    UpdatedAt   time.Time
    DeletedAt   gorm.DeletedAt `gorm:"index"`
}

// TransitionAllowed validates a status change for a Payable.
func (p *Payable) TransitionAllowed(newStatus PayableStatus) bool {
    switch p.Status {
    case PayableOpen:
        return newStatus == PayablePartiallyPaid || newStatus == PayablePaid || newStatus == PayableOverdue || newStatus == PayableCancelled
    case PayablePartiallyPaid:
        return newStatus == PayablePaid || newStatus == PayableOverdue || newStatus == PayableCancelled
    case PayableOverdue:
        return newStatus == PayablePaid || newStatus == PayableCancelled
    case PayablePaid, PayableCancelled:
        return false
    default:
        return false
    }
}

// RemainingCents computes remaining amount after payments.
func (p *Payable) RemainingCents(db *gorm.DB) (int64, error) {
    var totalPaid int64
    err := db.Model(&Payment{}).Where("payable_id = ?", p.ID).Select("COALESCE(SUM(amount_cents),0)").Scan(&totalPaid).Error
    if err != nil {
        return 0, err
    }
    return p.AmountCents - totalPaid, nil
}
