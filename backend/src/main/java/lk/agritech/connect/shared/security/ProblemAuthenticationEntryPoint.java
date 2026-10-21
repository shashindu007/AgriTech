package lk.agritech.connect.shared.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import lk.agritech.connect.shared.error.ApiProblem;
import lk.agritech.connect.shared.error.ErrorCode;

import org.springframework.http.HttpHeaders;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * 401 in the shared error format: no token, or a token that is broken, wrongly signed or
 * expired. The answer is the same in every case, so it does not help an attacker.
 */
@Component
class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

	static final String DETAIL = "Please sign in to continue.";

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
			throws IOException {
		response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
		ProblemResponses.write(request, response, ApiProblem.of(ErrorCode.UNAUTHORIZED, DETAIL));
	}

}
