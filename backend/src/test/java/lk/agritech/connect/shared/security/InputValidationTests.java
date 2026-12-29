package lk.agritech.connect.shared.security;

import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.shared.security.ApiEndpoints.Endpoint;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Everything that comes in is checked on the server (ATC-100, NFR-SEC-05). This test
 * looks at the request types of all endpoints, so a new field cannot be forgotten:
 * <ul>
 * <li>every request body is {@code @Valid}, also the records inside it;</li>
 * <li>every text has a longest length, so nobody can send megabytes;</li>
 * <li>every page size has a largest value.</li>
 * </ul>
 */
@IntegrationTest
class InputValidationTests {

	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	private RequestMappingHandlerMapping mappings;

	private final Set<String> problems = new TreeSet<>();

	private final Set<Class<?>> checked = new HashSet<>();

	@Test
	void everyRequestBodyIsChecked() {
		for (Endpoint endpoint : ApiEndpoints.of(this.mappings)) {
			for (MethodParameter parameter : endpoint.handler().getMethodParameters()) {
				if (parameter.hasParameterAnnotation(RequestBody.class)) {
					if (!parameter.hasParameterAnnotation(Valid.class) && hasChecks(parameter.getParameterType())) {
						this.problems.add(endpoint.name() + ": the body needs @Valid");
					}
					checkRecord(parameter.getParameterType());
				}
			}
		}

		assertThat(this.problems).isEmpty();
		assertThat(this.checked).hasSizeGreaterThan(30);
	}

	@Test
	void everyParameterIsChecked() {
		for (Endpoint endpoint : ApiEndpoints.of(this.mappings)) {
			for (MethodParameter parameter : endpoint.handler().getMethodParameters()) {
				if (!parameter.hasParameterAnnotation(RequestParam.class)) {
					continue;
				}
				AnnotatedElement element = parameter.getParameter();
				String name = endpoint.name() + " ?" + parameter.getParameter().getName();
				if (parameter.getParameterType() == String.class) {
					checkText(element, name);
				}
				if ("size".equals(parameter.getParameter().getName())
						&& !(element.isAnnotationPresent(Min.class) && element.isAnnotationPresent(Max.class))) {
					this.problems.add(name + " needs @Min and @Max");
				}
			}
		}

		assertThat(this.problems).isEmpty();
	}

	private void checkRecord(Class<?> type) {
		if (!type.isRecord() || !this.checked.add(type)) {
			return;
		}
		for (RecordComponent component : type.getRecordComponents()) {
			String name = type.getSimpleName() + "." + component.getName();
			// The checks are written on the component and end up on its accessor
			AnnotatedElement element = component.getAccessor();
			if (component.getType() == String.class) {
				checkText(element, name);
			}
			if (component.getType().isRecord()) {
				if (!element.isAnnotationPresent(Valid.class) && hasChecks(component.getType())) {
					this.problems.add(name + " needs @Valid");
				}
				checkRecord(component.getType());
			}
			if (Iterable.class.isAssignableFrom(component.getType())) {
				if (!hasLongestLength(element)) {
					this.problems.add(name + " needs @Size(max = ...)");
				}
				checkItems(component, name);
			}
		}
	}

	private static boolean hasChecks(Class<?> type) {
		return !type.isRecord() || Arrays.stream(type.getRecordComponents())
			.flatMap((component) -> Arrays.stream(component.getAccessor().getAnnotations()))
			.anyMatch((annotation) -> annotation.annotationType().getName().startsWith("jakarta.validation."));
	}

	private void checkItems(RecordComponent list, String name) {
		if (list.getGenericType() instanceof ParameterizedType generic) {
			Type item = generic.getActualTypeArguments()[0];
			if (item instanceof Class<?> type) {
				if (type.isRecord() && !list.getAccessor().isAnnotationPresent(Valid.class)
						&& Arrays
							.stream(((java.lang.reflect.AnnotatedParameterizedType) list.getAnnotatedType())
								.getAnnotatedActualTypeArguments())
							.noneMatch((argument) -> argument.isAnnotationPresent(Valid.class))) {
					this.problems.add(name + ": its items need @Valid");
				}
				checkRecord(type);
			}
		}
	}

	private void checkText(AnnotatedElement element, String name) {
		if (!hasLongestLength(element) && !hasShortPattern(element)) {
			this.problems.add(name + " needs @Size(max = ...)");
		}
	}

	/** For example a phone number: a pattern without "any number of". */
	private static boolean hasShortPattern(AnnotatedElement element) {
		return Arrays.stream(element.getAnnotationsByType(Pattern.class))
			.map((pattern) -> pattern.regexp().replaceAll("\\\\.", ""))
			.anyMatch((regexp) -> !regexp.matches(".*([*+]|\\{\\d+,}).*"));
	}

	private static boolean hasLongestLength(AnnotatedElement element) {
		return Arrays.stream(element.getAnnotationsByType(Size.class))
			.anyMatch((size) -> size.max() < Integer.MAX_VALUE);
	}

}
