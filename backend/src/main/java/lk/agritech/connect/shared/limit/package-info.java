/**
 * How often someone may call the server (ATC-100, NFR-SEC-04). {@link RequestLimitFilter}
 * limits every request; {@link RateLimiter} is for a limit of your own, for example on
 * sign-in. The numbers are in {@code application.properties} ({@code agritech.limits.*}),
 * explained in docs/security.md.
 */
package lk.agritech.connect.shared.limit;
