/**
 * Spring Security setup shared by all modules (ATC-002, ATC-009).
 *
 * <h2>Public paths (no token needed)</h2>
 * <ul>
 * <li>{@code POST /api/accounts/register}, {@code POST /api/accounts/sign-in}</li>
 * <li>{@code POST /api/accounts/auth/refresh}, {@code POST /api/accounts/auth/sign-out}:
 * they use the refresh cookie instead of an access token</li>
 * <li>{@code GET /api/accounts/register/form-options} (districts for the sign-up
 * form)</li>
 * <li>{@code /v3/api-docs/**}, {@code /swagger-ui/**}, {@code /health}</li>
 * </ul>
 * Actuator endpoints ({@code /actuator/prometheus}) are open only on the private
 * management port 9091, which is never published; on the public port they need a token.
 * Everything else needs {@code Authorization: Bearer <access token>}. Without a valid
 * token the answer is 401 {@code UNAUTHORIZED}; with a token but the wrong role, 403
 * {@code FORBIDDEN}. Both use the shared error format. To make a new path public, add it
 * to {@link lk.agritech.connect.shared.security.SecurityConfig} and say why in the PR.
 *
 * <h2>Protect an endpoint by role</h2>
 *
 * <pre>
 * &#64;PreAuthorize("hasRole('FARMER')")
 * &#64;PostMapping("/api/farms/plots")
 * PlotResponse create(...)
 * </pre>
 *
 * Every endpoint needs a {@code @PreAuthorize}, on the method or on its class; use
 * {@code isAuthenticated()} when every signed-in user may call it.
 * {@code EndpointPermissionTests} fails for an endpoint without one, and holds the table
 * of which role may call what: add new endpoints there.
 * <p>
 * A role check is not enough: the service must also check that the record belongs to the
 * caller (and answer 404 if not).
 *
 * <h2>Read the current user</h2>
 *
 * <pre>
 * PlotResponse create(&#64;AuthenticationPrincipal Jwt jwt, ...) {
 *     long userId = Long.parseLong(jwt.getSubject());
 * </pre>
 *
 * <h2>Passwords and tokens</h2>
 * <ul>
 * <li>Inject {@code PasswordEncoder} (BCrypt): {@code encode} for a new password,
 * {@code matches} at sign-in. Never store or log the plain password.</li>
 * <li>{@link lk.agritech.connect.shared.security.AccessTokenIssuer#issue} creates the
 * access token after sign-in (valid 15 minutes, signed with env {@code JWT_SECRET}).</li>
 * </ul>
 */
package lk.agritech.connect.shared.security;
