package lk.agritech.connect.shared.storage;

import java.nio.file.Path;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.StringUtils;

/**
 * Settings for uploaded files ({@code agritech.files.*} in application.properties).
 *
 * @param linkLifetime how long a link to a file works
 * @param maxPerDay how many files one user may upload in 24 hours
 * @param localDirectory where files are kept when there is no R2 bucket
 * @param r2 the Cloudflare R2 bucket of a server
 */
@ConfigurationProperties("agritech.files")
record FileProperties(@DefaultValue("10m") Duration linkLifetime, @DefaultValue("100") int maxPerDay,
		@DefaultValue("target/files") Path localDirectory, @DefaultValue R2 r2) {

	/**
	 * @param bucket the private bucket; empty on a laptop and in tests
	 * @param endpoint {@code https://<account id>.r2.cloudflarestorage.com}
	 * @param accessKeyId from an R2 API token that can only use this bucket
	 * @param secretAccessKey from the same token
	 */
	record R2(@DefaultValue("") String bucket, @DefaultValue("") String endpoint, @DefaultValue("") String accessKeyId,
			@DefaultValue("") String secretAccessKey) {

		boolean configured() {
			return StringUtils.hasText(this.bucket);
		}

		/** Never prints the keys. */
		@Override
		public String toString() {
			return "R2[bucket=" + this.bucket + "]";
		}

	}

}
