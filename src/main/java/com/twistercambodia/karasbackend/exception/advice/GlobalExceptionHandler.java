package com.twistercambodia.karasbackend.exception.advice;

import com.twistercambodia.karasbackend.exception.exceptions.BadRequestException;
import com.twistercambodia.karasbackend.exception.exceptions.ConflictException;
import com.twistercambodia.karasbackend.exception.exceptions.NotFoundException;
import com.twistercambodia.karasbackend.exception.dto.ExceptionResponse;
import com.twistercambodia.karasbackend.exception.dto.ExceptionType;
import com.twistercambodia.karasbackend.inventory.exception.InvalidVariableProduct;
import com.twistercambodia.karasbackend.inventory.exception.InvalidVariableUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @ExceptionHandler(value = DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ExceptionResponse handleDataIntegrityViolation(DataIntegrityViolationException exception) {
        this.logger.error("Throwing DataIntegrityViolationException with message={}", exception.getMessage());

        return new ExceptionResponse(
                HttpStatus.BAD_REQUEST.value(),
                ExceptionType.DataIntegrityViolation,
                "Invalid Data"
        );
    }

    @ExceptionHandler(value = NotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ExceptionResponse handleNotFoundException(NotFoundException exception) {
        this.logger.error("Throwing NotFoundException with message={}", exception.getMessage());
        return new ExceptionResponse(
                HttpStatus.NOT_FOUND.value(),
                ExceptionType.DataNotFound,
                exception.getMessage()
        );
    }

    @ExceptionHandler(value = InvalidVariableProduct.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ExceptionResponse handleInvalidVariableProduct(InvalidVariableProduct exception) {
        this.logger.error("Throwing InvalidVariableProductException with message={}", exception.getMessage());

        return new ExceptionResponse(
                HttpStatus.BAD_REQUEST.value(),
                ExceptionType.InvalidVariableProduct,
                "Invalid Data"
        );
    }


    @ExceptionHandler(value = InvalidVariableUnit.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ExceptionResponse handleInvalidVariableUnit(InvalidVariableUnit exception) {
        this.logger.error("Throwing InvalidVariableUnitException with message={}", exception.getMessage());

        return new ExceptionResponse(
                HttpStatus.BAD_REQUEST.value(),
                ExceptionType.InvalidVariableUnit,
                "Invalid Data"
        );
    }


    @ExceptionHandler(value = BadRequestException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ExceptionResponse badRequest(BadRequestException exception) {
        this.logger.error("Throwing BadRequestException with message={}", exception.getMessage());

        return new ExceptionResponse(
                HttpStatus.BAD_REQUEST.value(),
                ExceptionType.InvalidVariableUnit,
                "Bad request with message: " + exception.getMessage()
        );
    }

    @ExceptionHandler(value = ConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ExceptionResponse handleConflict(ConflictException exception) {
        this.logger.error("Throwing ConflictException with message={}", exception.getMessage());

        return new ExceptionResponse(
                HttpStatus.CONFLICT.value(),
                ExceptionType.Conflict,
                exception.getMessage()
        );
    }

    @ExceptionHandler(value = MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ExceptionResponse handleValidation(MethodArgumentNotValidException exception) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : exception.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        this.logger.error("Throwing MethodArgumentNotValidException with fieldErrors={}", fieldErrors);

        return new ExceptionResponse(
                HttpStatus.BAD_REQUEST.value(),
                ExceptionType.ValidationError,
                "Validation failed",
                fieldErrors
        );
    }
}
