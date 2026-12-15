package com.mintwise.common.testapp;

import com.mintwise.common.error.NotFoundException;
import org.springframework.validation.Errors;
import org.springframework.validation.Validator;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Test-only endpoints that fail in each way the error handler must cover. */
@RestController
class ThrowingController {

	record NameRequest(String name) {
	}

	@GetMapping("/test/not-found")
	String notFound() {
		throw new NotFoundException("Goal 42 not found");
	}

	@GetMapping("/test/unexpected")
	String unexpected() {
		throw new IllegalStateException("secret internal detail");
	}

	@PostMapping("/test/validated")
	String validated(@Validated @RequestBody NameRequest request) {
		return "ok";
	}

	/**
	 * This library has no Bean Validation implementation (Hibernate Validator) on its classpath,
	 * so a small hand-written Spring Validator stands in for {@code @NotBlank}. Spring MVC raises
	 * the same MethodArgumentNotValidException either way.
	 */
	@InitBinder("nameRequest")
	void useNameValidator(WebDataBinder binder) {
		binder.setValidator(new Validator() {
			@Override
			public boolean supports(Class<?> clazz) {
				return NameRequest.class.equals(clazz);
			}

			@Override
			public void validate(Object target, Errors errors) {
				NameRequest request = (NameRequest) target;
				if (request.name() == null || request.name().isBlank()) {
					errors.rejectValue("name", "NotBlank", "must not be blank");
				}
			}
		});
	}

}
