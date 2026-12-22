package cn.studyroom;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

class ApiError extends RuntimeException {
    final HttpStatus status;
    final String code;

    ApiError(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    static ApiError missing(String message) {
        return new ApiError(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    static ApiError invalid(String message) {
        return new ApiError(HttpStatus.BAD_REQUEST, "INVALID_INPUT", message);
    }

    static ApiError conflict(String code, String message) {
        return new ApiError(HttpStatus.CONFLICT, code, message);
    }
}

@RestControllerAdvice
class ApiErrors {
    record Body(String code, String message) {}

    @ExceptionHandler(ApiError.class)
    ResponseEntity<Body> business(ApiError error) {
        return ResponseEntity.status(error.status).body(new Body(error.code, error.getMessage()));
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, HttpMessageNotReadableException.class,
                       MethodArgumentTypeMismatchException.class})
    ResponseEntity<Body> invalidRequest(Exception error) {
        return business(ApiError.invalid("请求参数或格式不正确"));
    }

    @ExceptionHandler(BindException.class)
    ResponseEntity<Body> invalidFields(BindException error) {
        var field = error.getFieldError();
        return business(ApiError.invalid(field == null ? "参数校验失败" : field.getField() + "：" + field.getDefaultMessage()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Body> integrity(DataIntegrityViolationException error) {
        Throwable cause = error;
        while (cause != null) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation) {
                return business(constraint(violation.getConstraintName()));
            }
            cause = cause.getCause();
        }
        return business(constraint(null));
    }

    private ApiError constraint(String name) {
        String key = name == null ? "" : name.substring(name.lastIndexOf('.') + 1).replace("`", "").replace("'", "");
        return switch (key) {
            case "uq_occupancy_seat" -> ApiError.conflict("SEAT_TAKEN", "这个座位已被预约，请选择其他座位");
            case "uq_occupancy_student" -> ApiError.conflict("STUDENT_SLOT_TAKEN", "你在同一天的这个时段已有预约");
            case "uq_seat_code" -> ApiError.conflict("SEAT_CODE_EXISTS", "房间内已有这个座位编号");
            case "uq_seat_position" -> ApiError.conflict("SEAT_POSITION_EXISTS", "该行列位置已有座位");
            case "uq_room_code" -> ApiError.conflict("ROOM_CODE_EXISTS", "自习室编号已存在");
            default -> ApiError.conflict("DATA_CONFLICT", "数据发生冲突，请刷新后重试");
        };
    }
}
