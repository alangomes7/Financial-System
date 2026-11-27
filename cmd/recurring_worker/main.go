package main

import (
    "log"
    "time"

    "github.com/yourorg/financial-system/internal/database"
    "github.com/yourorg/financial-system/models"
    "gorm.io/gorm"
)

func main() {
    // Initialize DB (replace with your actual DB init)
    db, err := database.Open()
    if err != nil {
        log.Fatalf("failed to open database: %v", err)
    }
    log.Println("Recurring expense worker started")

    // Run daily at midnight (adjust as needed)
    ticker := time.NewTicker(24 * time.Hour)
    defer ticker.Stop()
    // Run immediately on start
    processRecurrences(db)
    for range ticker.C {
        processRecurrences(db)
    }
}

func processRecurrences(db *gorm.DB) {
    log.Println("Scanning for recurring expenses...")
    var expenses []models.Expense
    // Load only active, recurring expenses that are not cancelled
    if err := db.Preload("Recurrence").Where("recurring = ? AND status != ?", true, models.ExpenseCancelled).Find(&expenses).Error; err != nil {
        log.Printf("error fetching recurring expenses: %v", err)
        return
    }
    today := time.Now().Truncate(24 * time.Hour)
    for _, e := range expenses {
        if e.Recurrence == nil {
            continue // safety
        }
        // Compute next issue date based on the last issue date
        nextIssue := e.Recurrence.NextOccurrence(e.IssueDate)
        if nextIssue.After(today) {
            // Not due yet
            continue
        }
        // Clone expense
        newExp := models.Expense{
            ID:          uuid.New(),
            Category:    e.Category,
            Supplier:    e.Supplier,
            AmountCents: e.AmountCents,
            IssueDate:   nextIssue,
            DueDate:     e.DueDate.AddDate(0, 0, int(nextIssue.Sub(e.IssueDate).Hours()/24)), // preserve same offset
            Recurring:   true,
            RecurrenceID: e.RecurrenceID,
            Status:      models.ExpenseOpen,
        }
        // Create associated payable with full amount
        newPayable := models.Payable{
            ID:          uuid.New(),
            ExpenseID:   newExp.ID,
            AmountCents: newExp.AmountCents,
            DueDate:     newExp.DueDate,
            Status:      models.PayableOpen,
        }
        // Run in transaction
        if err := db.Transaction(func(tx *gorm.DB) error {
            if err := tx.Create(&newExp).Error; err != nil {
                return err
            }
            if err := tx.Create(&newPayable).Error; err != nil {
                return err
            }
            return nil
        }); err != nil {
            log.Printf("failed to create recurring expense %s: %v", e.ID, err)
        } else {
            log.Printf("created recurring expense %s (original %s)", newExp.ID, e.ID)
        }
    }
    log.Println("Recurring scan complete")
}
