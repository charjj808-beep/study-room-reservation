package cn.studyroom;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class CatalogController {
    record NewRoom(@NotBlank @Size(max = 32) String roomCode, @NotBlank @Size(max = 80) String name,
                   @NotBlank @Size(max = 120) String location) {}
    record RoomPatch(@Size(max = 80) String name, @Size(max = 120) String location, Boolean enabled) {}
    record NewSeat(@NotBlank @Size(max = 32) String seatCode, @NotNull @Min(1) @Max(20) Integer rowNo,
                   @NotNull @Min(1) @Max(20) Integer columnNo) {}
    record SeatPatch(@Size(max = 32) String seatCode, @Min(1) @Max(20) Integer rowNo,
                     @Min(1) @Max(20) Integer columnNo, Boolean enabled) {}
    record NewOpenSlot(@NotNull @Positive Long roomId, @NotNull LocalDate serviceDate,
                       @NotNull @Positive Long slotId) {}
    record OpenSlotPatch(@NotNull OpenStatus status) {}

    private final CatalogService catalog;

    CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/rooms")
    List<CatalogService.RoomView> studentRooms() {
        return catalog.rooms(false);
    }

    @GetMapping("/rooms/{roomId}/open-slots")
    List<CatalogService.OpenSlotView> studentOpenSlots(@PathVariable long roomId, @RequestParam LocalDate date) {
        return catalog.studentOpenSlots(roomId, date);
    }

    @GetMapping("/open-slots/{id}/seats")
    List<CatalogService.AvailableSeat> seats(@PathVariable long id) {
        return catalog.availableSeats(id);
    }

    @GetMapping("/admin/rooms")
    List<CatalogService.RoomView> rooms() {
        return catalog.rooms(true);
    }

    @PostMapping("/admin/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    CatalogService.RoomView createRoom(@Valid @RequestBody NewRoom request) {
        return catalog.addRoom(request.roomCode(), request.name(), request.location());
    }

    @PatchMapping("/admin/rooms/{id}")
    CatalogService.RoomView updateRoom(@PathVariable long id, @Valid @RequestBody RoomPatch request) {
        return catalog.changeRoom(id, request.name(), request.location(), request.enabled());
    }

    @GetMapping("/admin/rooms/{roomId}/seats")
    List<CatalogService.SeatView> roomSeats(@PathVariable long roomId) {
        return catalog.roomSeats(roomId);
    }

    @PostMapping("/admin/rooms/{roomId}/seats")
    @ResponseStatus(HttpStatus.CREATED)
    CatalogService.SeatView createSeat(@PathVariable long roomId, @Valid @RequestBody NewSeat request) {
        return catalog.addSeat(roomId, request.seatCode(), request.rowNo(), request.columnNo());
    }

    @PatchMapping("/admin/seats/{id}")
    CatalogService.SeatView updateSeat(@PathVariable long id, @Valid @RequestBody SeatPatch request) {
        return catalog.changeSeat(id, request.seatCode(), request.rowNo(), request.columnNo(), request.enabled());
    }

    @GetMapping("/admin/time-slots")
    List<CatalogService.TimeSlotView> timeSlots() {
        return catalog.timeSlots();
    }

    @GetMapping("/admin/open-slots")
    List<CatalogService.OpenSlotView> adminOpenSlots(@RequestParam LocalDate date,
                                                    @RequestParam(required = false) Long roomId) {
        return catalog.adminOpenSlots(date, roomId);
    }

    @PostMapping("/admin/open-slots")
    @ResponseStatus(HttpStatus.CREATED)
    CatalogService.OpenSlotView publish(@Valid @RequestBody NewOpenSlot request) {
        return catalog.publish(request.roomId(), request.serviceDate(), request.slotId());
    }

    @PatchMapping("/admin/open-slots/{id}")
    CatalogService.OpenSlotView updateOpenSlot(@PathVariable long id, @Valid @RequestBody OpenSlotPatch request) {
        return catalog.changeOpenSlot(id, request.status());
    }
}
