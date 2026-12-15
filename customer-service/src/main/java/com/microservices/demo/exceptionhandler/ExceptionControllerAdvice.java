package com.microservices.demo.exceptionhandler;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@ControllerAdvice
public class ExceptionControllerAdvice {
	private static final Logger log = LoggerFactory.getLogger(ExceptionControllerAdvice.class);
	
	@ExceptionHandler(InvalidCustomerIdException.class)
	@ResponseStatus(value = HttpStatus.NO_CONTENT)
	@ResponseBody
	public ExceptionResponse handleInvalidCustomerIdException(
			InvalidCustomerIdException exception, HttpServletRequest request
			) {
		ExceptionResponse response = new ExceptionResponse();
		log.warn("Customer request rejected method={} path={} reason={}", request.getMethod(), request.getRequestURI(), exception.getMessage());
		response.setRequestedMethod(request.getMethod());
		response.setRequestedURI(request.getRequestURI());
		response.setErrorMessage(exception.getMessage());
		return response;
	}
	
	@ExceptionHandler(EmailIdNotUniqueException.class)
	@ResponseStatus(value = HttpStatus.CONFLICT)
	@ResponseBody
	ExceptionResponse handleEmailIdNotUniqueException(
			EmailIdNotUniqueException exception, HttpServletRequest request
			) {
		ExceptionResponse response = new ExceptionResponse();
		log.warn("Customer registration rejected method={} path={} reason={}", request.getMethod(), request.getRequestURI(), exception.getMessage());
		response.setRequestedMethod(request.getMethod());
		response.setRequestedURI(request.getRequestURI());
		response.setErrorMessage(exception.getMessage());
		return response;
	}
	
	@ExceptionHandler(Exception.class)
	@ResponseStatus(value = HttpStatus.INTERNAL_SERVER_ERROR)
	@ResponseBody
	ExceptionResponse handleAllOtherUnHandledExceptions(
			Exception exception, HttpServletRequest request
			) {
		log.error("Unhandled customer request failure method={} path={}", request.getMethod(), request.getRequestURI(), exception);
		ExceptionResponse response = new ExceptionResponse();
		response.setRequestedMethod(request.getMethod());
		response.setRequestedURI(request.getRequestURI());
		response.setErrorMessage(exception.getMessage());
		return response;
	}
	
}
