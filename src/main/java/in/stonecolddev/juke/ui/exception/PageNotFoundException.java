package in.stonecolddev.juke.ui.exception;

public class PageNotFoundException extends RuntimeException {
  public PageNotFoundException(String message) {
    super(message);
  }
}