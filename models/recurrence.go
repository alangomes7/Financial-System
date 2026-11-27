package models

import (
    "time"
    "github.com/google/uuid"
)

type RecurrenceRule struct {
    ID        uuid.UUID `gorm:"type:uuid;primaryKey"`
    Frequency string    `gorm:"size:20;not null"` // "daily", "weekly", "monthly", "yearly"
    Interval  int       `gorm:"not null;default:1"` // every N units
    // Optional end date – if nil, recurs indefinitely
    EndDate   *time.Time
    CreatedAt time.Time
    UpdatedAt time.Time
}

// NextOccurrence calculates the next date after the supplied base time.
func (r *RecurrenceRule) NextOccurrence(base time.Time) time.Time {
    switch r.Frequency {
    case "daily":
        return base.AddDate(0, 0, r.Interval)
    case "weekly":
        return base.AddDate(0, 0, 7*r.Interval)
    case "monthly":
        return base.AddDate(0, r.Interval, 0)
    case "yearly":
        return base.AddDate(r.Interval, 0, 0)
    default:
        // Fallback to daily
        return base.AddDate(0, 0, r.Interval)
    }
}
