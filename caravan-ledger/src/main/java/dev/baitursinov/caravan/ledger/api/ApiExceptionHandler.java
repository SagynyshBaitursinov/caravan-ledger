package dev.baitursinov.caravan.ledger.api;

import dev.baitursinov.caravan.ledger.account.exception.AccountNotFoundException;
import dev.baitursinov.caravan.ledger.common.EntityNotYetVisibleException;
import dev.baitursinov.caravan.ledger.common.InvalidInputException;
import dev.baitursinov.caravan.ledger.transaction.exception.TransactionAlreadyExistsException;
import dev.baitursinov.caravan.ledger.transaction.exception.TransactionNotFoundException;
import org.joda.money.IllegalCurrencyException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

@RestControllerAdvice
public class ApiExceptionHandler {

  @ExceptionHandler({
      InvalidInputException.class,
      IllegalCurrencyException.class
  })
  public ProblemDetail handleInvalidRequest(RuntimeException exception) {
    return ProblemDetail.forStatusAndDetail(BAD_REQUEST, exception.getMessage());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ProblemDetail handleConstraintViolations(MethodArgumentNotValidException exception) {
    var detail = exception.getBindingResult().getFieldErrors().stream()
        .map(error -> error.getField() + " " + error.getDefaultMessage())
        .sorted()
        .collect(Collectors.joining(", "));
    return ProblemDetail.forStatusAndDetail(BAD_REQUEST, detail);
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ProblemDetail handleInvalidPathVariable(MethodArgumentTypeMismatchException exception) {
    return ProblemDetail.forStatusAndDetail(BAD_REQUEST, exception.getName() + " is invalid");
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ProblemDetail handleUnreadableBody(HttpMessageNotReadableException exception) {
    return ProblemDetail.forStatusAndDetail(BAD_REQUEST, "Request body is malformed");
  }

  @ExceptionHandler({AccountNotFoundException.class, TransactionNotFoundException.class})
  public ProblemDetail handleNotFound(RuntimeException exception) {
    return ProblemDetail.forStatusAndDetail(NOT_FOUND, exception.getMessage());
  }

  @ExceptionHandler(TransactionAlreadyExistsException.class)
  public ProblemDetail handleConflict(TransactionAlreadyExistsException exception) {
    return ProblemDetail.forStatusAndDetail(CONFLICT, exception.getMessage());
  }

  @ExceptionHandler(EntityNotYetVisibleException.class)
  public ProblemDetail handleNotYetVisible(EntityNotYetVisibleException exception) {
    return ProblemDetail.forStatusAndDetail(SERVICE_UNAVAILABLE, exception.getMessage());
  }
}
