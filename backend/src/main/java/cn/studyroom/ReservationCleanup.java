package cn.studyroom;

import java.time.Clock;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ReservationCleanup {
    private final Reservations reservations;
    private final Occupancies occupancies;
    private final Clock clock;

    ReservationCleanup(Reservations reservations, Occupancies occupancies, Clock clock) {
        this.reservations = reservations;
        this.occupancies = occupancies;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${studyroom.cleanup-delay-ms}",
               initialDelayString = "${studyroom.cleanup-delay-ms}")
    @Transactional
    public void sweep() {
        var now = BookingRules.now(clock);
        var due = reservations.findDue(now, PageRequest.of(0, 200));
        while (!due.isEmpty()) {
            for (long id : due) {
                if (reservations.expire(id, now) == 1 || reservations.complete(id, now) == 1) {
                    occupancies.release(id);
                }
            }
            due = reservations.findDue(now, PageRequest.of(0, 200));
        }
    }
}
