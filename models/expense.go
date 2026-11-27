package models

import (
    "time"
    "github.com/google/uuid"
)

type ExpenseStatus int

const (
    ExpenseDraft ExpenseStatus = iota
    ExpenseOpen
    ExpensePartiallyPaid
    ExpensePaid
    ExpenseOverdue
    ExpenseCancelled
    ExpenseWrittenOff
)

type Expense struct {
    ID          uuid.UUID      `gorm:"type:uuid;primaryKey"`
    Category    string         `gorm:"size:100;not null"`
    Supplier    string         `gorm:"size:200;not null"`
    AmountCents int64          `gorm:"not null"`
    IssueDate   time.Time      `gorm:"not null"`
    DueDate     time.Time      `gorm:"not null"`
    Recurring   bool           `gorm:"default:false"`
    Recurrence  *RecurrenceRule `gorm:"foreignKey:RecurrenceID"`
    RecurrenceID *uuid.UUID    `gorm:"type:uuid"`
    Attachments []Attachment   `gorm:"foreignKey:ExpenseID"`
    Payables    []Payable      `gorm:"foreignKey:ExpenseID"`
    Status      ExpenseStatus  `gorm:"type:smallint;default:0"`
    CreatedAt   time.Time
    UpdatedAt   time.Time
    DeletedAt   gorm.DeletedAt `gorm:"index"`
}

// TransitionAllowed checks if a status transition is valid.
func (e *Expense) TransitionAllowed(newStatus ExpenseStatus) bool {
    switch e.Status {
    case ExpenseDraft:
        return newStatus == ExpenseOpen
    case ExpenseOpen:
        return newStatus == ExpensePartiallyPaid || newStatus == ExpensePaid || newStatus == ExpenseOverdue || newStatus == ExpenseCancelled
    case ExpensePartiallyPaid:
        return newStatus == ExpensePaid || newStatus == ExpenseOverdue || newStatus == ExpenseCancelled
    case ExpenseOverdue:
        return newStatus == ExpensePaid || newStatus == ExpenseCancelled
    case ExpensePaid, ExpenseCancelled, ExpenseWrittenOff:
        return false
    default:
        return false
    }
}

// RemainingCents calculates the remaining amount after payments.
func (e *Expense) RemainingCents(db *gorm.DB) (int64, error) {
    var totalPaid int64
    err := db.Model(&Payment{}).Where("expense_id = ?", e.ID).Select("COALESCE(SUM(amount_cents),0)").Scan(&totalPaid).Error
    if err != nil {
        return 0, err
    }
    return e.AmountCents - totalPaid, nil
}
