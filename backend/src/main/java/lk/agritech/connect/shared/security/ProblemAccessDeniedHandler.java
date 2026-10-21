package lk.agritech.connect.shared.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import lk.agritech.connect.shared.error.ApiProblem;
import lk.agritech.connect.shared.error.ErrorCode;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/** 403 in the shared error format: signed in, but this role may not do this. */
@Component
class ProblemAccessDeniedHandler implements AccessDeniedHandler {

	static final String DETAIL = "You do not have permission to do this.";

	@Override
	public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
			throws IOException {
		ProblemResponses.write(request, response, ApiProblem.of(ErrorCode.FORBIDDEN, DETAIL));
	}

}
