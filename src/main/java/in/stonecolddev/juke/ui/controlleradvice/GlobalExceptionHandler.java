package in.stonecolddev.juke.ui.controlleradvice;

import in.stonecolddev.juke.ui.exception.PageNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.time.Instant;

@ControllerAdvice
public class GlobalExceptionHandler {

  @ExceptionHandler(PageNotFoundException.class)
  public ProblemDetail handlePageNotFound(PageNotFoundException ex) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.NOT_FOUND, ex.getMessage());
    problem.setTitle("Page Not Found");
    problem.setProperty("timestamp", Instant.now());
    return problem;
  }
}