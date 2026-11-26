package org.astronatalai.backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "reading_usage")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReadingUsage {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "usage_date", nullable = false)
    private LocalDate usageDate;

    @Column(name = "used_count", nullable = false)
    private int usedCount;

    public ReadingUsage(UUID userId, LocalDate usageDate) {
        this.userId = userId;
        this.usageDate = usageDate;
    }

    public boolean tryConsume(LocalDate day, int limit) {
        if (!day.equals(usageDate)) {
            usageDate = day;
            usedCount = 0;
        }
        if (usedCount >= limit) {
            return false;
        }
        usedCount++;
        return true;
    }

    public void refund() {
        if (usedCount > 0) {
            usedCount--;
        }
    }
}
