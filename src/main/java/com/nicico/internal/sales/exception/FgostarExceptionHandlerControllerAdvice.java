//package com.nicico.internal.sales.exception;
//
//import lombok.Getter;
//import lombok.RequiredArgsConstructor;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.beans.factory.BeanCreationNotAllowedException;
//import org.springframework.http.HttpStatus;
//import org.springframework.http.ResponseEntity;
//import org.springframework.security.access.AccessDeniedException;
//import org.springframework.web.bind.annotation.ControllerAdvice;
//import org.springframework.web.bind.annotation.ExceptionHandler;
//
//import javax.servlet.http.HttpServletRequest;
//import javax.transaction.TransactionalException;
//import javax.validation.ConstraintViolation;
//import javax.validation.ConstraintViolationException;
//import java.time.Instant;
//import java.util.stream.Collectors;
//
//@Slf4j
//@ControllerAdvice
//@RequiredArgsConstructor
//@SuppressWarnings("unused")
//public class FgostarExceptionHandlerControllerAdvice {
//
//	private static final String MSG_INTERNAL_SERVER_ERROR = "خطای داخلی سرور";
//	private static final String MSG_SERVICE_UNAVAILABLE = "سرویس در حال توقف یا راه اندازی مجدد است. لطفا چند لحظه بعد دوباره تلاش کنید";
//	private static final String UNKNOWN_PATH = "unknown";
//
//	private String resolvePath(HttpServletRequest request) {
//		if (request == null || request.getRequestURI() == null) {
//			return UNKNOWN_PATH;
//		}
//		return request.getRequestURI();
//	}
//
//	private ResponseEntity<ErrorResponse> build(HttpStatus status, String message, HttpServletRequest request) {
//		String path = resolvePath(request);
//		log.warn("[{}] {} — {}", status.value(), path, message);
//		return ResponseEntity.status(status).body(new ErrorResponse(status, message, path));
//	}
//
//	@ExceptionHandler(ConstraintViolationException.class)
//	public ResponseEntity<ErrorResponse> constrainViolationException(
//			ConstraintViolationException ex, HttpServletRequest request) {
//		String message = ex.getConstraintViolations().stream()
//				.map(ConstraintViolation::getMessage)
//				.collect(Collectors.joining(", "));
//		return build(HttpStatus.UNPROCESSABLE_ENTITY, message, request);
//	}
//
//	@ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
//	public ResponseEntity<ErrorResponse> handleMethodArgumentNotValid(
//			org.springframework.web.bind.MethodArgumentNotValidException ex, HttpServletRequest request) {
//		String message = ex.getBindingResult().getFieldErrors().stream()
//				.map(fe -> fe.getDefaultMessage() != null ? fe.getDefaultMessage() : fe.getField() + " نامعتبر است")
//				.collect(Collectors.joining(", "));
//		return build(HttpStatus.BAD_REQUEST, message, request);
//	}
//
//	@ExceptionHandler(TransactionalException.class)
//	public ResponseEntity<ErrorResponse> transactionException(
//			TransactionalException ex, HttpServletRequest request) {
//		return build(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage(), request);
//	}
//
//	@ExceptionHandler(InternalSaleCustomException.ValidationException.class)
//	public ResponseEntity<ErrorResponse> validationException(
//			InternalSaleCustomException.ValidationException ex, HttpServletRequest request) {
//		return build(HttpStatus.NOT_ACCEPTABLE, ex.getMessage(), request);
//	}
//
//	@ExceptionHandler(InternalSaleCustomException.DuplicateEntityException.class)
//	public ResponseEntity<ErrorResponse> duplicateEntityException(
//			InternalSaleCustomException.DuplicateEntityException ex, HttpServletRequest request) {
//		return build(HttpStatus.NOT_ACCEPTABLE, ex.getMessage(), request);
//	}
//
//	@ExceptionHandler(BeanCreationNotAllowedException.class)
//	public ResponseEntity<ErrorResponse> beanCreationNotAllowedException(
//			BeanCreationNotAllowedException ex, HttpServletRequest request) {
//		log.error("Request reached application while Spring context was shutting down", ex);
//		return build(HttpStatus.SERVICE_UNAVAILABLE, MSG_SERVICE_UNAVAILABLE, request);
//	}
//
//	@ExceptionHandler(InternalSaleCustomException.ResourceNotFoundException.class)
//	public ResponseEntity<ErrorResponse> resourceNotFoundException(
//			InternalSaleCustomException.ResourceNotFoundException ex, HttpServletRequest request) {
//		return build(HttpStatus.NOT_FOUND, ex.getMessage(), request);
//	}
//
/// /	@ExceptionHandler(InternalSaleCustomException.AccessDeniedException.class)
/// /	public ResponseEntity<ErrorResponse> accessDeniedException(
/// /			InternalSaleCustomException.AccessDeniedException ex, HttpServletRequest request) {
/// /		return build(HttpStatus.FORBIDDEN, ex.getMessage(), request);
/// /	}
//
//	@ExceptionHandler(AccessDeniedException.class)
//	public ResponseEntity<ErrorResponse> springAccessDeniedException(
//			AccessDeniedException ex, HttpServletRequest request) {
//		return build(HttpStatus.FORBIDDEN, ex.getMessage(), request);
//	}
//
//	/// /    @ExceptionHandler(InternalSaleCustomException.ResourceUnauthorizedException.class)
//	/// /    public ResponseEntity<ErrorResponse> resourceUnauthorizedException(
//	/// /            InternalSaleCustomException.ResourceUnauthorizedException ex, HttpServletRequest request) {
//	/// /        return build(HttpStatus.UNAUTHORIZED, ex.getMessage(), request);
//	/// /    }
//
//	@ExceptionHandler(InternalSaleCustomException.FileContentException.class)
//	public ResponseEntity<ErrorResponse> fileContentException(
//			InternalSaleCustomException.FileContentException ex, HttpServletRequest request) {
//		return build(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), request);
//	}
//
//	@ExceptionHandler(InternalSaleCustomException.ParentNotFoundException.class)
//	public ResponseEntity<ErrorResponse> parentNotFoundException(
//			InternalSaleCustomException.ParentNotFoundException ex, HttpServletRequest request) {
//		return build(HttpStatus.NOT_FOUND, ex.getMessage(), request);
//	}
//
//	@ExceptionHandler(InternalSaleCustomException.ExcelException.class)
//	public ResponseEntity<ErrorResponse> excelException(
//			InternalSaleCustomException.ExcelException ex, HttpServletRequest request) {
//		return build(HttpStatus.NOT_ACCEPTABLE, ex.getMessage(), request);
//	}
//
//	@ExceptionHandler(InternalSaleCustomException.ApplicationServerException.class)
//	public ResponseEntity<ErrorResponse> applicationServerException(
//			InternalSaleCustomException.ApplicationServerException ex, HttpServletRequest request) {
//		return build(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage(), request);
//	}
//
//	@ExceptionHandler(feign.FeignException.class)
//	public ResponseEntity<ErrorResponse> feignException(
//			feign.FeignException ex, HttpServletRequest request) {
//		String body = ex.contentUTF8();
//		String message = org.apache.commons.lang3.StringUtils.isNotBlank(body) ? body : ex.getMessage();
//		HttpStatus status = HttpStatus.resolve(ex.status());
//		if (status == null) {
//			status = HttpStatus.INTERNAL_SERVER_ERROR;
//		}
//		return build(status, message, request);
//	}
//
//	@ExceptionHandler(Exception.class)
//	public ResponseEntity<ErrorResponse> handleUnexpected(
//			Exception ex, HttpServletRequest request) {
//		log.error("Unhandled exception at {}", resolvePath(request), ex);
//		return build(HttpStatus.INTERNAL_SERVER_ERROR, MSG_INTERNAL_SERVER_ERROR, request);
//	}
//
//	@Getter
//	public static class ErrorResponse {
//		private final long timestamp = Instant.now().toEpochMilli();
//		private final int status;
//		private final String message;
//		private final String path;
//
//		public ErrorResponse(HttpStatus httpStatus, String message, String path) {
//			this.status = httpStatus.value();
//			this.message = message;
//			this.path = path;
//		}
//	}
//}