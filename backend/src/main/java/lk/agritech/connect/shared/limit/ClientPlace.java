package lk.agritech.connect.shared.limit;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.HexFormat;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.util.StringUtils;

/** Where a request comes from, as far as we know. Only for counting requests. */
public final class ClientPlace {

	/**
	 * The visitor's address, set by the Cloudflare Pages Function and by nginx. Someone
	 * who calls the server directly can write anything in it. So it is good enough to
	 * slow a program down, and never a reason to trust anyone.
	 */
	public static final String CLIENT_IP = "X-Client-Ip";

	/** The first half of an IPv6 address belongs to one home or phone. */
	private static final int IPV6_HOME_BYTES = 8;

	private ClientPlace() {
	}

	public static String of(HttpServletRequest request) {
		String clientIp = request.getHeader(CLIENT_IP);
		return home(StringUtils.hasText(clientIp) ? clientIp.strip() : request.getRemoteAddr());
	}

	/** A phone can take a new IPv6 address at any time; its first half stays the same. */
	private static String home(String address) {
		if (address.indexOf(':') < 0) {
			return address;
		}
		try {
			// With a colon it is never a name, so nothing is looked up on the internet
			InetAddress parsed = InetAddress.getByName(address);
			return (parsed instanceof Inet6Address)
					? HexFormat.of().formatHex(Arrays.copyOf(parsed.getAddress(), IPV6_HOME_BYTES)) : address;
		}
		catch (UnknownHostException ex) {
			return address;
		}
	}

}
