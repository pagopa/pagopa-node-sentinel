package it.gov.pagopa.node.sentinel.exception;

/** Domain exception carrying the {@link AppError} returned to the client. */
public class AppException extends RuntimeException {

  private final AppError error;

  /**
   * @param error error returned to the client
   * @param detail human-readable explanation, returned in the problem {@code detail}
   */
  public AppException(AppError error, String detail) {
    super(detail);
    this.error = error;
  }

  /**
   * @return error returned to the client
   */
  public AppError error() {
    return error;
  }
}

