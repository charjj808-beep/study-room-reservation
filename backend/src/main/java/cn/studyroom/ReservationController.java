package cn.studyroom;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.security.Principal;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class ReservationController {
    record Booking(@NotNull @Positive Long openSlotId, @NotNull @Positive Long seatId) {}

    private final ReservationService reservations;

    ReservationController(ReservationService reservations) {
        this.reservations = reservations;
    }

    @PostMapping("/reservations")
    @ResponseStatus(HttpStatus.CREATED)
    ReservationService.ReservationView create(Principal student, @Valid @RequestBody Booking request) {
        return reservations.create(student.getName(), request.openSlotId(), request.seatId());
    }

    @GetMapping("/reservations/me")
    ReservationService.PageView mine(Principal student, @RequestParam(required = false) ReservationStatus status,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "10") int size) {
        return reservations.mine(student.getName(), status, page, size);
    }

    @PostMapping("/reservations/{id}/check-in")
    ReservationService.ReservationView checkIn(Principal student, @PathVariable long id) {
        return reservations.checkIn(student.getName(), id);
    }

    @PostMapping("/reservations/{id}/cancel")
    ReservationService.ReservationView cancel(Principal student, @PathVariable long id) {
        return reservations.cancel(student.getName(), id);
    }

    @GetMapping("/admin/reservations")
    ReservationService.PageView adminList(@RequestParam(required = false) Long roomId,
            @RequestParam LocalDate fromDate, @RequestParam LocalDate toDate,
            @RequestParam(required = false) ReservationStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return reservations.adminList(roomId, fromDate, toDate, status, page, size);
    }

    @GetMapping("/admin/statistics")
    ReservationService.Statistics statistics(@RequestParam(required = false) Long roomId,
            @RequestParam LocalDate fromDate, @RequestParam LocalDate toDate) {
        return reservations.statistics(roomId, fromDate, toDate);
    }
}
